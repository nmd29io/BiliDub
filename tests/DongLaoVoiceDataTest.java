package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class DongLaoVoiceDataTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private interface Call{void run()throws Exception;}
    private static void rejects(Call run)throws Exception{try{run.run();throw new AssertionError("accepted invalid voice");}catch(IOException expected){}}
    private static byte[] npy(int rows,int cols,boolean fortran,boolean half,int version)throws Exception{
        String header="{'descr': '"+(half?"<f2":"<f4")+"', 'fortran_order': "+(fortran?"True":"False")+", 'shape': ("+rows+", "+cols+"), }\n";
        byte[] h=header.getBytes(StandardCharsets.US_ASCII);
        ByteBuffer out=ByteBuffer.allocate((version==1?10:12)+h.length+rows*cols*(half?2:4)).order(ByteOrder.LITTLE_ENDIAN);
        out.put(new byte[]{(byte)0x93,'N','U','M','P','Y',(byte)version,0});
        if(version==1)out.putShort((short)h.length);else out.putInt(h.length);
        out.put(h);
        for(int i=0;i<rows*cols;i++){
            int r=fortran?i%rows:i/cols,c=fortran?i/rows:i%cols;
            if(half)out.putShort((short)((r+c)%2==0?0x3c00:0xc000)); // +1, -2
            else out.putFloat(r*100+c+.5f);
        }
        return out.array();
    }
    private static byte[] decoded(byte[] bytes)throws Exception{return DongLaoVoiceData.decode(new ByteArrayInputStream(bytes));}
    public static void main(String[] args)throws Exception{
        Path catalogue=Paths.get("android-tts-bridge/app/src/main/assets/donglao-voices.tsv");
        Map<String,DongLaoVoiceData.Voice> voices=DongLaoVoiceData.catalogue(Files.newBufferedReader(catalogue,StandardCharsets.UTF_8));
        check(voices.size()==655&&voices.get("bich-tinh").name.equals("Bích Tịnh"));
        Map<String,Integer> counts=new HashMap<>();
        for(DongLaoVoiceData.Voice v:voices.values())counts.merge(v.lang+"/"+v.gender+"/"+v.region,1,Integer::sum);
        check(counts.size()==10&&counts.get("vi/female/bac")==170&&counts.get("vi/male/bac")==164&&counts.get("vi/female/trung")==5&&counts.get("vi/male/trung")==7&&counts.get("vi/female/nam")==77&&counts.get("vi/male/nam")==87&&counts.get("vi/female/")==59&&counts.get("vi/male/")==42&&counts.get("en/female/")==15&&counts.get("en/male/")==29);
        rejects(()->DongLaoVoiceData.catalogue(new StringReader("bad\trow")));
        for(boolean half:new boolean[]{false,true})for(int v:new int[]{1,2,3}){
            byte[] a=decoded(npy(70,64,false,half,v)),b=decoded(npy(70,64,true,half,v));
            check(Arrays.equals(a,b)&&a.length==62*64*4);
            ByteBuffer f=ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);
            for(int r=0;r<62;r++)for(int c=0;c<64;c++)check(f.getFloat()==(half?((r+c)%2==0?1f:-2f):r*100+c+.5f));
        }
        byte[] good=npy(3,64,false,false,1);
        check(decoded(good).length==3*64*4);
        rejects(()->decoded(npy(3,63,false,false,1)));
        rejects(()->decoded(Arrays.copyOf(good,good.length-1)));
        rejects(()->decoded(Arrays.copyOf(good,good.length+1)));
        byte[] bad=good.clone();bad[0]=0;rejects(()->decoded(bad));
        byte[] nan=good.clone();ByteBuffer.wrap(nan,nan.length-4,4).order(ByteOrder.LITTLE_ENDIAN).putFloat(Float.NaN);rejects(()->decoded(nan));
        byte[] inf=npy(3,64,true,true,1);inf[inf.length-1]=0x7c;inf[inf.length-2]=0;rejects(()->decoded(inf));
        Path fixture=Files.createTempFile("donglao-voice-test-",".npz");
        try{
            try(ZipOutputStream z=new ZipOutputStream(Files.newOutputStream(fixture))){
                z.putNextEntry(new ZipEntry("an-duyen.npy"));z.write(good);z.closeEntry();
            }
            check(Arrays.equals(decoded(good),DongLaoVoiceData.extract(fixture.toFile(),"an-duyen")));
            rejects(()->DongLaoVoiceData.extract(fixture.toFile(),"../an-duyen"));
            rejects(()->DongLaoVoiceData.extract(fixture.toFile(),"bich-tinh"));
            rejects(()->DongLaoVoiceData.verifyArchive(fixture.toFile(),voices));
        }finally{Files.deleteIfExists(fixture);}
        if(args.length>0){
            File archive=new File(args[0]);DongLaoVoiceData.verifyArchive(archive,voices);
            for(String id:voices.keySet()){
                byte[] voice=DongLaoVoiceData.extract(archive,id);check(voice.length>0&&voice.length<=62*64*4&&voice.length%(64*4)==0);
            }
            if(args.length>1)check(Arrays.equals(Files.readAllBytes(Paths.get(args[1])),DongLaoVoiceData.extract(archive,DongLaoVoiceData.DEFAULT)));
            System.out.println("PASS actual upstream prompts: 655 voices; default matches existing runtime");
        }
        System.out.println("PASS DongLao official catalogue, bounded prompt decode (half/float, row/column major), malformed archive rejection");
    }
}

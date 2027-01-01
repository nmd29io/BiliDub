package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Pinned DongLao v1 catalogue and bounded NPY-to-f32 decoder, no Android or extra native dependency. */
public final class DongLaoVoiceData {
    public static final String DEFAULT="bich-tinh";
    static final long ARCHIVE_BYTES=8500845;
    static final String REVISION="fb4094bdf7621174ca3f630803187eb8ca365fdc";
    static final String ARCHIVE_BLOB="c26e92b435cb03112c0020dc729ffd3560ed0765";
    static final String URL="https://raw.githubusercontent.com/DongLaoAI/donglao-tts/"+REVISION+"/src/donglaotts/voices/voices.npz";
    private static final int ROWS=4096, COLS=64, PROMPT_ROWS=62;
    private DongLaoVoiceData(){}
    public static final class Voice {
        public final String id,name,lang,gender,region;
        Voice(String id,String name,String lang,String gender,String region){this.id=id;this.name=name;this.lang=lang;this.gender=gender;this.region=region;}
        public String group(){
            String sex="female".equals(gender)?"Nữ":"Nam";
            if("en".equals(lang))return sex+" · Tiếng Anh";
            return sex+" · "+("bac".equals(region)?"Miền Bắc":"trung".equals(region)?"Miền Trung":"nam".equals(region)?"Miền Nam":"Chưa phân vùng");
        }
        public String label(){return name+" · "+group();}
    }
    static boolean id(String id){return id!=null&&id.matches("[a-z0-9]+(?:-[a-z0-9]+)*")&&id.length()<=80;}
    static Map<String,Voice> catalogue(Reader source)throws IOException{
        Map<String,Voice> result=new LinkedHashMap<>();
        try(BufferedReader in=new BufferedReader(source)){
            String line;while((line=in.readLine())!=null){
                String[] f=line.split("\t",-1);
                if(f.length!=5||!id(f[0])||f[1].isEmpty()||f[1].length()>100||
                   !Arrays.asList("vi","en").contains(f[2])||!Arrays.asList("male","female").contains(f[3])||
                   !Arrays.asList("-","bac","trung","nam").contains(f[4])||("en".equals(f[2])&&!"-".equals(f[4]))||
                   result.put(f[0],new Voice(f[0],f[1],f[2],f[3],"-".equals(f[4])?"":f[4]))!=null||result.size()>655)
                    throw new IOException("Danh mục giọng DongLao không hợp lệ");
            }
        }
        if(result.size()!=655||!result.containsKey(DEFAULT))throw new IOException("Thiếu danh mục giọng DongLao");
        return Collections.unmodifiableMap(result);
    }
    static void verifyArchive(File archive,Map<String,Voice> voices)throws Exception{
        if(archive.length()!=ARCHIVE_BYTES||!ARCHIVE_BLOB.equals(HuggingFacePolicy.digest(archive,false)))
            throw new IOException("Gói giọng không khớp bản chính thức");
        try(ZipFile z=new ZipFile(archive)){
            Set<String> remaining=new HashSet<>(voices.keySet());
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();String n=e.getName();
                if(e.isDirectory()||!n.endsWith(".npy")||!remaining.remove(n.substring(0,n.length()-4))||e.getSize()<=0||e.getSize()>4096L+ROWS*COLS*4+12)
                    throw new IOException("Gói giọng không hợp lệ");
            }
            if(!remaining.isEmpty())throw new IOException("Gói giọng thiếu dữ liệu");
        }
    }
    static byte[] extract(File archive,String voice)throws IOException{
        if(!id(voice))throw new IOException("Giọng không hợp lệ");
        try(ZipFile z=new ZipFile(archive)){
            ZipEntry entry=z.getEntry(voice+".npy");
            if(entry==null||entry.isDirectory()||entry.getSize()<=0||entry.getSize()>4096L+ROWS*COLS*4+12)
                throw new IOException("Thiếu dữ liệu giọng DongLao");
            try(InputStream in=z.getInputStream(entry)){return decode(in);}
        }
    }
    private static String field(String header,String regex)throws IOException{
        Matcher m=Pattern.compile(regex).matcher(header);
        if(!m.find())throw new IOException("NPY header không hợp lệ");
        String value=m.group(1);
        if(m.find())throw new IOException("NPY header trùng trường");
        return value;
    }
    static byte[] decode(InputStream stream)throws IOException{
        DataInputStream in=new DataInputStream(new BufferedInputStream(stream));
        byte[] magic=new byte[6];in.readFully(magic);
        if(!Arrays.equals(magic,new byte[]{(byte)0x93,'N','U','M','P','Y'}))throw new IOException("NPY không hợp lệ");
        int version=in.readUnsignedByte(),minor=in.readUnsignedByte();
        if(version<1||version>3||minor!=0)throw new IOException("NPY version không hỗ trợ");
        long headerSize=in.readUnsignedByte()|(in.readUnsignedByte()<<8);
        if(version!=1)headerSize|=(long)in.readUnsignedByte()<<16|(long)in.readUnsignedByte()<<24;
        if(headerSize<=0||headerSize>4096)throw new IOException("NPY header quá lớn");
        byte[] h=new byte[(int)headerSize];in.readFully(h);
        String header=new String(h,version==3?StandardCharsets.UTF_8:StandardCharsets.ISO_8859_1);
        String shape=field(header,"'shape'\\s*:\\s*\\(\\s*([1-9][0-9]{0,3})\\s*,\\s*64\\s*,?\\s*\\)");
        int rows=Integer.parseInt(shape);
        if(rows>ROWS)throw new IOException("NPY số frame không hợp lệ");
        String type=field(header,"'descr'\\s*:\\s*'(<f[24])'");
        boolean fortran="True".equals(field(header,"'fortran_order'\\s*:\\s*(True|False)"));
        int used=Math.min(rows,PROMPT_ROWS),total=rows*COLS;
        ByteBuffer out=ByteBuffer.allocate(used*COLS*4).order(ByteOrder.LITTLE_ENDIAN);
        for(int i=0;i<total;i++){
            int a=in.readUnsignedByte(),b=in.readUnsignedByte();
            float value=type.equals("<f2")?half(a|(b<<8)):Float.intBitsToFloat(a|(b<<8)|(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<24));
            if(!Float.isFinite(value))throw new IOException("Giọng chứa giá trị không hữu hạn");
            int row=fortran?i%rows:i/COLS,col=fortran?i/rows:i%COLS;
            if(row<used)out.putFloat((row*COLS+col)*4,value);
        }
        if(in.read()!=-1)throw new IOException("NPY dư dữ liệu");
        return out.array();
    }
    private static float half(int bits){
        int e=(bits>>>10)&31,m=bits&1023;
        float v=e==31?(m==0?Float.POSITIVE_INFINITY:Float.NaN):e==0?Math.scalb((float)m,-24):Math.scalb((float)(1024+m),e-25);
        return (bits&0x8000)==0?v:-v;
    }
}

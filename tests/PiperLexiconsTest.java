package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
class PiperLexiconsTest {
    static void ok(boolean b,String label){if(!b)throw new AssertionError(label);}
    static byte[] invalid(String name)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(out)){z.putNextEntry(new ZipEntry(name));z.write(new byte[]{1,2,3});z.closeEntry();}
        return out.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("lexicons-test").toFile();
        try{
            ok(PiperLexicons.missing(dir,"ru-RU").equals("ru_dict"),"Russian");
            ok(PiperLexicons.missing(dir,"fo").equals("fo_dict"),"Faroese");
            ok(PiperLexicons.missing(dir,"ps").equals("ps_dict"),"Pashto");
            ok(PiperLexicons.missing(dir,"vi").isEmpty()&&PiperLexicons.missing(dir,"en-us").isEmpty(),"unchanged voices");
            for(String name:new String[]{"../ru_dict","ru_dict","other"})try{PiperLexicons.install(new ByteArrayInputStream(invalid(name)),dir);throw new AssertionError("accepted invalid pack");}catch(IOException expected){}
            ok(!new File(dir,"ru_dict").exists(),"no partial install");
            if(args.length>0){try(InputStream in=new FileInputStream(args[0])){PiperLexicons.install(in,dir);}ok(PiperLexicons.complete(dir),"exact optional dictionaries");ok(PiperLexicons.missing(dir,"ru").isEmpty(),"restored voice");}
            System.out.println("PASS optional dictionary validation, traversal, hash check and exact restoration");
        }finally{PiperModels.erase(dir);}
    }
}

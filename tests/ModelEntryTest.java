package io.nmd29.wvttsbridge.runtime;

final class ModelEntryTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        ModelEntry installed=new ModelEntry("zh-int8","Zipformer","zh · offline",1048576,true,false);
        ModelEntry missing=new ModelEntry("vi-nano","NghiTTS","vi",0,false,true);
        check(installed.matches(" ZIPFORMER ",true));
        check(installed.matches("ZH-INT8",false));
        check(installed.matches("offline",false));
        check(!installed.matches("nghi",false));
        check(!missing.matches("",true)&&missing.matches("nghi",false));
        check(installed.summary().contains("1.0 MiB")&&installed.summary().contains("Đã cài"));
        check(missing.summary().contains("Chưa cài")&&missing.summary().contains("Đang chọn"));
        check(!missing.summary().contains("MiB"));
        System.out.println("PASS common model status and snapshot filtering");
    }
}

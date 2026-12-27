package io.nmd29.wvttsbridge.runtime;
public final class PiperModelDocumentsTest {
    private static void check(boolean state){if(!state)throw new AssertionError();}
    public static void main(String[] args){
        String a="0123456789abcdef0123456789abcdef",b="fedcba9876543210fedcba9876543210";
        check(PiperModelDocuments.modelId(a));check(PiperModelDocuments.fileId(a+"/onnx"));check(PiperModelDocuments.fileId(a+"/json"));
        check(PiperModelDocuments.child("voices",a));check(PiperModelDocuments.child("voices",a+"/json"));check(PiperModelDocuments.child(a,a+"/onnx"));
        check(!PiperModelDocuments.fileId(a+"/../json"));check(!PiperModelDocuments.fileId(a+"/name.txt"));check(!PiperModelDocuments.child(a,b+"/json"));
        check(!PiperModelDocuments.modelId("../"+a));check(!PiperModelDocuments.child("voices","settings.json"));
        check(!PiperModelDocuments.child(a,a));check(!PiperModelDocuments.child(a+"/onnx",a+"/json"));
        System.out.println("PASS SAF model IDs, read-only exported file allowlist and path traversal rejection");
    }
}

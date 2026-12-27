package io.nmd29.wvttsbridge.runtime;
final class ResidentModelTest {
    static int loads,closes;
    static class Fake implements AutoCloseable {
        boolean closed;Fake(){loads++;}
        public void close(){if(closed)throw new AssertionError("double close");closed=true;closes++;}
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        ResidentModel<Fake> model=new ResidentModel<>();
        Fake first=model.get("model:zh",Fake::new);
        check(first==model.get("model:zh",Fake::new)&&loads==1&&closes==0);
        check(model.matches("model:zh")&&!model.matches("model:en"));
        Fake next=model.get("model:en",Fake::new);
        check(first.closed&&!next.closed&&loads==2&&closes==1);
        model.clear();model.clear();check(next.closed&&closes==2&&!model.matches("model:en"));
        try{model.get("broken",()->{throw new java.io.IOException();});throw new AssertionError();}
        catch(java.io.IOException expected){}
        check(!model.matches("broken")&&model.status().equals("Chưa nạp"));
        Fake again=model.get("model:en",Fake::new);check(again!=next&&loads==3);
        model.clear();check(closes==3);
        System.out.println("PASS model warm/reuse, config switch, manual unload and retry after failed load");
    }
}

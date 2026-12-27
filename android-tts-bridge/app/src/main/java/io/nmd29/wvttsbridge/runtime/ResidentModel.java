package io.nmd29.wvttsbridge.runtime;

/** One resident native model, owned exclusively by its serial worker. */
public final class ResidentModel<T extends AutoCloseable> {
    public interface Factory<T>{T open()throws Exception;}
    private T value;
    private volatile String key="";
    private volatile boolean loading;
    public T get(String requested,Factory<T> factory)throws Exception{
        if(value!=null&&requested.equals(key))return value;
        clear();loading=true;
        try{T next=factory.open();if(next==null)throw new IllegalStateException("Model unavailable");value=next;key=requested;return next;}
        finally{loading=false;}
    }
    public void clear(){
        T old=value;value=null;key="";
        if(old!=null)try{old.close();}catch(Exception|LinkageError ignored){}
    }
    public boolean matches(String requested){return requested.equals(key);}
    public String status(){return loading?"Đang nạp…":key.isEmpty()?"Chưa nạp":"Đã nạp";}
}

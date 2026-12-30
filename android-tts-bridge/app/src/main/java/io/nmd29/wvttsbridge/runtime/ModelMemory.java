package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.subtitle_asr.AsrJob;
import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
import io.nmd29.wvttsbridge.playback.PlaybackService;


import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import java.util.concurrent.atomic.*;

/** Process-only model warmup and manual RAM release, not a disk/cache operation. */
public final class ModelMemory {
    private static final AtomicBoolean started=new AtomicBoolean();
    private static final AtomicLong asrGeneration=new AtomicLong(),vadGeneration=new AtomicLong();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    public static void startup(Context c){if(started.compareAndSet(false,true)){preload(c);PiperRuntime.migrateInstalled(c);}}
    public static void preload(Context c){
        Context app=c.getApplicationContext();long ag=asrGeneration.incrementAndGet(),vg=vadGeneration.incrementAndGet();
        PiperRuntime.warmSelected(app);
        // Avoid running two heavy native model initializations at the same time.
        PiperRuntime.afterWork(()->AsrJob.preload(app,()->asrGeneration.get()==ag,()->vadGeneration.get()==vg));
    }
    public static void asrSettingsChanged(Context c){
        // Applied after the previous ASR job ends, never free a model being used.
        Context app=c.getApplicationContext();long ag=asrGeneration.incrementAndGet(),vg=vadGeneration.incrementAndGet();
        AsrJob.preload(app,()->asrGeneration.get()==ag,()->vadGeneration.get()==vg);
    }
    /** Close models only while idle; opening another video cannot overtake release. */
    public static boolean unload(boolean piper,boolean asr,boolean vad,Runnable complete){return unload(piper,asr,vad,false,complete);}
    private static boolean unload(boolean piper,boolean asr,boolean vad,boolean mt,Runnable complete){
        if(!RuntimeAccess.beginMutation(PlaybackService.playbackInUse()))return false;
        if(asr)asrGeneration.incrementAndGet();if(vad)vadGeneration.incrementAndGet();
        Runnable finish=()->{
            if(mt)new Thread(()->{try{TranslationRuntime.unload();}finally{RuntimeAccess.endMutation();MAIN.post(complete);}},"mt-unload").start();
            else{RuntimeAccess.endMutation();MAIN.post(complete);}
        };
        Runnable next=()->{if(asr||vad)AsrJob.unload(asr,vad,finish);else finish.run();};
        if(piper)PiperRuntime.unloadSelected(next);else next.run();
        return true;
    }
    /** Same serialized worker protects deleting an installed ASR model from a pending warmup. */
    public static boolean changeAsrFiles(Runnable change,Runnable complete){
        if(!RuntimeAccess.beginMutation(PlaybackService.playbackInUse()))return false;
        asrGeneration.incrementAndGet();vadGeneration.incrementAndGet();
        AsrJob.unload(true,true,()->{try{change.run();}finally{RuntimeAccess.endMutation();MAIN.post(complete);}});
        return true;
    }
    public static boolean removeSherpa(Context c,java.util.function.Consumer<Boolean> complete){
        if(!RuntimeAccess.beginMutation(PlaybackService.playbackInUse()))return false;
        Context app=c.getApplicationContext();
        asrGeneration.incrementAndGet();vadGeneration.incrementAndGet();
        PiperRuntime.unloadSelected(()->AsrJob.unload(true,true,()->{
            boolean deleted;
            try{deleted=AsrRuntime.file(app).delete();}finally{RuntimeAccess.endMutation();}
            MAIN.post(()->complete.accept(deleted));
        }));
        return true;
    }
    public static void trimIdle(){if(!PlaybackService.playbackInUse()){new Thread(TranslationRuntime::unload,"mt-trim").start();asrGeneration.incrementAndGet();vadGeneration.incrementAndGet();AsrJob.trimIdle();}}
    public static void show(Activity a){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);int p=Math.round(20*a.getResources().getDisplayMetrics().density);box.setPadding(p,p/2,p,p/2);
        TextView status=new TextView(a);box.addView(status);
        TextView hint=new TextView(a);hint.setText("Nạp model đã chọn khi mở app. Giải phóng RAM khi không phát video; model và cache trên đĩa được giữ nguyên. Lần dùng tiếp theo tự nạp lại.");box.addView(hint);
        TextView message=new TextView(a);box.addView(message);
        Button load=button(a,box,"Nạp trước Piper, ASR và VAD",()->{preload(a);message.setText("Đã yêu cầu nạp model đã chọn.");});
        Button piper=button(a,box,"Giải phóng Piper",()->release(a,true,false,false,message));
        Button asr=button(a,box,"Giải phóng ASR",()->release(a,false,true,false,message));
        Button vad=button(a,box,"Giải phóng VAD",()->release(a,false,false,true,message));
        Button mt=button(a,box,"Giải phóng dịch offline",()->release(a,false,false,false,true,message));
        Button all=button(a,box,"Giải phóng tất cả",()->release(a,true,true,true,true,message));
        AlertDialog dialog=UiDialogs.alert(a).setTitle("Model trong RAM").setView(box).setNegativeButton("Đóng",null).create();
        if(!UiDialogs.show(a,dialog))return;
        Runnable poll=new Runnable(){public void run(){
            if(!dialog.isShowing())return;
            status.setText("Piper · "+PiperRuntime.memoryStatus()+"\nASR offline · "+AsrJob.status()+"\nVAD · "+AsrJob.vadStatus()+"\nDịch offline · "+TranslationRuntime.memoryStatus());
            load.setEnabled(!RuntimeAccess.busy());
            boolean idle=!PlaybackService.playbackInUse();for(Button b:new Button[]{piper,asr,vad,mt,all})b.setEnabled(idle);
            MAIN.postDelayed(this,400);
        }};
        dialog.setOnDismissListener(d->MAIN.removeCallbacks(poll));poll.run();
    }
    private static Button button(Activity a,LinearLayout box,String label,Runnable action){Button b=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(a));b.setAllCaps(false);b.setText(label);box.addView(b);b.setOnClickListener(v->action.run());return b;}
    private static void release(Activity a,boolean piper,boolean asr,boolean vad,TextView message){
        release(a,piper,asr,vad,false,message);
    }
    private static void release(Activity a,boolean piper,boolean asr,boolean vad,boolean mt,TextView message){
        if(unload(piper,asr,vad,mt,()->message.setText("Đã giải phóng model. Không xóa dữ liệu.")))message.setText("Đang giải phóng…");
        else Toast.makeText(a,"Đóng video trước khi giải phóng model.",Toast.LENGTH_SHORT).show();
    }
}

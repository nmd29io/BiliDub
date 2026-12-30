package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.os.*;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

/** Native account settings. Manual cookies are protected; QR screenshots are allowed. */
public final class BiliAccountActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(io.nmd29.wvttsbridge.shell.UiStyle.themed(base));}
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile BiliLogin job;
    private volatile int generation;
    private volatile boolean closed;
    private TextView status;
    private Button qrButton,manualButton,verifyButton,logoutButton;
    private ImageView qrImage;
    private String idleStatus="";

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);io.nmd29.wvttsbridge.shell.UiStyle.window(this);
        ScrollView scroll=new ScrollView(this);LinearLayout body=SettingsUi.column(this);scroll.addView(body);
        LinearLayout root=body;SettingsUi.section(root,"Phiên đăng nhập");body=SettingsUi.card(root);
        status=new TextView(this);status.setTextSize(15);status.setPadding(0,dp(12),0,dp(12));body.addView(status);
        qrImage=new ImageView(this);qrImage.setAdjustViewBounds(true);qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);qrImage.setContentDescription("Mã QR đăng nhập Bilibili");qrImage.setVisibility(View.GONE);
        int qrSize=Math.min(dp(260),Math.max(dp(160),getResources().getDisplayMetrics().widthPixels-dp(80)));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(qrSize,qrSize);q.gravity=Gravity.CENTER_HORIZONTAL;body.addView(qrImage,q);
        SettingsUi.section(root,"Đăng nhập và quản lý");body=SettingsUi.card(root);qrButton=button(body,"Đăng nhập QR",this::startQr);
        manualButton=button(body,"Nhập cookie thủ công",this::manual);
        verifyButton=button(body,"Kiểm tra phiên đăng nhập",this::verifySaved);
        logoutButton=button(body,"Đăng xuất khỏi BiliDub",this::logout);
        SettingsUi.screen(this,scroll,"Tài khoản Bilibili");idle();if(BiliAccountStore.exists(this))verifySaved();
    }
    private Button button(LinearLayout body,String text,Runnable action){Button b=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(this));b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->action.run());body.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));return b;}
    private void idle(){
        boolean saved=BiliAccountStore.exists(this);
        status.setText(idleStatus.isEmpty()?(saved?"Đã lưu phiên · chưa kiểm tra":"Chưa đăng nhập"):idleStatus);
        qrImage.setImageDrawable(null);qrImage.setVisibility(View.GONE);
        qrButton.setText("Đăng nhập QR");qrButton.setEnabled(true);manualButton.setEnabled(true);verifyButton.setEnabled(saved);logoutButton.setEnabled(saved);
    }
    private void cancel(){
        generation++;BiliLogin old=job;job=null;if(old!=null)old.close();
    }
    private boolean valid(int token){return !closed&&generation==token;}
    private void post(int token,Runnable run){ui.post(()->{if(valid(token))run.run();});}
    private void busy(String text,boolean qr){status.setText(text);manualButton.setEnabled(false);verifyButton.setEnabled(false);logoutButton.setEnabled(false);qrButton.setEnabled(qr);qrButton.setText(qr?"Hủy đăng nhập QR":"Đăng nhập QR");}
    private void complete(int token,String message){post(token,()->{job=null;idleStatus=message;idle();});}
    private String verifiedLabel(BiliLogin.Account account){return account.valid?"Đã đăng nhập · "+account.name+(account.vip?" · VIP":""):"Phiên đã hết hạn hoặc không hợp lệ";}
    private void startQr(){
        if(job!=null){cancel();idleStatus="Đã hủy QR";idle();return;}
        int token=++generation;BiliLogin login=new BiliLogin();job=login;busy("Đang tạo mã QR…",true);
        worker.execute(()->{
            try{
                BiliLogin.Qr qr=login.generate();Bitmap bitmap=bitmap(LoginQr.encode(qr.url));
                post(token,()->{qrImage.setImageBitmap(bitmap);qrImage.setVisibility(View.VISIBLE);status.setText("Chụp màn hình rồi quét ảnh từ thư viện Bilibili, hoặc dùng thiết bị khác.");});
                long until=SystemClock.elapsedRealtime()+180000;
                while(valid(token)&&SystemClock.elapsedRealtime()<until){
                    BiliLogin.Poll poll=login.poll(qr);
                    if(poll.code==0){
                        BiliLogin.Account account=login.verify(poll.cookie);
                        if(!account.valid){complete(token,"Không xác thực được phiên QR. Thử lại hoặc nhập cookie.");return;}
                        post(token,()->saveVerified(poll.cookie,account));return;
                    }
                    if(poll.code==86038){complete(token,"Mã QR đã hết hạn. Tạo mã mới.");return;}
                    if(poll.code!=86101&&poll.code!=86090){complete(token,"Trạng thái QR không được hỗ trợ · "+poll.code);return;}
                    int left=(int)Math.max(0,(until-SystemClock.elapsedRealtime())/1000);
                    post(token,()->status.setText((poll.code==86090?"Đã quét · xác nhận trên Bilibili":"Chờ quét QR · có thể chụp màn hình")+" · "+left+" giây"));
                    Thread.sleep(2000);
                }
                if(valid(token))complete(token,"Mã QR đã hết hạn. Tạo mã mới.");
            }catch(Exception e){if(valid(token))complete(token,"Không hoàn tất đăng nhập QR. Kiểm tra mạng hoặc thử nhập cookie.");}
            finally{login.close();}
        });
    }
    private static Bitmap bitmap(boolean[][] grid){
        int scale=6,n=grid.length+8,size=n*scale;Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        int[] pixels=new int[size*size];java.util.Arrays.fill(pixels,Color.WHITE);
        for(int y=0;y<grid.length;y++)for(int x=0;x<grid.length;x++)if(grid[y][x])for(int row=0;row<scale;row++)java.util.Arrays.fill(pixels,((y+4)*scale+row)*size+(x+4)*scale,((y+4)*scale+row)*size+(x+5)*scale,Color.BLACK);
        b.setPixels(pixels,0,size,0,0,size,size);return b;
    }
    private void manual(){
        EditText input=UiStyle.input(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setHint("SESSDATA=...; bili_jct=...");input.setSaveEnabled(false);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if(Build.VERSION.SDK_INT>=26)input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(20),0,dp(20),0);TextView note=new TextView(this);note.setText("Dán Cookie header của tài khoản Bilibili của bạn. Cần SESSDATA; các cookie khác là tùy chọn. Không gửi cookie cho người khác.");box.addView(note);box.addView(input);
        AlertDialog d=UiDialogs.alert(this).setTitle("Nhập cookie").setView(box).setPositiveButton("Kiểm tra và lưu",null).setNegativeButton("Hủy",null).create();
        d.setOnDismissListener(v->input.setText(""));if(!UiDialogs.show(this,d)){input.setText("");return;}if(d.getWindow()!=null)d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{String cookie=BiliCookie.normalize(input.getText().toString());input.setText("");d.dismiss();verify(cookie,true);}
            catch(IllegalArgumentException e){UiStyle.inputError(input,e.getMessage());}
        });
    }
    private void verifySaved(){verify(null,false);}
    private void verify(String raw,boolean save){
        cancel();int token=++generation;BiliLogin login=new BiliLogin();job=login;busy("Đang kiểm tra phiên…",false);
        worker.execute(()->{
            try{
                String cookie=save?raw:BiliAccountStore.read(this);
                if(cookie.isEmpty()){complete(token,"Chưa đăng nhập");return;}
                BiliLogin.Account a=login.verify(cookie);
                if(save&&a.valid)post(token,()->saveVerified(cookie,a));
                else complete(token,verifiedLabel(a)+(save?" · chưa lưu cookie mới":""));
            }catch(Exception e){if(valid(token))complete(token,"Không kiểm tra được phiên. Kiểm tra mạng hoặc nhập lại cookie.");}
            finally{login.close();}
        });
    }
    private void saveVerified(String cookie,BiliLogin.Account account){
        try{BiliAccountStore.save(this,cookie);idleStatus=verifiedLabel(account);}
        catch(Exception e){idleStatus="Không lưu được phiên bằng Android Keystore";}
        job=null;idle();
    }
    private void logout(){
        UiDialogs.alert(this).setTitle("Đăng xuất khỏi BiliDub?").setMessage("Xóa cookie lưu trong ứng dụng. Không đăng xuất khỏi tài khoản trên thiết bị khác.").setPositiveButton("Đăng xuất",(d,i)->{
            cancel();try{BiliAccountStore.clear(this);idleStatus="Chưa đăng nhập";}catch(Exception e){idleStatus="Không xóa được phiên";}idle();
        }).setNegativeButton("Hủy",null).show();
    }
    @Override protected void onDestroy(){closed=true;cancel();worker.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();}
}

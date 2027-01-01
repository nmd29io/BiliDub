package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.Activity;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Moves registered native controls; never owns video surface or playback. */
final class PlayerUiRenderer {
    private final Activity host;
    private final Map<String,View> mainUi,miniUi,floatingUi;
    private final List<Map<String,View>> registries;
    private final PlayerUiConfig playerUi;
    private final PlayerUiConfig.ActionHost actions;
    PlayerUiRenderer(Activity host,PlayerUiConfig config,Map<String,View> main,Map<String,View> mini,Map<String,View> floating,PlayerUiConfig.ActionHost actions){
        this.host=host;playerUi=config;mainUi=main;miniUi=mini;floatingUi=floating;this.actions=actions;registries=Arrays.asList(main,mini,floating);
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private View dynamicButton(Map<String,View> registry,String name){
        View view=registry.get(name);if(view!=null)return view;
        String label;
        switch(name){
            case "back10":label="−10";break;case "forward10":label="+10";break;case "speed":label="Tốc độ";break;
            case "volume":label="Âm lượng";break;case "pip":label="PiP";break;
            case "background":label="Nghe nền";break;case "transcript":label="Lời thoại";break;case "recovery":label="Thử lại";break;
            case "comments":label="Bình luận";break;case "related":label="Liên quan";break;case "series":label="Series";break;case "author":label="Tác giả";break;case "subtitleApi":label="API sub";break;case "textRules":label="Văn bản";break;case "general":label="Cài đặt";break;case "ttsMute":label="TTS";break;case "share":label="Chia sẻ";break;case "expand":label="Mở";break;
            default:throw new IllegalArgumentException(name);
        }
        TextView b=UiStyle.textView(host);b.setGravity(Gravity.CENTER);b.setText(label);b.setContentDescription(label);b.setTextSize(12);
        if(registry==miniUi)b.setTextColor(UiStyle.accent(host));else b.setTextColor(Color.WHITE);b.setBackground(UiStyle.ripple(host,Color.TRANSPARENT,12));
        b.setPadding(dp(3),0,dp(3),0);registry.put(name,b);return b;
    }
    private void detachUi(View v){if(v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);}
    private void bindUi(View v,String name){
        if(name.equals("time")||name.equals("space"))return;
        PlayerUiConfig.Binding b=playerUi.binding(name);
        v.setOnClickListener(w->PlayerUiConfig.dispatch(b.click,actions));v.setOnLongClickListener(b.hold.isEmpty()?null:w->{PlayerUiConfig.dispatch(b.hold,actions);return true;});
        v.setLongClickable(!b.hold.isEmpty());
        if(playerUi.buttons.containsKey(name))v.setTooltipText(String.join(" → ",b.click)+(b.hold.isEmpty()?"":" · giữ: "+String.join(" → ",b.hold)));
    }
    private void fillUi(LinearLayout row,Map<String,View> registry,List<String> names,boolean top){
        for(String name:names){
            View v=dynamicButton(registry,name);detachUi(v);bindUi(v,name);
            LinearLayout.LayoutParams p=name.equals("space")?new LinearLayout.LayoutParams(0,1,1):
                new LinearLayout.LayoutParams(name.equals("time")||name.equals("quality")||name.equals("speed")?-2:dp(playerUi.buttonDp),name.equals("time")?-2:registry==miniUi?dp(48):-1);
            row.addView(v,p);
        }
    }
    void apply(String name,LinearLayout topLeft,LinearLayout topRight,LinearLayout progressRow,LinearLayout miniBar,FrameLayout floatControls){
        PlayerUiConfig.Profile config=playerUi.profiles.get(name);
        for(View v:mainUi.values())detachUi(v);progressRow.removeAllViews();
        // Only control nodes are moved. SurfaceView, caption, seek and session are not recreated.
        fillUi(topLeft,mainUi,config.left,true);fillUi(topRight,mainUi,config.right,true);fillUi(progressRow,mainUi,config.bottom,false);
        for(View v:miniUi.values())detachUi(v);
        fillUi(miniBar,miniUi,playerUi.profiles.get("mini").bottom,false);
        for(View v:floatingUi.values())detachUi(v);
        List<String> floating=playerUi.profiles.get("floating").bottom;
        for(int i=0;i<floating.size();i++){String key=floating.get(i);View v=dynamicButton(floatingUi,key);bindUi(v,key);floatControls.addView(v,new FrameLayout.LayoutParams(dp(36),dp(36),Gravity.TOP|(i==0?Gravity.LEFT:Gravity.RIGHT)));}
    }
    void refresh(PlayerUiState state){
        for(Map<String,View> registry:registries)for(Map.Entry<String,View> e:registry.entrySet()){
            View v=e.getValue();if(v.getParent()==null)continue;
            boolean supported=state.supported(e.getKey());
            boolean visible=supported&&PlayerUiConfig.visible(playerUi.binding(e.getKey()).when,state.ready,state.playing,state.video,state.captions);
            int visibility=visible?View.VISIBLE:View.GONE;if(v.getVisibility()!=visibility)v.setVisibility(visibility);
            if(e.getKey().equals("ttsMute")&&v.isSelected()!=state.muted)v.setSelected(state.muted);
        }
    }
}

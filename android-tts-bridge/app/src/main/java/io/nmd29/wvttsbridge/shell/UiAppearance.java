package io.nmd29.wvttsbridge.shell;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.player_ui.AppearancePreview;
import io.nmd29.wvttsbridge.player_ui.SubtitleBadge;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Dynamic UI appearance registry: local-only, bounded data, no executable or remote assets. */
public final class UiAppearance {
    private static final String[] BUILTIN={"original","material-rounded","material-outlined","material-sharp","lucide"};
    private static final String[] BUILTIN_LABEL={"BiliDub Original","Material Symbols Rounded","Material Symbols Outlined","Material Symbols Sharp","Lucide"};
    private static final int MAX_BUNDLE=2_000_000,MAX_PACK=750_000,IMPORT=8620,EXPORT=8621;
    private static JSONObject library;
    private static AppearanceProfile active;
    private static int revision;
    private static java.lang.ref.WeakReference<LinearLayout> openForm=new java.lang.ref.WeakReference<>(null);
    private static final Map<String,IconArtwork> artwork=new HashMap<>();
    private static final Set<String> missing=new HashSet<>();
    private static final Map<String,JSONObject> builtinIcons=new HashMap<>();
    private UiAppearance(){}
    private static android.content.SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("dynamic_ui_appearance_v1",Context.MODE_PRIVATE);}
    private static void init(Context c){
        if(active!=null)return;
        try{library=new JSONObject(prefs(c).getString("library","{}"));active=new AppearanceProfile(library.optJSONObject("active")==null?AppearanceProfile.DEFAULT:library.getJSONObject("active").toString());}
        catch(Exception e){library=new JSONObject();active=AppearanceProfile.defaults();}
    }
    /** Immutable, view-local appearance draft. No preference writes, no global
     * active-profile swap, no catalogue/player/session work. */
    private static final class PreviewContext extends ContextWrapper {
        final AppearanceProfile profile;final int mode;final boolean dark;
        PreviewContext(Context base,AppearanceProfile profile,int mode,boolean dark){super(base);this.profile=profile;this.mode=mode;this.dark=dark;}
    }
    private static PreviewContext previewBinding(Context c){
        for(int i=0;i<16&&c!=null;i++){
            if(c instanceof PreviewContext)return (PreviewContext)c;
            if(!(c instanceof ContextWrapper))break;
            Context base=((ContextWrapper)c).getBaseContext();if(base==c)break;c=base;
        }
        return null;
    }
    static boolean isPreview(Context c){return previewBinding(c)!=null;}
    static Integer previewTheme(Context c){PreviewContext p=previewBinding(c);return p==null?null:p.mode;}
    static Boolean previewDark(Context c){PreviewContext p=previewBinding(c);return p==null?null:p.dark;}
    private static AppearanceProfile profile(Context c){init(c);PreviewContext p=previewBinding(c);return p==null?active:p.profile;}
    static Context previewContext(Activity a,AppearanceProfile p,int mode){
        boolean dark=mode==0?(a.getApplicationContext().getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES:mode!=1;
        Context base=mode==UiStyle.theme(a)?UiStyle.material(a):UiStyle.materialForMode(a,dark,mode==3);
        return new PreviewContext(base,p,mode,dark);
    }
    private static JSONObject object(JSONObject o,String k)throws JSONException{JSONObject result=o.optJSONObject(k);if(result==null){result=new JSONObject();o.put(k,result);}return result;}
    public static int color(Context c,String role,int fallback){String value=profile(c).paletteFor(UiStyle.dark(c),UiStyle.theme(c)==3).optString(role,"");return value.isEmpty()?fallback:Color.parseColor(value);}
    public static int onPrimary(Context c){int background=UiStyle.accent(c);return color(c,"onPrimary",Color.luminance(background)>.38f?Color.BLACK:Color.WHITE);}
    public static int iconDp(Context c){return profile(c).iconDp;}
    public static float slashDp(Context c){return profile(c).slashDp;}
    public static int fadeMs(Context c){return profile(c).fadeMs;}
    public static void previewFade(View sample){
        sample.animate().cancel();sample.setVisibility(View.INVISIBLE);sample.setAlpha(1);
        NativeMotion.fade(sample,true,false,fadeMs(sample.getContext()));
    }
    public static int cornerDp(Context c){return profile(c).cornerDp;}
    public static int textSp(Context c){return profile(c).textSp;}
    public static String badgeProgressStyle(Context c){return profile(c).badgeProgress;}
    public static boolean roundSubtitleBadge(Context c){return "round".equals(profile(c).badgeShape);}
    public static String loadingStyle(Context c){return profile(c).loadingStyle;}
    public static int loadingMs(Context c){return profile(c).loadingMs;}
    public static float loadingDp(Context c){return profile(c).loadingDp;}
    public static String textMode(Context c,String id){return profile(c).text.optString(id,id.equals("pinyin")?"icon":"text");}
    public static int revision(Context c){init(c);return revision;}
    public static Drawable navigationIcon(Context c,int index){
        String[] ids={"explore","following","history","account"};
        Drawable icon=drawable(c,ids[index]);
        return icon!=null?icon:c.getDrawable(new int[]{io.nmd29.wvttsbridge.R.drawable.browse_explore,io.nmd29.wvttsbridge.R.drawable.browse_following,io.nmd29.wvttsbridge.R.drawable.browse_history,io.nmd29.wvttsbridge.R.drawable.browse_personal}[index]);
    }
    public static Drawable drawable(Context c,String id){return drawable(c,profile(c),id);}
    public static Drawable drawable(Context c,String id,boolean off){
        AppearanceProfile p=profile(c);
        if(off&&AppearanceProfile.IDS.contains(id+"_off")){
            Drawable state=drawable(c,p,id+"_off");
            if(state!=null)return state;
            IconArtwork fallback=load(c,"material-rounded",id+"_off");
            if(fallback!=null)return fallback.drawable(p.strokeScale);
        }
        return drawable(c,p,id);
    }
    private static Drawable drawable(Context c,AppearanceProfile profile,String id){
        String pack=profile.overrides.optString(id,profile.pack);
        IconArtwork a=load(c,pack,id);if(a==null&&!pack.equals("original")&&!pack.equals(profile.pack))a=load(c,profile.pack,id);
        if(a==null&&(Arrays.asList("pinyin","back","playback_speed","video_quality","tts","storage","runtime","appearance","diagnostics","about","theme","icon_pack","motion","preset","import","export","chevron","dictionary","reset","typography","save").contains(id)||id.endsWith("_off")))a=load(c,"material-rounded",id);
        return a==null?null:a.drawable(profile.strokeScale);
    }
    private static IconArtwork load(Context c,String pack,String id){
        if(pack.equals("original")||!AppearanceProfile.IDS.contains(id))return null;
        String key=pack+"/"+id;if(artwork.containsKey(key))return artwork.get(key);if(missing.contains(key))return null;
        try{
            String data;
            JSONObject packs=library.optJSONObject("packs"),p=packs==null?null:packs.optJSONObject(pack);
            if(p!=null)data=p.getJSONObject("icons").getString(id);
            else{
                if(!Arrays.asList(BUILTIN).contains(pack))return null;
                JSONObject manifest=builtinIcons.get(pack);
                if(manifest==null){
                    try(InputStream in=c.getAssets().open("iconpacks/"+pack+"/manifest.json")){
                        manifest=new JSONObject(read(in,32768)).getJSONObject("icons");
                    }
                    builtinIcons.put(pack,manifest);
                }
                String path=manifest.getString(id);
                // Only trusted, packaged manifests can resolve shared SVGs. Imported packs
                // continue to use their validated in-memory icon map unchanged.
                if(path.matches("shared/[a-f0-9]{16}\\.svg"))path="iconpacks/"+path;
                else if(path.equals(id+".svg"))path="iconpacks/"+pack+"/"+path;
                else throw new IOException("Invalid built-in icon path");
                try(InputStream in=c.getAssets().open(path)){data=read(in,IconArtwork.MAX_SVG);}
            }
            IconArtwork a=IconArtwork.parse(data);artwork.put(key,a);return a;
        }catch(Exception e){missing.add(key);return null;}
    }
    private static String read(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Tệp vượt giới hạn");out.write(b,0,n);}
        return out.toString(StandardCharsets.UTF_8.name());
    }
    private static void save(Activity a,JSONObject next)throws Exception{
        AppearanceProfile p=new AppearanceProfile(next.optJSONObject("active")==null?AppearanceProfile.DEFAULT:next.getJSONObject("active").toString());
        if(next.toString().length()>MAX_BUNDLE)throw new IllegalArgumentException("Kho giao diện quá lớn");
        int[] old=colors(a);if(!prefs(a).edit().putString("library",next.toString()).commit())throw new IOException("Không lưu được");
        library=next;active=p;revision++;artwork.clear();missing.clear();
        int[] fresh=colors(a);recolor(a.getWindow().getDecorView(),old,fresh);
        if(a instanceof MainActivity)((MainActivity)a).appearanceChanged();
        LinearLayout page=a.getWindow().getDecorView().findViewWithTag("appearance-page");if(page!=null)populate(a,page);LinearLayout form=openForm.get();if(form!=null&&form.isAttachedToWindow()){recolor(form,old,fresh);populate(a,form);}
    }
    private static int[] colors(Context c){return new int[]{UiStyle.bg(c),UiStyle.surface(c),UiStyle.text(c),UiStyle.secondary(c),UiStyle.accent(c),UiStyle.outline(c),UiStyle.inactive(c)};}
    private static int replace(int c,int[] old,int[] next){for(int i=0;i<old.length;i++)if(c==old[i])return next[i];return c;}
    /** Retained pages can detach while the theme changes. Rebind once, not on every navigation. */
    private static final class PaletteBinding implements View.OnAttachStateChangeListener {
        int[] applied;int revision;
        PaletteBinding(Context c){applied=colors(c);revision=UiAppearance.revision(c);}
        public void onViewAttachedToWindow(View v){
            if(revision!=UiAppearance.revision(v.getContext()))recolor(v,applied,colors(v.getContext()));
        }
        public void onViewDetachedFromWindow(View v){}
    }
    public static void retainPalette(View root){
        if(root.getTag(io.nmd29.wvttsbridge.R.id.bili_palette_binding)!=null)return;
        PaletteBinding binding=new PaletteBinding(root.getContext());
        root.setTag(io.nmd29.wvttsbridge.R.id.bili_palette_binding,binding);root.addOnAttachStateChangeListener(binding);
    }
    public static void refreshRetainedPalette(View root){
        Object tag=root.getTag(io.nmd29.wvttsbridge.R.id.bili_palette_binding);
        if(!(tag instanceof PaletteBinding)){retainPalette(root);return;}
        PaletteBinding binding=(PaletteBinding)tag;int[] next=colors(root.getContext());
        if(binding.revision!=revision||!Arrays.equals(binding.applied,next))recolor(root,binding.applied,next);
    }
    private static void recolorDrawable(Drawable drawable,Context c,int[] old,int[] next){
        if(drawable instanceof ColorDrawable){
            ColorDrawable d=(ColorDrawable)drawable;int color=d.getColor(),n=replace(color,old,next);if(color!=n)d.setColor(n);
        }else if(drawable instanceof GradientDrawable){
            GradientDrawable d=(GradientDrawable)drawable;android.content.res.ColorStateList colors=d.getColor();
            if(colors!=null&&!colors.isStateful()){int color=colors.getDefaultColor(),n=replace(color,old,next);if(color!=n)((GradientDrawable)d.mutate()).setColor(n);}
        }else if(drawable instanceof com.google.android.material.shape.MaterialShapeDrawable){
            com.google.android.material.shape.MaterialShapeDrawable d=(com.google.android.material.shape.MaterialShapeDrawable)drawable;
            android.content.res.ColorStateList colors=d.getFillColor();
            if(colors!=null&&!colors.isStateful()){int color=colors.getDefaultColor(),n=replace(color,old,next);if(color!=n)d.setFillColor(android.content.res.ColorStateList.valueOf(n));}
        }else if(drawable instanceof LayerDrawable){
            LayerDrawable layers=(LayerDrawable)drawable;
            if(drawable instanceof RippleDrawable)((RippleDrawable)drawable).setColor(UiStyle.actionRipple(c));
            for(int i=0;i<layers.getNumberOfLayers();i++)if(layers.getId(i)!=android.R.id.mask)recolorDrawable(layers.getDrawable(i),c,old,next);
        }else if(drawable instanceof InsetDrawable)recolorDrawable(((InsetDrawable)drawable).getDrawable(),c,old,next);
    }
    private static void recolor(View v,int[] old,int[] next){
        Object tag=v.getTag(io.nmd29.wvttsbridge.R.id.bili_palette_binding);
        if(tag instanceof PaletteBinding){PaletteBinding binding=(PaletteBinding)tag;old=binding.applied;binding.applied=next;binding.revision=revision;}
        if(v instanceof SubtitleBadge)((SubtitleBadge)v).refreshAppearance();
        if(v instanceof com.google.android.material.card.MaterialCardView){com.google.android.material.card.MaterialCardView card=(com.google.android.material.card.MaterialCardView)v;int c=card.getCardBackgroundColor().getDefaultColor();card.setCardBackgroundColor(replace(c,old,next));card.setStrokeColor(replace(card.getStrokeColor(),old,next));card.setRadius(UiStyle.dp(v.getContext(),cornerDp(v.getContext())));}
        Drawable bg=v.getBackground();if(bg!=null)recolorDrawable(bg.mutate(),v.getContext(),old,next);
        boolean defaultIcon=v instanceof PlayerIconButton&&((PlayerIconButton)v).rebindDefaultAccent();
        if(v instanceof TextView&&!defaultIcon){TextView t=(TextView)v;if(!t.getTextColors().isStateful()){int c=t.getCurrentTextColor(),n=replace(c,old,next);if(c!=n)t.setTextColor(n);}}
        UiStyle.tintWidget(v);v.requestLayout();v.invalidate();if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)recolor(g.getChildAt(i),old,next);}
    }
    private static JSONObject copy()throws JSONException{return new JSONObject(library.toString());}
    private static void apply(Activity a,AppearanceProfile p)throws Exception{JSONObject next=copy();next.put("active",p.json);save(a,next);}
    private static LinkedHashMap<String,String> packs(Context c){
        init(c);LinkedHashMap<String,String> items=new LinkedHashMap<>();
        for(int i=0;i<BUILTIN.length;i++){if(i==0){items.put(BUILTIN[i],BUILTIN_LABEL[i]);continue;}try(InputStream in=c.getAssets().open("iconpacks/"+BUILTIN[i]+"/manifest.json")){items.put(BUILTIN[i],BUILTIN_LABEL[i]);}catch(Exception ignored){}}
        JSONObject custom=library.optJSONObject("packs");if(custom!=null)for(Iterator<String> it=custom.keys();it.hasNext();){String id=it.next();items.put(id,custom.optJSONObject(id).optString("name",id));}return items;
    }
    public static void show(Activity a){
        ScrollView scroll=new ScrollView(a);LinearLayout root=SettingsUi.column(a);scroll.addView(root);
        populate(a,root);
        androidx.appcompat.app.AlertDialog dialog=UiDialogs.form(a).setTitle("Giao diện").setView(scroll).create();
        openForm=new java.lang.ref.WeakReference<>(root);dialog.setOnDismissListener(d->{if(openForm.get()==root)openForm.clear();});UiDialogs.show(a,dialog);
    }
    public static void populate(Activity a,LinearLayout root){
        init(a);root.setTag("appearance-page");root.removeAllViews();
        String label=packs(a).get(active.pack);
        SettingsUi.section(root,"Tùy chỉnh");LinearLayout main=SettingsUi.card(root);
        SettingsUi.symbolRow(main,"Chủ đề",UiStyle.THEMES[UiStyle.theme(a)],"theme",()->chooseTheme(a));
        SettingsUi.symbolRow(main,"Bộ icon",label==null?active.pack:label,"icon_pack",()->choosePack(a));
        SettingsUi.symbolRow(main,"Bảng màu","Màu hệ thống hoặc tùy chỉnh","appearance",()->palette(a));
        SettingsUi.symbolRow(main,"Icon theo trạng thái","","settings",()->iconEditor(a));
        SettingsUi.symbolRow(main,"Cách hiển thị nút","Tốc độ, chất lượng và Pinyin","text_edit",()->textEditor(a));
        SettingsUi.symbolRow(main,"Hình dạng badge phụ đề",AppearanceProfile.BADGE_SHAPE_LABELS[Arrays.asList(AppearanceProfile.BADGE_SHAPES).indexOf(active.badgeShape)],"appearance",()->badgeShape(a));
        SettingsUi.symbolRow(main,"Tiến độ badge phụ đề",AppearanceProfile.BADGE_PROGRESS_LABELS[Arrays.asList(AppearanceProfile.BADGE_PROGRESS).indexOf(active.badgeProgress)],"captions",()->badgeProgress(a));
        SettingsUi.symbolRow(main,"Kích thước và kiểu chữ","","typography",()->metrics(a,false));
        SettingsUi.symbolRow(main,"Chuyển động","Loading và chuyển cảnh","motion",()->metrics(a,true));
        SettingsUi.section(root,"Preset và dữ liệu");LinearLayout presets=SettingsUi.card(root);
        SettingsUi.symbolRow(presets,"Preset đã lưu","","preset",()->presets(a));
        SettingsUi.symbolRow(presets,"Lưu preset hiện tại","","save",()->savePreset(a));
        SettingsUi.symbolRow(presets,"Nhập ZIP / JSON","","import",()->{try{openFile(a);}catch(Exception e){error(a,e);}});
        SettingsUi.symbolRow(presets,"Xuất giao diện","","export",()->{try{exportFile(a);}catch(Exception e){error(a,e);}});
        SettingsUi.symbolRow(presets,"Khôi phục mặc định","Giữ pack và preset đã nhập","reset",()->UiDialogs.alert(a).setTitle("Khôi phục giao diện?").setMessage("Giữ các pack và preset đã nhập; chỉ đặt lại giao diện đang dùng.").setPositiveButton("Khôi phục",(x,y)->{try{apply(a,AppearanceProfile.defaults());}catch(Exception e){error(a,e);}}).setNegativeButton("Hủy",null).show());
    }
    /** One native choice sheet; the preview belongs to the option being edited. */
    private static void previewChoices(Activity a,String title,String[] labels,int selected,
                                       java.util.function.IntFunction<View> sample,java.util.function.IntConsumer select){
        ScrollView scroll=new ScrollView(a);LinearLayout box=SettingsUi.column(a);SettingsUi.contentPadding(box,0);scroll.addView(box);
        final com.google.android.material.bottomsheet.BottomSheetDialog[] dialog={null};
        for(int i=0;i<labels.length;i++){
            final int index=i;
            SettingsUi.MenuCard card=SettingsUi.menuCard(box,labels[i],"",null,true,i==selected,()->{
                if(dialog[0]!=null)dialog[0].dismiss();select.accept(index);
            });
            card.preview(sample.apply(i));
        }
        dialog[0]=UiDialogs.sheet(a,title,scroll,"Đóng");UiStyle.show(a,dialog[0]);
    }
    private static AppearanceProfile candidate(Activity a,Change edit){
        try{JSONObject root=new JSONObject(active.json.toString());edit.edit(root);return new AppearanceProfile(root.toString());}
        catch(Exception e){error(a,e);return active;}
    }
    private static View sample(Activity a,AppearanceProfile candidate,String field){
        return AppearancePreview.sample(previewContext(a,candidate,UiStyle.theme(a)),field);
    }
    private static void badgeShape(Activity a){
        previewChoices(a,"Hình dạng badge phụ đề",AppearanceProfile.BADGE_SHAPE_LABELS,Arrays.asList(AppearanceProfile.BADGE_SHAPES).indexOf(active.badgeShape),
            i->sample(a,candidate(a,j->j.put("badgeShape",AppearanceProfile.BADGE_SHAPES[i])),"badgeShape"),
            i->change(a,j->j.put("badgeShape",AppearanceProfile.BADGE_SHAPES[i])));
    }
    private static void badgeProgress(Activity a){
        previewChoices(a,"Tiến độ badge phụ đề",AppearanceProfile.BADGE_PROGRESS_LABELS,Arrays.asList(AppearanceProfile.BADGE_PROGRESS).indexOf(active.badgeProgress),
            i->sample(a,candidate(a,j->j.put("badgeProgress",AppearanceProfile.BADGE_PROGRESS[i])),"badgeProgress"),
            i->change(a,j->j.put("badgeProgress",AppearanceProfile.BADGE_PROGRESS[i])));
    }
    private static void chooseTheme(Activity a){
        previewChoices(a,"Chủ đề",UiStyle.THEMES,UiStyle.theme(a),
            i->AppearancePreview.sample(previewContext(a,active,i),"theme"),i->{
            if(i==UiStyle.theme(a))return;
            new io.nmd29.wvttsbridge.settings.AndroidPreferenceStore(a).edit().put(io.nmd29.wvttsbridge.settings.PreferenceStore.THEME,i).apply();a.recreate();
        });
    }
    private static void choosePack(Activity a){
        LinkedHashMap<String,String> map=packs(a);String[] ids=map.keySet().toArray(new String[0]),labels=map.values().toArray(new String[0]);
        previewChoices(a,"Bộ icon",labels,Arrays.asList(ids).indexOf(active.pack),
            i->sample(a,candidate(a,j->j.put("pack",ids[i])),"pack"),i->change(a,j->j.put("pack",ids[i])));
    }
    private static void preview(Activity a,AppearanceProfile candidate,String label){
        LinearLayout row=SettingsUi.column(a);
        row.setGravity(Gravity.CENTER);
        row.addView(sample(a,candidate,"palette"));row.addView(sample(a,candidate,"pack"));
        UiDialogs.form(a).setTitle(label).setView(row).setPositiveButton("Áp dụng",(d,i)->{try{apply(a,candidate);}catch(Exception e){error(a,e);}}).setNegativeButton("Hủy",null).show();
    }
    private static String paletteKey(Activity a){return AppearanceProfile.paletteKey(UiStyle.dark(a),UiStyle.theme(a)==3);}
    private static JSONObject editPalette(Activity a,JSONObject root)throws JSONException{
        String key=paletteKey(a);JSONObject colors=root.optJSONObject(key);
        if(colors==null){colors=new JSONObject(active.paletteFor(UiStyle.dark(a),UiStyle.theme(a)==3).toString());root.put(key,colors);}
        return colors;
    }
    private static void paletteDraft(Activity a,JSONObject root,int index,String[] hex)throws JSONException{
        if(index==0){root.put(paletteKey(a),new JSONObject());return;}
        JSONObject palette=editPalette(a,root);int primary=Color.parseColor(hex[index]);
        palette.put("primary",hex[index]);palette.put("onPrimary",Color.luminance(primary)>.38f?"#000000":"#FFFFFF");
        int base=com.google.android.material.color.MaterialColors.getColor(UiStyle.material(a),com.google.android.material.R.attr.colorSurface,UiStyle.dark(a)?0xff141318:0xfffffbff);
        int tint=androidx.core.graphics.ColorUtils.blendARGB(base,primary,UiStyle.dark(a)?.14f:.09f);
        palette.put("surface",String.format(java.util.Locale.ROOT,"#%06X",tint&0xffffff));
    }
    private static void palette(Activity a){
        String[] labels={"Màu hệ thống / theme","Tím","Hồng","Xanh ngọc","Xanh dương","Cam","Tùy chỉnh từng màu"};
        String[] hex=UiStyle.dark(a)?new String[]{"","#D0BCFF","#F48FB1","#82D7CA","#90CAF9","#FFB77C",""}:new String[]{"","#6245A3","#A52F61","#006B60","#245FA8","#984900",""};
        String selected=active.paletteFor(UiStyle.dark(a),UiStyle.theme(a)==3).optString("primary","");
        int index=Arrays.asList(hex).indexOf(selected);if(index<0)index=6;
        previewChoices(a,"Bảng màu",labels,index,i->sample(a,i==6?active:candidate(a,j->paletteDraft(a,j,i,hex)),"palette"),i->{
            if(i==6){customColors(a);return;}change(a,j->paletteDraft(a,j,i,hex));
        });
    }
    private interface Change {void edit(JSONObject root)throws Exception;}
    private static void change(Activity a,Change change){
        try{JSONObject root=new JSONObject(active.json.toString());change.edit(root);apply(a,new AppearanceProfile(root.toString()));}catch(Exception e){error(a,e);}
    }
    private static void iconEditor(Activity a){
        String[] ids=AppearanceProfile.ICONS,labels=new String[ids.length];
        for(int i=0;i<ids.length;i++){String id=ids[i];labels[i]=id.replace("_off"," · Tắt")+"  ·  "+active.overrides.optString(id,active.pack);}
        UiDialogs.menu(a).setTitle("Icon theo trạng thái").setItems(labels,(d,i)->{
            String id=ids[i];LinkedHashMap<String,String> map=packs(a);
            ArrayList<String> keys=new ArrayList<>(),names=new ArrayList<>();keys.add("");names.add("Theo bộ icon chung");
            for(String pack:map.keySet()){
                if(id.endsWith("_off")&&load(a,pack,id)==null)continue;
                keys.add(pack);names.add(map.get(pack));
            }
            Change[] edits=new Change[keys.size()];
            for(int n=0;n<keys.size();n++){
                final String key=keys.get(n);
                edits[n]=root->{JSONObject overrides=root.getJSONObject("overrides");if(key.isEmpty())overrides.remove(id);else overrides.put(id,key);};
            }
            previewChoices(a,id.replace("_off"," · Tắt"),names.toArray(new String[0]),keys.indexOf(active.overrides.optString(id,"")),n->{
                AppearanceProfile option=candidate(a,root->{edits[n].edit(root);String base=id.endsWith("_off")?id.substring(0,id.length()-4):id;if(Arrays.asList("playback_speed","video_quality","pinyin").contains(base))root.getJSONObject("text").put(base,"icon");});
                return sample(a,option,"icon:"+id);
            },n->{change(a,edits[n]);iconEditor(a);});
        }).setNegativeButton("Đóng",null).show();
    }
    private static void textEditor(Activity a){
        String[] ids={"playback_speed","video_quality","pinyin"},labels={"Tốc độ","Chất lượng","Pinyin"},modes={"text","icon","both"};
        UiDialogs.menu(a).setTitle("Cách hiển thị nút").setItems(labels,(d,i)->
            previewChoices(a,labels[i],new String[]{"Chữ / giá trị","Icon","Icon + chữ"},Arrays.asList(modes).indexOf(textMode(a,ids[i])),
                n->sample(a,candidate(a,j->j.getJSONObject("text").put(ids[i],modes[n])),"button:"+ids[i]),
                n->{change(a,j->j.getJSONObject("text").put(ids[i],modes[n]));textEditor(a);})
        ).setNegativeButton("Đóng",null).show();
    }
    private static void customColors(Activity a){
        String[] ids={"primary","secondary","tertiary","background","surface","text","muted","outline","inactive","loading","error","onPrimary"};
        String[] names={"Màu chính","Màu phụ","Màu bổ sung","Nền","Bề mặt","Chữ","Chữ phụ","Đường viền","Tắt","Loading","Lỗi","Chữ trên màu chính"};
        String[] rows=new String[ids.length];for(int i=0;i<ids.length;i++)rows[i]=names[i]+" · "+active.paletteFor(UiStyle.dark(a),UiStyle.theme(a)==3).optString(ids[i],"Mặc định");
        UiDialogs.menu(a).setTitle("Tùy chỉnh bảng màu").setItems(rows,(d,i)->{
            LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(UiStyle.dp(a,20),0,UiStyle.dp(a,20),0);
            EditText hex=UiStyle.input(a);hex.setSingleLine();hex.setHint("#RRGGBB");hex.setText(active.paletteFor(UiStyle.dark(a),UiStyle.theme(a)==3).optString(ids[i],""));box.addView(hex);
            FrameLayout sampleBox=new FrameLayout(a);box.addView(sampleBox,new LinearLayout.LayoutParams(-1,-2));
            Runnable update=()->{
                String value=hex.getText().toString().trim();
                AppearanceProfile option=value.matches("#[a-fA-F0-9]{6}")?candidate(a,j->editPalette(a,j).put(ids[i],value)):active;
                replaceSample(a,sampleBox,option,"color:"+ids[i]);
            };
            hex.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}
                public void afterTextChanged(android.text.Editable e){}
            });update.run();
            LinearLayout swatches=new LinearLayout(a);box.addView(swatches);
            for(String value:new String[]{"#6750A4","#D0BCFF","#2196F3","#009688","#E91E63","#FF9800","#FFFFFF","#121212"}){
                View v=new View(a);v.setBackground(UiStyle.rounded(a,Color.parseColor(value),6));v.setContentDescription(value);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,UiStyle.dp(a,36),1);lp.setMargins(2,4,2,4);swatches.addView(v,lp);v.setOnClickListener(x->hex.setText(value));
            }
            androidx.appcompat.app.AlertDialog dialog=UiDialogs.alert(a).setTitle(names[i]).setView(box).setPositiveButton("Áp dụng",null).setNeutralButton("Mặc định",(x,y)->{change(a,root->editPalette(a,root).remove(ids[i]));customColors(a);}).setNegativeButton("Hủy",null).show();
            if(!dialog.isShowing())return;dialog.getButton(-1).setOnClickListener(v->{String value=hex.getText().toString().trim();if(!value.matches("#[a-fA-F0-9]{6}")){UiStyle.inputError(hex,"Dùng #RRGGBB");return;}dialog.dismiss();change(a,root->editPalette(a,root).put(ids[i],value));customColors(a);});
        }).setNegativeButton("Đóng",null).show();
    }
    private static void replaceSample(Activity a,FrameLayout target,AppearanceProfile option,String field){
        target.removeAllViews();target.addView(sample(a,option,field),new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
    }
    private static void draftSample(Activity a,FrameLayout target,JSONObject draft,String field){
        try{
            JSONObject local=new JSONObject(draft.toString());
            if(field.equals("textSp"))local.getJSONObject("text").put("playback_speed","text");
            replaceSample(a,target,new AppearanceProfile(local.toString()),field);
        }catch(Exception ignored){}
    }
    private static void metrics(Activity a,boolean motion){
        JSONObject draft;try{draft=new JSONObject(active.json.toString());}catch(Exception e){error(a,e);return;}
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(UiStyle.dp(a,20),0,UiStyle.dp(a,20),0);
        if(motion){
            String[] styles={"ring","pulse","blink","none"};Spinner style=new Spinner(a);style.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"Vòng tiến trình","Nhịp đập","Nhấp nháy","Không"}));style.setSelection(Arrays.asList(styles).indexOf(active.loadingStyle));box.addView(style);
            FrameLayout loadingSample=new FrameLayout(a);box.addView(loadingSample,new LinearLayout.LayoutParams(-1,-2));draftSample(a,loadingSample,draft,"loadingStyle");
            style.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int n,long id){try{draft.put("loadingStyle",styles[n]);draftSample(a,loadingSample,draft,"loadingStyle");}catch(Exception ignored){}}});
            metric(a,box,draft,"loadingMs","Chu kỳ loading (ms)",400,3000,100);metric(a,box,draft,"loadingDp","Nét loading (dp)",1,4,.1f);metric(a,box,draft,"fadeMs","Chuyển cảnh (ms)",0,500,10);
        }else{
            metric(a,box,draft,"iconDp","Kích thước icon (dp)",16,32,1);metric(a,box,draft,"strokeScale","Độ dày nét (icon stroke)",.5f,2,.1f);metric(a,box,draft,"slashDp","Nét gạch trạng thái tắt (dp)",1,4,.1f);metric(a,box,draft,"textSp","Cỡ chữ nút (sp)",11,18,1);metric(a,box,draft,"cornerDp","Bo góc (dp)",0,32,1);
        }
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        UiDialogs.form(a).setTitle(motion?"Chuyển động":"Kích thước").setView(scroll).setPositiveButton("Áp dụng",(d,i)->{try{apply(a,new AppearanceProfile(draft.toString()));}catch(Exception e){error(a,e);}}).setNegativeButton("Hủy",null).show();
    }
    private static void metric(Activity a,LinearLayout box,JSONObject draft,String key,String label,float min,float max,float step){
        TextView title=UiStyle.textView(a);box.addView(title);com.google.android.material.slider.Slider slider=new com.google.android.material.slider.Slider(UiStyle.material(a));UiStyle.tintWidget(slider);
        slider.setValueFrom(min);slider.setValueTo(max);slider.setStepSize(step);float value=(float)draft.optDouble(key,min);slider.setValue(Math.max(min,Math.min(max,min+Math.round((value-min)/step)*step)));title.setText(label+" · "+slider.getValue());box.addView(slider);
        FrameLayout sampleBox=new FrameLayout(a);box.addView(sampleBox,new LinearLayout.LayoutParams(-1,-2));draftSample(a,sampleBox,draft,key);
        slider.addOnChangeListener((v,n,user)->{title.setText(label+" · "+n);try{draft.put(key,step>=1?Math.round(n):Math.round(n*10)/10d);draftSample(a,sampleBox,draft,key);}catch(Exception ignored){}});
    }
    private static void savePreset(Activity a){
        EditText name=UiStyle.input(a);name.setSingleLine();name.setHint("Tên preset");
        UiDialogs.alert(a).setTitle("Lưu preset").setView(name).setPositiveButton("Lưu",(d,i)->{try{String n=name.getText().toString().trim();if(n.isEmpty()||n.length()>48)throw new IllegalArgumentException("Tên preset");JSONObject next=copy(),p=object(next,"presets");if(p.length()>=24&&!p.has(n))throw new IllegalArgumentException("Tối đa 24 preset");p.put(n,active.json);save(a,next);}catch(Exception e){error(a,e);}}).setNegativeButton("Hủy",null).show();
    }
    private static void presets(Activity a){
        JSONObject p=library.optJSONObject("presets");if(p==null||p.length()==0){Toast.makeText(a,"Chưa có preset",Toast.LENGTH_SHORT).show();return;}
        ArrayList<String> names=new ArrayList<>();p.keys().forEachRemaining(names::add);
        UiDialogs.menu(a).setTitle("Preset").setItems(names.toArray(new String[0]),(d,i)->{try{AppearanceProfile profile=new AppearanceProfile(p.getJSONObject(names.get(i)).toString());preview(a,profile,names.get(i));}catch(Exception e){error(a,e);}}).setNegativeButton("Đóng",null).show();
    }
    private static void openFile(Activity a){a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),IMPORT);}
    private static void exportFile(Activity a){a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"BiliDub-appearance.json"),EXPORT);}
    private static void error(Activity a,Exception e){Toast.makeText(a,"Giao diện: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    public static boolean result(Activity a,int code,int result,Intent data){
        if(code!=IMPORT&&code!=EXPORT)return false;if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;init(a);
        final android.net.Uri uri=data.getData();final String snapshot=library.has("active")?library.toString():active.json.toString();
        // SAF reads and validation run off the UI thread; commit only on success.
        new Thread(()->{try{
            if(code==EXPORT){try(OutputStream out=a.getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Không mở được tệp");out.write(snapshot.getBytes(StandardCharsets.UTF_8));}a.runOnUiThread(()->Toast.makeText(a,"Đã xuất giao diện",Toast.LENGTH_SHORT).show());return;}
            JSONObject imported;
            try(InputStream raw=a.getContentResolver().openInputStream(uri);BufferedInputStream in=new BufferedInputStream(raw)){
                in.mark(4);int first=in.read(),second=in.read();in.reset();
                if(first=='P'&&second=='K'){JSONObject pack=readPack(in);imported=new JSONObject();imported.put("pack",pack);}
                else{JSONObject json=new JSONObject(read(in,MAX_BUNDLE));validateBundle(json);imported=json;}
            }
            a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;try{
                JSONObject next=copy();
                if(imported.optJSONObject("pack")!=null&&!imported.has("active")){JSONObject pack=imported.getJSONObject("pack");String id=pack.getString("id");JSONObject p=object(next,"packs");if(p.length()>=24&&!p.has(id))throw new IllegalArgumentException("Tối đa 24 pack");p.put(id,pack);save(a,next);choosePack(a);}
                else{JSONObject p=object(next,"packs"),incoming=imported.optJSONObject("packs");if(incoming!=null)for(Iterator<String> it=incoming.keys();it.hasNext();){String id=it.next();if(p.length()>=24&&!p.has(id))throw new IllegalArgumentException("Tối đa 24 pack");p.put(id,incoming.getJSONObject(id));}
                    JSONObject presets=object(next,"presets"),from=imported.optJSONObject("presets");if(from!=null)for(Iterator<String> it=from.keys();it.hasNext();){String name=it.next();if(presets.length()>=24&&!presets.has(name))throw new IllegalArgumentException("Tối đa 24 preset");presets.put(name,from.getJSONObject(name));}
                    AppearanceProfile candidate=new AppearanceProfile(imported.optJSONObject("active")==null?imported.toString():imported.getJSONObject("active").toString());next.put("active",candidate.json);
                    UiDialogs.alert(a).setTitle("Nhập giao diện?").setMessage("Áp dụng màu, icon và cấu hình giao diện đã kiểm tra. Không thay đổi dữ liệu phát.").setPositiveButton("Áp dụng",(d,i)->{try{save(a,next);}catch(Exception e){error(a,e);}}).setNegativeButton("Hủy",null).show();
                }
            }catch(Exception e){error(a,e);}});
        }catch(Exception e){a.runOnUiThread(()->error(a,e));}},"appearance-file").start();return true;
    }
    private static JSONObject readPack(InputStream in)throws Exception{
        HashMap<String,String> files=new HashMap<>();int total=0;
        try(ZipInputStream zip=new ZipInputStream(in)){for(ZipEntry e;(e=zip.getNextEntry())!=null;){String n=e.getName();if(e.isDirectory())continue;if(!n.matches("(icons/)?[a-zA-Z0-9_-]+\\.(svg|json)")||files.containsKey(n)||files.size()>=64)throw new IOException("Tên tệp ZIP không hợp lệ");String content=read(zip,n.endsWith(".svg")?IconArtwork.MAX_SVG:24000);total+=content.length();if(total>MAX_PACK)throw new IOException("Pack quá lớn");files.put(n,content);}}
        JSONObject manifest=new JSONObject(files.getOrDefault("manifest.json","{}"));String id=AppearanceProfile.id(manifest.getString("id"));String name=manifest.getString("name");if(Arrays.asList(BUILTIN).contains(id))throw new IllegalArgumentException("ID dành riêng");if(name.isEmpty()||name.length()>64||manifest.getInt("version")!=1)throw new IllegalArgumentException("Manifest");
        JSONObject icons=manifest.getJSONObject("icons"),result=new JSONObject();for(Iterator<String> it=icons.keys();it.hasNext();){String key=it.next();if(!AppearanceProfile.IDS.contains(key))throw new IllegalArgumentException("Icon ID: "+key);String path=icons.getString(key),svg=files.get(path);IconArtwork.parse(svg);result.put(key,svg);}
        JSONObject p=new JSONObject();p.put("id",id);p.put("name",name);p.put("icons",result);validatePack(id,p);return p;
    }
    private static void validatePack(String id,JSONObject p)throws Exception{
        AppearanceProfile.id(id);if(Arrays.asList(BUILTIN).contains(id)||!id.equals(p.getString("id"))||p.getString("name").isEmpty()||p.getString("name").length()>64)throw new IllegalArgumentException("Pack");
        JSONObject icons=p.getJSONObject("icons");if(icons.length()==0||icons.length()>AppearanceProfile.IDS.size())throw new IllegalArgumentException("Pack rỗng hoặc quá lớn");
        for(Iterator<String> it=icons.keys();it.hasNext();){String k=it.next();if(!AppearanceProfile.IDS.contains(k))throw new IllegalArgumentException(k);IconArtwork.parse(icons.getString(k));}
    }
    private static void validateBundle(JSONObject b)throws Exception{
        if(!b.has("active")){new AppearanceProfile(b.toString());return;}
        for(Iterator<String> it=b.keys();it.hasNext();){String k=it.next();if(!Arrays.asList("active","packs","presets").contains(k))throw new IllegalArgumentException("Thuộc tính bundle: "+k);}
        new AppearanceProfile(b.getJSONObject("active").toString());
        JSONObject p=b.optJSONObject("packs");if(p!=null){if(p.length()>24)throw new IllegalArgumentException("Quá nhiều pack");for(Iterator<String> it=p.keys();it.hasNext();){String id=it.next();validatePack(id,p.getJSONObject(id));}}
        JSONObject presets=b.optJSONObject("presets");if(presets!=null){if(presets.length()>24)throw new IllegalArgumentException("Quá nhiều preset");for(Iterator<String> it=presets.keys();it.hasNext();){String n=it.next();if(n.length()>48)throw new IllegalArgumentException("Preset");new AppearanceProfile(presets.getJSONObject(n).toString());}}
    }
}

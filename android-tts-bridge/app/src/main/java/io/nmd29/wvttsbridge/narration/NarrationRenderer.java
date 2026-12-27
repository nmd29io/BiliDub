package io.nmd29.wvttsbridge.narration;

import org.json.JSONArray;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Translation -> immutable translated text -> speech rules -> synthesis. Scheduler unchanged. */
public final class NarrationRenderer implements Playback.Renderer {
    public interface Synthesis {byte[] synthesize(String language,String text,CueContext ctx,Settings config)throws Exception;}
    private final CueTranslation translation;
    private final Synthesis synthesis;
    private final Supplier<SpeechTextRules> rules;
    public NarrationRenderer(CueTranslation translation,Synthesis synthesis,Supplier<SpeechTextRules> rules){this.translation=translation;this.synthesis=synthesis;this.rules=rules;}
    public byte[] render(String language,JSONArray items,java.util.function.Consumer<String> translated)throws Exception{return renderContext(language,items,null,translated,rules.get());}
    public byte[] renderContext(String language,JSONArray items,CueContext ctx,java.util.function.Consumer<String> translated,SpeechTextRules rules)throws Exception{
        CueTranslation.Snapshot translator=translation.snapshot();
        Settings config=translator.settings;
        String text=translator.translate(language,items,ctx);
        translated.accept(text);
        text=rules.apply(text);
        return synthesis.synthesize(language,text,ctx,config);
    }
    public byte[] renderContext(String source,JSONArray items,CueContext ctx,Consumer<String> translated)throws Exception{return renderContext(source,items,ctx,translated,rules.get());}
    public void translateOnly(String source,JSONArray items,Consumer<String> translated)throws Exception{translated.accept(translation.snapshot().translate(source,items,null));}
    public void translateContext(String source,JSONArray items,CueContext ctx,Consumer<String> translated)throws Exception{translated.accept(translation.snapshot().translate(source,items,ctx));}
    public boolean deferRestore(){return true;}
    public int batchSize(){return translation.batchSize();}
    public boolean supportsMergedSpeech(){return true;}
    public byte[] synthesizeSpoken(String source,String spoken,CueContext ctx)throws Exception{return synthesis.synthesize(source,spoken,ctx,translation.snapshot().settings);}
    public Map<Integer,String> restore(String track,String source,String group,String[] keys){return translation.restore(track,source,group,keys);}
    public void cancel(){translation.cancel();}
}

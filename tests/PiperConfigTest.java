package io.nmd29.wvttsbridge.runtime;
import java.nio.*;
public final class PiperConfigTest {
    public static void main(String[] args)throws Exception{
        String j="{\"audio\":{\"sample_rate\":22050},\"espeak\":{\"voice\":\"vi\"},\"phoneme_type\":\"espeak\",\"num_symbols\":4,\"num_speakers\":1,\"phoneme_id_map\":{\"_\":[0],\"^\":[1],\"$\":[2],\"a\":[3]}}";
        PiperConfig c=PiperConfig.parse(j,"doanhdoanh");
        if(!"vi".equals(c.language)||!"doanhdoanh".equals(c.name)||c.sampleRate!=22050)throw new AssertionError("Config without language metadata");
        try{PiperConfig.parse(j.replace("[3]","[5]"),"bad");throw new AssertionError("Invalid ID accepted");}catch(java.io.IOException expected){}
        if(PiperModels.validId("../test")||!PiperModels.validId("0123456789abcdef0123456789abcdef"))throw new AssertionError("ID validation");
        byte[] wav=PiperRuntime.wav(new byte[]{1,2,3,4},22050);
        ByteBuffer b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        if(wav.length!=48||b.getInt(4)!=40||b.getShort(20)!=1||b.getShort(22)!=1||b.getInt(24)!=22050||b.getInt(28)!=44100||b.getShort(34)!=16||b.getInt(40)!=4)throw new AssertionError("WAV header");
        System.out.println("Piper config and PCM16 WAV OK");
    }
}

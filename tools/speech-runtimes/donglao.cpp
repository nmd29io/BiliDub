#include <jni.h>
#include "dtts_c.h"
#include "sea_g2p.h"
#include <string>
#include <vector>
#include <sstream>
#include <fstream>
#include <cmath>
#include <algorithm>
#include <cstdint>
#include <memory>

extern "C" char *bilidub_sea_g2p_raw(const sea_g2p *,const char *);
struct Holder {
    dtts_engine *engine=nullptr;sea_g2p *g2p=nullptr;std::vector<float> voice;
    ~Holder(){if(engine)dtts_free(engine);if(g2p)sea_g2p_close(g2p);}
};
static void fail(JNIEnv *env,const char *msg){
    if(!env->ExceptionCheck())env->ThrowNew(env->FindClass("java/io/IOException"),msg);
}
static std::string path(JNIEnv *env,jstring s){
    const char *p=env->GetStringUTFChars(s,nullptr);if(!p)return {};
    std::string result(p);env->ReleaseStringUTFChars(s,p);return result;
}
#define JNI_FN(name) Java_io_nmd29_wvttsbridge_runtime_DongLaoRuntime_native##name
extern "C" JNIEXPORT jlong JNICALL JNI_FN(Open)(JNIEnv *env,jclass,jstring model,jstring dict,jstring voice){
    try{
        auto m=path(env,model),d=path(env,dict),v=path(env,voice);
        if(env->ExceptionCheck())return 0;
        Holder *h=new Holder;
        std::unique_ptr<Holder> guard(h);
        std::ifstream stream(v,std::ios::binary|std::ios::ate);auto size=stream.tellg();
        if(size<=0||size>62*64*4||size%(64*4)!=0){fail(env,"DongLao: invalid voice");return 0;}
        h->voice.resize(static_cast<size_t>(size)/4);stream.seekg(0);stream.read(reinterpret_cast<char*>(h->voice.data()),size);
        if(!stream||sea_g2p_abi_version()!=1){fail(env,"DongLao: invalid voice/G2P");return 0;}
        h->g2p=sea_g2p_open(d.c_str());if(!h->g2p){fail(env,"DongLao: cannot open SEA G2P");return 0;}
        auto opts=dtts_default_options();opts.lm_threads=2;opts.dec_threads=2;opts.kv_f16=1;opts.poll=0;opts.use_mmap=1;
        h->engine=dtts_create(m.c_str(),&opts);
        if(!h->engine||dtts_sample_rate(h->engine)!=24000||dtts_voice_dim(h->engine)!=64||dtts_speaker_dim(h->engine)!=0||h->voice.size()/64>static_cast<size_t>(dtts_max_voice_frames(h->engine))){
            fail(env,"DongLao: incompatible v1 GGUF");return 0;
        }
        return reinterpret_cast<jlong>(guard.release());
    }catch(...){fail(env,"DongLao: model load failed");return 0;}
}
struct Audio {std::vector<int16_t> samples;bool too_long=false;};
static int collect(const float *pcm,size_t n,void *user){
    auto *out=static_cast<Audio*>(user);
    if(n>480000-out->samples.size()){out->too_long=true;return 1;}
    try{for(size_t i=0;i<n;i++){
        float x=std::isfinite(pcm[i])?std::clamp(pcm[i],-1.f,1.f):0;
        out->samples.push_back(static_cast<int16_t>(std::lrint(x*32767.f)));
    }}catch(...){out->too_long=true;return 1;}return 0;
}
extern "C" JNIEXPORT jbyteArray JNICALL JNI_FN(Synthesize)(JNIEnv *env,jclass,jlong handle,jbyteArray text,jboolean vietnamese){
    try{
        auto *h=reinterpret_cast<Holder*>(handle);jsize len=env->GetArrayLength(text);
        if(!h||len<=0||len>8192){fail(env,"DongLao: invalid text");return nullptr;}
        std::string input(len,'\0');env->GetByteArrayRegion(text,0,len,reinterpret_cast<jbyte*>(input.data()));
        if(env->ExceptionCheck())return nullptr;
        if(input.find('\0')!=std::string::npos){fail(env,"DongLao: invalid text");return nullptr;}
        std::string phones;
        if(vietnamese){
            char *p=sea_g2p_phonemize(h->g2p,input.c_str(),0);
            if(!p){fail(env,"DongLao: G2P failed");return nullptr;}phones=p;sea_g2p_string_free(p);
        }else{
            std::istringstream words(input);std::string w;
            while(words>>w){char *p=bilidub_sea_g2p_raw(h->g2p,w.c_str());if(!p){fail(env,"DongLao: G2P failed");return nullptr;}if(!phones.empty())phones+=' ';phones+=p;sea_g2p_string_free(p);}
        }
        if(phones.size()>16384){fail(env,"DongLao: phonemes too long");return nullptr;}
        std::istringstream chunks(phones);std::string normalized,part;while(chunks>>part){if(!normalized.empty())normalized+=' ';normalized+=part;}
        int32_t ids[1024];int dropped=0,n=dtts_ids_from_phonemes(h->engine,normalized.c_str(),ids,1024,&dropped);
        if(n<=0||n>=1024||n>768){fail(env,"DongLao: invalid phoneme sequence");return nullptr;}
        Audio audio;auto params=dtts_default_params();params.seed=0;params.overlap=0;params.max_sec=20;
        if(dtts_stream(h->engine,ids,n,h->voice.data(),h->voice.size()/64,&params,collect,&audio,nullptr)!=0||audio.too_long||audio.samples.empty()){
            fail(env,"DongLao: synthesis failed");return nullptr;
        }
        auto count=static_cast<jsize>(audio.samples.size()*2);auto result=env->NewByteArray(count);
        if(result)env->SetByteArrayRegion(result,0,count,reinterpret_cast<const jbyte*>(audio.samples.data()));
        return result;
    }catch(...){fail(env,"DongLao: synthesis failed");return nullptr;}
}
extern "C" JNIEXPORT void JNICALL JNI_FN(Close)(JNIEnv *,jclass,jlong handle){delete reinterpret_cast<Holder*>(handle);}

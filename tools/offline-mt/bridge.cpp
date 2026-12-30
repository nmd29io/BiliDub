// Hachimi2 compact graph adapter, one source and greedy decoding. Model: ngocdang83,
// Hachimi2-30-QT v1.0 (CC BY-SA 4.0); graph interface documented in upstream onnx/README.md.
#include <jni.h>
#include <onnxruntime_cxx_api.h>
#include <sentencepiece_processor.h>
#include <array>
#include <vector>
#include <string>
#include <memory>
#include <stdexcept>
#include <cmath>
#include <limits>

namespace {
struct Model {
    Ort::Env env{ORT_LOGGING_LEVEL_WARNING,"BiliDub-MT"};
    Ort::SessionOptions opts;
    Ort::Session encoder{nullptr}, decoder{nullptr};
    sentencepiece::SentencePieceProcessor src,tgt;
    explicit Model(const std::string& dir) {
        opts.SetIntraOpNumThreads(2); opts.SetInterOpNumThreads(1);
        opts.SetExecutionMode(ORT_SEQUENTIAL);
        opts.AddConfigEntry("session.intra_op.allow_spinning","0");
        opts.AddConfigEntry("session.inter_op.allow_spinning","0");
        opts.DisableCpuMemArena(); opts.DisableMemPattern();
        opts.SetGraphOptimizationLevel(GraphOptimizationLevel::ORT_ENABLE_ALL);
        encoder=Ort::Session(env,(dir+"/encoder.onnx").c_str(),opts);
        decoder=Ort::Session(env,(dir+"/decoder.onnx").c_str(),opts);
        auto s=src.Load(dir+"/source.spm"); if(!s.ok())throw std::runtime_error(s.ToString());
        s=tgt.Load(dir+"/target.spm"); if(!s.ok())throw std::runtime_error(s.ToString());
    }
};
Model& model(jlong h){if(!h)throw std::runtime_error("Model not loaded");return *reinterpret_cast<Model*>(h);}
void error(JNIEnv* e,const char* s){if(!e->ExceptionCheck())e->ThrowNew(e->FindClass("java/io/IOException"),s);}
std::string bytes(JNIEnv* e,jbyteArray a){
    if(!a)throw std::runtime_error("Missing text");
    std::string s(e->GetArrayLength(a),'\0');
    e->GetByteArrayRegion(a,0,s.size(),reinterpret_cast<jbyte*>(s.data()));return s;
}
jbyteArray bytes(JNIEnv* e,const std::string& s){
    auto a=e->NewByteArray(s.size());if(a)e->SetByteArrayRegion(a,0,s.size(),reinterpret_cast<const jbyte*>(s.data()));return a;
}
void check(const Ort::Value& v,ONNXTensorElementDataType type,const std::vector<int64_t>& shape){
    auto info=v.GetTensorTypeAndShapeInfo();
    if(info.GetElementType()!=type||info.GetShape()!=shape)throw std::runtime_error("Unexpected Hachimi2 tensor shape");
}
}
#define MT(name) Java_io_nmd29_wvttsbridge_runtime_TranslationRuntime_##name
extern "C" JNIEXPORT jlong JNICALL MT(nativeOpen)(JNIEnv* e,jclass,jstring path){
    const char* p=e->GetStringUTFChars(path,nullptr);if(!p)return 0;
    std::string dir(p);e->ReleaseStringUTFChars(path,p);
    try{return reinterpret_cast<jlong>(new Model(dir));}catch(const std::exception& ex){error(e,ex.what());return 0;}
}
extern "C" JNIEXPORT void JNICALL MT(nativeClose)(JNIEnv*,jclass,jlong h){delete reinterpret_cast<Model*>(h);}
extern "C" JNIEXPORT jobjectArray JNICALL MT(nativeEncode)(JNIEnv* e,jclass,jlong h,jbyteArray text){
    try{
        std::vector<std::string> pieces;auto status=model(h).src.Encode(bytes(e,text),&pieces);
        if(!status.ok())throw std::runtime_error(status.ToString());
        if(pieces.size()>511)throw std::runtime_error("Source exceeds 511 tokens");
        auto result=e->NewObjectArray(pieces.size(),e->FindClass("[B"),nullptr);
        for(size_t i=0;i<pieces.size()&&!e->ExceptionCheck();i++){auto p=bytes(e,pieces[i]);e->SetObjectArrayElement(result,i,p);e->DeleteLocalRef(p);}
        return result;
    }catch(const std::exception& ex){error(e,ex.what());return nullptr;}
}
extern "C" JNIEXPORT jbyteArray JNICALL MT(nativeDecode)(JNIEnv* e,jclass,jlong h,jobjectArray a){
    try{
        std::vector<std::string> pieces;
        for(int i=0;i<e->GetArrayLength(a);i++){auto p=static_cast<jbyteArray>(e->GetObjectArrayElement(a,i));pieces.push_back(bytes(e,p));e->DeleteLocalRef(p);}
        std::string text;auto status=model(h).tgt.Decode(pieces,&text);
        if(!status.ok())throw std::runtime_error(status.ToString());
        return bytes(e,text);
    }catch(const std::exception& ex){error(e,ex.what());return nullptr;}
}
extern "C" JNIEXPORT jintArray JNICALL MT(nativeInfer)(JNIEnv* e,jclass,jlong h,jlongArray input,jobject active){
    try{
        auto& m=model(h);int64_t size=e->GetArrayLength(input);
        if(size<1||size>512)throw std::runtime_error("Invalid encoder length");
        jclass cls=e->FindClass("java/util/function/BooleanSupplier");
        jmethodID get=e->GetMethodID(cls,"getAsBoolean","()Z");
        auto current=[&](){bool ok=e->CallBooleanMethod(active,get);if(e->ExceptionCheck()||!ok)throw std::runtime_error("Cancelled");};
        current();
        std::vector<int64_t> ids(size),mask(size,1);
        std::vector<jlong> javaIds(size);e->GetLongArrayRegion(input,0,size,javaIds.data());
        for(int i=0;i<size;i++){ids[i]=javaIds[i];if(ids[i]<0||ids[i]>=11696)throw std::runtime_error("Invalid source ID");}
        auto memory=Ort::MemoryInfo::CreateCpu(OrtArenaAllocator,OrtMemTypeDefault);
        std::array<int64_t,2> srcShape{1,size};
        auto tensor=[&](int64_t* data,size_t n,const int64_t* dims,size_t rank){return Ort::Value::CreateTensor<int64_t>(memory,data,n,dims,rank);};
        std::array<Ort::Value,2> source{tensor(ids.data(),size,srcShape.data(),2),tensor(mask.data(),size,srcShape.data(),2)};
        const char* encoderIn[]={"input_ids","attention_mask"};const char* encoderOut[]={"cross_kv"};
        auto enc=m.encoder.Run(Ort::RunOptions{nullptr},encoderIn,source.data(),2,encoderOut,1);
        check(enc[0],ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT,{1,4,8,size,56});
        float dummy=0;std::array<int64_t,5> empty{1,4,8,0,56};
        Ort::Value past=Ort::Value::CreateTensor<float>(memory,&dummy,0,empty.data(),5);
        const char* decoderIn[]={"token","attention_mask","cross_kv","source_index","past_kv","parent"};
        const char* decoderOut[]={"logits","present_kv"};
        int64_t token=0,index=0,parent=0;int64_t single[]={1},one[]={1,1};
        std::vector<jint> result;bool ended=false;
        for(int step=0;step<256;step++){
            current();
            // Move owning values through Run, then take ownership back. No growing Java KV copies.
            std::array<Ort::Value,6> inputs{
                tensor(&token,1,one,2),tensor(mask.data(),size,srcShape.data(),2),
                std::move(enc[0]),tensor(&index,1,single,1),
                std::move(past),tensor(&parent,1,single,1)};
            auto out=m.decoder.Run(Ort::RunOptions{nullptr},decoderIn,inputs.data(),6,decoderOut,2);
            enc[0]=std::move(inputs[2]);past=std::move(out[1]);
            check(out[0],ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT,{1,11696});
            check(past,ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT,{1,4,8,step+1,56});
            const float* scores=out[0].GetTensorData<float>();
            int best=-1;float score=-std::numeric_limits<float>::infinity();
            for(int i=0;i<11696;i++){
                if(i==0||(i==2&&step==0)||!std::isfinite(scores[i]))continue;
                if(scores[i]>score){score=scores[i];best=i;}
            }
            if(best<0)throw std::runtime_error("No valid decoder token");
            if(best==2){ended=true;break;}
            result.push_back(best);token=best;
        }
        current();if(!ended)throw std::runtime_error("Decoder exceeded 256 tokens");
        auto a=e->NewIntArray(result.size());if(a)e->SetIntArrayRegion(a,0,result.size(),result.data());return a;
    }catch(const std::exception& ex){error(e,ex.what());return nullptr;}
}

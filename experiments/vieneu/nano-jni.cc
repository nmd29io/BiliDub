// Built INSIDE Sherpa's JNI target. No additional Android ONNX runtime.
#include "nano.h"
#include <jni.h>

using bilidub_nano::Engine;
namespace {
void error(JNIEnv* e,const char* msg){e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),msg);}
template<typename Array> std::vector<float> floats(JNIEnv* e,Array value){
  if(!value)throw std::invalid_argument("voice array");
  auto n=e->GetArrayLength(value);
  if(n!=192&&n!=12800)throw std::invalid_argument("voice shape");
  std::vector<float> v(n);e->GetFloatArrayRegion(value,0,n,v.data());return v;
}
}
extern "C" JNIEXPORT jlong JNICALL Java_com_k2fsa_sherpa_onnx_BiliNanoExperiment_open(JNIEnv* e,jclass,jstring path,jint threads){
  if(!path){error(e,"model path");return 0;}
  const char* dir=e->GetStringUTFChars(path,nullptr);
  if(!dir)return 0;
  try{std::string copy(dir);e->ReleaseStringUTFChars(path,dir);dir=nullptr;return reinterpret_cast<jlong>(new Engine(copy,threads));}
  catch(...){if(dir)e->ReleaseStringUTFChars(path,dir);error(e,"Nano graph initialization failed");return 0;}
}
extern "C" JNIEXPORT jfloatArray JNICALL Java_com_k2fsa_sherpa_onnx_BiliNanoExperiment_generate(JNIEnv* e,jclass,jlong handle,jlongArray tokens,
    jlong bos,jlong eos,jlong pad,jfloatArray spk,jfloatArray style,jfloatArray nullspk,jfloatArray nullstyle,
    jfloat fps,jint steps,jfloat cfg,jfloat sway,jfloat speed,jint seed){
  try{
    if(!handle||!tokens||e->GetArrayLength(tokens)>1024)throw std::invalid_argument("tokens");
    std::vector<jlong> ids(e->GetArrayLength(tokens));
    e->GetLongArrayRegion(tokens,0,ids.size(),ids.data());
    auto wav=reinterpret_cast<Engine*>(handle)->generate({ids.begin(),ids.end()},bos,eos,pad,floats(e,spk),floats(e,style),floats(e,nullspk),floats(e,nullstyle),fps,steps,cfg,sway,speed,seed);
    auto result=e->NewFloatArray(wav.size());if(result)e->SetFloatArrayRegion(result,0,wav.size(),wav.data());return result;
  }catch(...){error(e,"Nano synthesis failed");return nullptr;}
}
extern "C" JNIEXPORT void JNICALL Java_com_k2fsa_sherpa_onnx_BiliNanoExperiment_close(JNIEnv*,jclass,jlong handle){
  delete reinterpret_cast<Engine*>(handle);
}

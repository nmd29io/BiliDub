#include "nano-text.h"
#include <jni.h>

namespace {
std::string string_bytes(JNIEnv* e,jbyteArray b,size_t max){
  if(!b||e->GetArrayLength(b)<=0||static_cast<size_t>(e->GetArrayLength(b))>max)throw std::invalid_argument("UTF-8 bytes");
  std::string s(e->GetArrayLength(b),'\0');
  e->GetByteArrayRegion(b,0,s.size(),reinterpret_cast<jbyte*>(s.data()));
  if(e->ExceptionCheck()||s.find('\0')!=std::string::npos)throw std::invalid_argument("UTF-8 bytes");
  return s;
}
void error(JNIEnv* e,const char* msg){if(!e->ExceptionCheck())e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),msg);}
}
using bilidub_nano::TextEngine;
extern "C" JNIEXPORT jlong JNICALL Java_com_k2fsa_sherpa_onnx_BiliNanoText_open(JNIEnv* e,jclass,jbyteArray dir,jbyteArray dict,jint threads){
  try{return reinterpret_cast<jlong>(new TextEngine(string_bytes(e,dir,4096),string_bytes(e,dict,4096),threads));}
  catch(...){error(e,"Nano text initialization failed");return 0;}
}
extern "C" JNIEXPORT jfloatArray JNICALL Java_com_k2fsa_sherpa_onnx_BiliNanoText_generate(JNIEnv* e,jclass,jlong handle,jbyteArray text,jint steps,jint seed){
  try{
    if(!handle)throw std::invalid_argument("closed");
    auto wav=reinterpret_cast<TextEngine*>(handle)->generate(string_bytes(e,text,4096),steps,seed);
    auto arr=e->NewFloatArray(wav.size());
    if(arr)e->SetFloatArrayRegion(arr,0,wav.size(),wav.data());
    return arr;
  }catch(...){error(e,"Nano text synthesis failed");return nullptr;}
}
extern "C" JNIEXPORT void JNICALL Java_com_k2fsa_sherpa_onnx_BiliNanoText_close(JNIEnv*,jclass,jlong h){delete reinterpret_cast<TextEngine*>(h);}

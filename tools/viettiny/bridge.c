#include "frontend.h"
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>

static char *bytes(JNIEnv *env,jbyteArray array,size_t *len,size_t max){
    if(!array)return NULL;
    jsize n=(*env)->GetArrayLength(env,array);
    if(n<=0||(size_t)n>max)return NULL;
    char *b=malloc((size_t)n+1);if(!b)return NULL;
    (*env)->GetByteArrayRegion(env,array,0,n,(jbyte *)b);
    if((*env)->ExceptionCheck(env)){free(b);return NULL;}
    b[n]=0;*len=(size_t)n;return b;
}

JNIEXPORT jlong JNICALL Java_io_nmd29_wvttsbridge_runtime_VietTinyText_nativeOpen
  (JNIEnv *env,jclass cls,jbyteArray source,jbyteArray lexicon,jstring ort,jstring letters){
    (void)cls;
    size_t sn=0,ln=0;
    char *s=bytes(env,source,&sn,128*1024);
    char *l=s?bytes(env,lexicon,&ln,8*1024*1024):NULL;
    if(!s||!l||!ort||!letters||(*env)->ExceptionCheck(env)){free(s);free(l);return 0;}
    const char *o=(*env)->GetStringUTFChars(env,ort,NULL);
    const char *p=o?(*env)->GetStringUTFChars(env,letters,NULL):NULL;
    VietTinyFrontend *vt=NULL;
    if(s&&l&&o&&p&&!(*env)->ExceptionCheck(env))vt=vt_open(s,sn,l,ln,o,p);
    if(o)(*env)->ReleaseStringUTFChars(env,ort,o);
    if(p)(*env)->ReleaseStringUTFChars(env,letters,p);
    free(s);free(l);return (jlong)(intptr_t)vt;
}
JNIEXPORT jbyteArray JNICALL Java_io_nmd29_wvttsbridge_runtime_VietTinyText_nativeRead
  (JNIEnv *env,jclass cls,jlong handle,jbyteArray input){
    (void)cls;
    size_t n=0,len=0;char *text=bytes(env,input,&n,16384);
    if(!text)return NULL;
    char *out=vt_read((VietTinyFrontend *)(intptr_t)handle,text,n,&len);free(text);
    if(!out)return NULL;
    jbyteArray result=(*env)->NewByteArray(env,(jsize)len);
    if(result&&len)(*env)->SetByteArrayRegion(env,result,0,(jsize)len,(const jbyte *)out);
    free(out);return result;
}
JNIEXPORT void JNICALL Java_io_nmd29_wvttsbridge_runtime_VietTinyText_nativeClose
  (JNIEnv *env,jclass cls,jlong handle){
    (void)env;(void)cls;vt_close((VietTinyFrontend *)(intptr_t)handle);
}

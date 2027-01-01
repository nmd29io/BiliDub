#include <jni.h>
#include "tinyasr.h"
#include <stdlib.h>
#include <string.h>
#include <stdint.h>

typedef struct { tinyasr_models *model; char lang[32]; } holder;
static void fail(JNIEnv *env, const char *s) {
    if (!(*env)->ExceptionCheck(env)) (*env)->ThrowNew(env, (*env)->FindClass(env,"java/io/IOException"),s);
}
#define JNI_FN(name) Java_io_nmd29_wvttsbridge_subtitle_1asr_TinyAsrRuntime_native##name
JNIEXPORT jlong JNICALL JNI_FN(Open)(JNIEnv *env,jclass cls,jstring path,jstring vad,jstring language) {
    (void)cls;
    const char *p=(*env)->GetStringUTFChars(env,path,0),*v=(*env)->GetStringUTFChars(env,vad,0),*l=(*env)->GetStringUTFChars(env,language,0);
    holder *h=NULL;char err[512]={0};
    if(p&&v&&l&&strlen(l)<32&&tinyasr_version()==10) {
        h=calloc(1,sizeof(*h));
        if(h) {
            h->model=tinyasr_load_file(p,v,err,sizeof(err));
            if(h->model) {
                strcpy(h->lang,l);tinyasr_set_threads(h->model,2);
                tinyasr_file *test=tinyasr_file_new(h->model,l,1,err,sizeof(err));
                if(test)tinyasr_file_free(test);
                else {tinyasr_free(h->model);h->model=NULL;}
            }
            if(!h->model){free(h);h=NULL;}
        }
    }
    if(p)(*env)->ReleaseStringUTFChars(env,path,p);
    if(v)(*env)->ReleaseStringUTFChars(env,vad,v);
    if(l)(*env)->ReleaseStringUTFChars(env,language,l);
    if(!h)fail(env,"TinyASR: model/VAD/language incompatible");
    return (jlong)(intptr_t)h;
}
static int drain(tinyasr_file *f,char *out,size_t *used) {
    const char *s;
    while((s=tinyasr_file_next(f))!=NULL){
        size_t n=strlen(s);
        if(*used+n+2>1024*1024)return 0;
        if(*used>1)out[(*used)++]=',';
        memcpy(out+*used,s,n);*used+=n;
    }
    return 1;
}
JNIEXPORT jbyteArray JNICALL JNI_FN(Decode)(JNIEnv *env,jclass cls,jlong handle,jfloatArray pcm) {
    (void)cls;holder *h=(holder*)(intptr_t)handle;
    jsize n=(*env)->GetArrayLength(env,pcm);
    if(!h||n<=0||n>16000*120){fail(env,"TinyASR: invalid PCM");return NULL;}
    char err[512]={0};
    tinyasr_file *f=tinyasr_file_new(h->model,h->lang,1,err,sizeof(err));
    char *out=malloc(1024*1024+1);jbyteArray result=NULL;
    if(!f||!out){fail(env,"TinyASR: cannot create session");goto done;}
    size_t used=1;out[0]='[';float chunk[4096];
    for(jsize at=0;at<n;){
        jsize take=n-at>4096?4096:n-at;
        (*env)->GetFloatArrayRegion(env,pcm,at,take,chunk);
        if((*env)->ExceptionCheck(env))goto done;
        tinyasr_file_push(f,chunk,take);at+=take;
        if(!drain(f,out,&used)){fail(env,"TinyASR: result too large");goto done;}
    }
    tinyasr_file_finish(f);
    if(!drain(f,out,&used)){fail(env,"TinyASR: result too large");goto done;}
    out[used++]=']';result=(*env)->NewByteArray(env,(jsize)used);
    if(result)(*env)->SetByteArrayRegion(env,result,0,(jsize)used,(const jbyte*)out);
done:
    tinyasr_file_free(f);free(out);return result;
}
JNIEXPORT void JNICALL JNI_FN(Close)(JNIEnv *env,jclass cls,jlong handle) {
    (void)env;(void)cls;holder *h=(holder*)(intptr_t)handle;
    if(h){tinyasr_free(h->model);free(h);}
}

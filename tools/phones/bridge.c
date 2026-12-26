// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>
#include <espeak-ng/speak_lib.h>
#include <stdlib.h>
#include <string.h>

// All calls are serialized by PiperPhones. Never pass JNI modified UTF-8 as speech text.
JNIEXPORT jbyteArray JNICALL Java_io_nmd29_wvttsbridge_PiperPhones_ipa(
    JNIEnv *env, jclass cls, jstring root, jstring voice, jbyteArray input) {
    static int ready;
    (void)cls;
    if (!ready) {
        const char *dir=(*env)->GetStringUTFChars(env,root,NULL);
        if (!dir) return NULL;
        int rate=espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS,0,dir,espeakINITIALIZE_DONT_EXIT);
        (*env)->ReleaseStringUTFChars(env,root,dir);
        if (rate<=0) return NULL;
        ready=1;
    }
    const char *name=(*env)->GetStringUTFChars(env,voice,NULL);
    if (!name) return NULL;
    espeak_ERROR status=espeak_SetVoiceByName(name);
    (*env)->ReleaseStringUTFChars(env,voice,name);
    if (status!=EE_OK) return NULL;
    jsize len=(*env)->GetArrayLength(env,input);
    if (len<=0 || len>65536) return NULL;
    char *text=calloc((size_t)len+1,1);
    if (!text) return NULL;
    (*env)->GetByteArrayRegion(env,input,0,len,(jbyte*)text);
    if ((*env)->ExceptionCheck(env) || memchr(text,0,len)) { free(text);return NULL; }
    const void *cursor=text;
    const size_t limit=262144;
    char *out=malloc(limit);
    if (!out) { free(text);return NULL; }
    size_t used=0;
    jbyteArray result=NULL;
    while(cursor && *(const char*)cursor){
        const void *before=cursor;
        const char *ipa=espeak_TextToPhonemes(&cursor,espeakCHARS_UTF8,espeakPHONEMES_IPA);
        if (!ipa || cursor==before) goto cleanup;
        size_t n=strlen(ipa);
        if (n+used+1>limit) goto cleanup;
        if (used && n) out[used++]=' ';
        memcpy(out+used,ipa,n);used+=n;
    }
    result=(*env)->NewByteArray(env,(jsize)used);
    if (result) (*env)->SetByteArrayRegion(env,result,0,(jsize)used,(jbyte*)out);
cleanup:
    free(text);free(out);return result;
}

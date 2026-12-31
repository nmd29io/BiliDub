/* Execute the pinned official VietTiny G2P module. Uses QuickJS-ng and an existing
 * ONNX Runtime via its C API for the official optional letters model. No JS I/O. */
#include "frontend.h"
#include "quickjs.h"
#include "onnxruntime_c_api.h"
#include <dlfcn.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

struct VietTinyFrontend {
    JSRuntime *rt;
    JSContext *ctx;
    JSValue read;
    int64_t deadline;
    void *ort_lib;
    const OrtApi *ort;
    OrtEnv *env;
    OrtSession *letters;
    OrtMemoryInfo *mem;
};

static int64_t now_ms(void) {
    struct timespec ts; clock_gettime(CLOCK_MONOTONIC,&ts);
    return (int64_t)ts.tv_sec*1000+ts.tv_nsec/1000000;
}
static int interrupted(JSContext *ctx,void *opaque) {
    (void)ctx;
    VietTinyFrontend *vt=opaque;
    return now_ms()>vt->deadline;
}
static int ok(VietTinyFrontend *vt,OrtStatus *s) {
    if(!s)return 1;
    vt->ort->ReleaseStatus(s);
    return 0;
}
static int open_letters(VietTinyFrontend *vt,const char *ort_path,const char *letters_path) {
    vt->ort_lib=dlopen(ort_path,RTLD_NOW|RTLD_LOCAL);
    if(!vt->ort_lib)return 0;
    const OrtApiBase *(ORT_API_CALL *get_base)(void)=(const OrtApiBase *(ORT_API_CALL *)(void))dlsym(vt->ort_lib,"OrtGetApiBase");
    if(!get_base)return 0;
    const OrtApiBase *base=get_base();
    vt->ort=base->GetApi(ORT_API_VERSION);
    if(!vt->ort)return 0;
    OrtSessionOptions *opts=NULL;
    int success=ok(vt,vt->ort->CreateEnv(ORT_LOGGING_LEVEL_WARNING,"BiliDub-VietTiny",&vt->env)) &&
        ok(vt,vt->ort->CreateSessionOptions(&opts)) &&
        ok(vt,vt->ort->SetIntraOpNumThreads(opts,1)) &&
        ok(vt,vt->ort->SetInterOpNumThreads(opts,1)) &&
        ok(vt,vt->ort->SetSessionGraphOptimizationLevel(opts,ORT_ENABLE_ALL)) &&
        ok(vt,vt->ort->CreateSession(vt->env,letters_path,opts,&vt->letters)) &&
        ok(vt,vt->ort->CreateCpuMemoryInfo(OrtArenaAllocator,OrtMemTypeDefault,&vt->mem));
    if(opts)vt->ort->ReleaseSessionOptions(opts);
    return success;
}

/* Adapter contract is the upstream examples/native/bridge.js runLetters:
 * [Float32 buffer, steps, classes]. It shares the already installed ORT. */
static JSValue run_letters(JSContext *ctx,JSValueConst self,int argc,JSValueConst *argv) {
    (void)self;
    VietTinyFrontend *vt=JS_GetContextOpaque(ctx);
    if(argc!=1||!vt||!vt->letters||!JS_IsArray(argv[0])||now_ms()>vt->deadline)
        return JS_ThrowInternalError(ctx,"letters unavailable");
    JSValue v=JS_GetPropertyStr(ctx,argv[0],"length");
    int32_t n=0;
    int invalid=JS_ToInt32(ctx,&n,v)<0||n<2||n>30;
    JS_FreeValue(ctx,v);
    if(invalid)return JS_ThrowRangeError(ctx,"letters input");
    int64_t ids[30];
    for(int i=0;i<n;i++){
        v=JS_GetPropertyUint32(ctx,argv[0],i);int32_t id=0;
        invalid=JS_ToInt32(ctx,&id,v)<0||id<0||id>27; JS_FreeValue(ctx,v);
        if(invalid)return JS_ThrowRangeError(ctx,"letters id");
        ids[i]=id;
    }
    const OrtApi *a=vt->ort;
    OrtValue *input=NULL,*output=NULL;OrtTensorTypeAndShapeInfo *shape=NULL;
    int64_t dims[3]={1,n,0};size_t rank=0;
    ONNXTensorElementDataType type=ONNX_TENSOR_ELEMENT_DATA_TYPE_UNDEFINED;
    const char *in_names[]={"letters"},*out_names[]={"sounds"};
    float *data=NULL;JSValue result=JS_EXCEPTION;
    if(!ok(vt,a->CreateTensorWithDataAsOrtValue(vt->mem,ids,(size_t)n*sizeof(*ids),dims,2,
            ONNX_TENSOR_ELEMENT_DATA_TYPE_INT64,&input))||
       !ok(vt,a->Run(vt->letters,NULL,in_names,(const OrtValue *const *)&input,1,out_names,1,&output))||
       !ok(vt,a->GetTensorTypeAndShape(output,&shape))||
       !ok(vt,a->GetDimensionsCount(shape,&rank))||rank!=3||
       !ok(vt,a->GetDimensions(shape,dims,3))||dims[0]!=1||dims[1]<=0||dims[1]>256||dims[2]<=1||dims[2]>512||
       !ok(vt,a->GetTensorElementType(shape,&type))||type!=ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT||
       !ok(vt,a->GetTensorMutableData(output,(void **)&data))||!data)
        goto done;
    result=JS_NewArray(ctx);
    if(JS_IsException(result))goto done;
    JSValue buffer=JS_NewArrayBufferCopy(ctx,(const uint8_t *)data,(size_t)(dims[1]*dims[2])*sizeof(float));
    if(JS_IsException(buffer)||JS_SetPropertyUint32(ctx,result,0,buffer)<0||
       JS_SetPropertyUint32(ctx,result,1,JS_NewInt32(ctx,(int32_t)dims[1]))<0||
       JS_SetPropertyUint32(ctx,result,2,JS_NewInt32(ctx,(int32_t)dims[2]))<0){
        JS_FreeValue(ctx,result);result=JS_EXCEPTION;
    }
done:
    if(shape)a->ReleaseTensorTypeAndShapeInfo(shape);
    if(output)a->ReleaseValue(output);
    if(input)a->ReleaseValue(input);
    return JS_IsException(result)?JS_ThrowInternalError(ctx,"letters inference failed"):result;
}

static JSValue await_value(VietTinyFrontend *vt,JSValue value) {
    if(JS_IsException(value))return value;
    JSPromiseStateEnum state=JS_PromiseState(vt->ctx,value);
    if(state==JS_PROMISE_NOT_A_PROMISE)return value;
    while(state==JS_PROMISE_PENDING&&now_ms()<=vt->deadline){
        JSContext *job_ctx=NULL;
        if(JS_ExecutePendingJob(vt->rt,&job_ctx)<=0)break;
        state=JS_PromiseState(vt->ctx,value);
    }
    JSValue result=state==JS_PROMISE_FULFILLED?JS_PromiseResult(vt->ctx,value):JS_EXCEPTION;
    JS_PromiseMarkAsHandled(vt->ctx,value);
    JS_FreeValue(vt->ctx,value);
    return result;
}

VietTinyFrontend *vt_open(const char *source,size_t source_len,const char *lexicon,size_t lexicon_len,
                          const char *ort_path,const char *letters_path) {
    if(!source||!lexicon||source_len==0||source_len>128*1024||lexicon_len==0||lexicon_len>8*1024*1024||
       (!!ort_path!=!!letters_path))return NULL;
    VietTinyFrontend *vt=calloc(1,sizeof(*vt));
    if(!vt)return NULL;
    vt->read=JS_UNDEFINED;
    if(letters_path&&!open_letters(vt,ort_path,letters_path))goto fail;
    vt->rt=JS_NewRuntime();if(!vt->rt)goto fail;
    JS_SetMemoryLimit(vt->rt,64*1024*1024);
    JS_SetMaxStackSize(vt->rt,512*1024);
    JS_SetCanBlock(vt->rt,false);
    vt->deadline=now_ms()+12000;
    JS_SetInterruptHandler(vt->rt,interrupted,vt);
    vt->ctx=JS_NewContext(vt->rt);if(!vt->ctx)goto fail;
    JS_SetContextOpaque(vt->ctx,vt);
    /* Export the original constructor from an otherwise unchanged ES module.
       The adapter mirrors upstream native bridge, preserving styled() output. */
    const char suffix[]="\nglobalThis.__VietTinyG2P=G2P;\n";
    char *module=malloc(source_len+sizeof(suffix));
    if(!module)goto fail;
    memcpy(module,source,source_len);memcpy(module+source_len,suffix,sizeof(suffix));
    JSValue res=await_value(vt,JS_Eval(vt->ctx,module,source_len+sizeof(suffix)-1,"viettiny/g2p.js",JS_EVAL_TYPE_MODULE));
    free(module);
    if(JS_IsException(res))goto fail;
    JS_FreeValue(vt->ctx,res);
    JSValue global=JS_GetGlobalObject(vt->ctx);
    JSValue dict=JS_NewStringLen(vt->ctx,lexicon,lexicon_len);
    if(JS_IsException(dict)||JS_SetPropertyStr(vt->ctx,global,"__lexicon",dict)<0||
       (vt->letters&&JS_SetPropertyStr(vt->ctx,global,"__runLetters",JS_NewCFunction(vt->ctx,run_letters,"runLetters",1))<0)){
        JS_FreeValue(vt->ctx,global);goto fail;
    }
    static const char adapter[]=
      "(()=>{"
      "const ort={Tensor:class{constructor(type,data){this.data=data}}};"
      "const letters=typeof __runLetters==='function'?{run:async({letters})=>{"
      "const [buffer,steps,classes]=__runLetters(Array.from(letters.data,Number));"
      "return {sounds:{data:new Float32Array(buffer),dims:[1,steps,classes]}}}}:null;"
      "const g=new __VietTinyG2P(__lexicon,ort,letters);delete globalThis.__lexicon;"
      "return async text=>{await g.learn(text);return g.styled(text).map(([p,en])=>(en?'1':'0')+'\\t'+p).join('\\n')};"
      "})()";
    vt->read=JS_Eval(vt->ctx,adapter,sizeof(adapter)-1,"viettiny-adapter.js",JS_EVAL_TYPE_GLOBAL);
    JS_FreeValue(vt->ctx,global);
    if(JS_IsException(vt->read)||!JS_IsFunction(vt->ctx,vt->read))goto fail;
    return vt;
fail:
    vt_close(vt);return NULL;
}

char *vt_read(VietTinyFrontend *vt,const char *text,size_t len,size_t *out_len) {
    if(!vt||!text||!len||len>16384||!out_len)return NULL;
    vt->deadline=now_ms()+8000;
    JSValue arg=JS_NewStringLen(vt->ctx,text,len);
    if(JS_IsException(arg))return NULL;
    JSValue res=await_value(vt,JS_Call(vt->ctx,vt->read,JS_UNDEFINED,1,&arg));
    JS_FreeValue(vt->ctx,arg);
    if(JS_IsException(res))return NULL;
    size_t n=0;const char *s=JS_ToCStringLen(vt->ctx,&n,res);
    char *out=NULL;
    if(s&&n<=65536){out=malloc(n+1);if(out){memcpy(out,s,n);out[n]=0;*out_len=n;}}
    if(s)JS_FreeCString(vt->ctx,s);
    JS_FreeValue(vt->ctx,res);return out;
}

void vt_close(VietTinyFrontend *vt) {
    if(!vt)return;
    if(vt->ctx){JS_FreeValue(vt->ctx,vt->read);JS_FreeContext(vt->ctx);}
    if(vt->rt)JS_FreeRuntime(vt->rt);
    if(vt->ort){
        if(vt->mem)vt->ort->ReleaseMemoryInfo(vt->mem);
        if(vt->letters)vt->ort->ReleaseSession(vt->letters);
        if(vt->env)vt->ort->ReleaseEnv(vt->env);
    }
    if(vt->ort_lib)dlclose(vt->ort_lib);
    free(vt);
}

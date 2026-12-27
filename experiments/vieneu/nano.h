// Experimental VieNeu V3 Nano graph runner. See README for upstream provenance.
#pragma once
#include <onnxruntime_cxx_api.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <memory>
#include <random>
#include <stdexcept>
#include <string>
#include <vector>

namespace bilidub_nano {
class Engine {
  Ort::Env env_{ORT_LOGGING_LEVEL_WARNING, "vieneu-nano"};
  Ort::SessionOptions opts_;
  Ort::MemoryInfo mem_=Ort::MemoryInfo::CreateCpu(OrtArenaAllocator, OrtMemTypeDefault);
  std::unique_ptr<Ort::Session> text_, dur_, vector_, codec_;
  template<typename T> Ort::Value tensor(T* data, size_t count, std::vector<int64_t> shape) {
    return Ort::Value::CreateTensor<T>(mem_,data,count,shape.data(),shape.size());
  }
  Ort::Value run(Ort::Session& session, std::vector<const char*> keys, std::vector<Ort::Value>& values) {
    Ort::AllocatorWithDefaultOptions alloc;
    auto name=session.GetOutputNameAllocated(0,alloc);
    const char* output=name.get();
    auto result=session.Run(Ort::RunOptions{nullptr},keys.data(),values.data(),values.size(),&output,1);
    return std::move(result.at(0));
  }
  Ort::Value encode(std::vector<int64_t>& ids, std::vector<float>& style) {
    std::vector<Ort::Value> in;
    in.push_back(tensor(ids.data(),ids.size(),{1,static_cast<int64_t>(ids.size())}));
    in.push_back(tensor(style.data(),style.size(),{1,50,256}));
    return run(*text_,{"ids","style"},in);
  }
  Ort::Value alias(Ort::Value& value) {
    auto shape=value.GetTensorTypeAndShapeInfo();
    return tensor(value.GetTensorMutableData<float>(),shape.GetElementCount(),shape.GetShape());
  }
  std::vector<Ort::Value> conditioning(Ort::Value& ctx,std::vector<int64_t>& ids,
        bool* mask,std::vector<float>& spk) {
    std::vector<Ort::Value> in;
    in.push_back(alias(ctx));
    in.push_back(tensor(mask,ids.size(),{1,static_cast<int64_t>(ids.size())}));
    in.push_back(tensor(spk.data(),spk.size(),{1,192}));
    return in;
  }
  Ort::Value velocity(std::vector<float>& x,int64_t frames,float t,
      Ort::Value& ctx,std::vector<int64_t>& ids,bool* mask,std::vector<float>& spk,std::vector<float>& style) {
    std::vector<Ort::Value> in;
    in.push_back(tensor(x.data(),x.size(),{1,144,frames}));
    in.push_back(tensor(&t,1,{1}));
    auto cond=conditioning(ctx,ids,mask,spk);
    for(auto& v:cond)in.push_back(std::move(v));
    in.push_back(tensor(style.data(),style.size(),{1,50,256}));
    return run(*vector_,{"x","t","ctx","ctx_mask","spk","style"},in);
  }
 public:
  explicit Engine(const std::string& dir,int threads=2) {
    if(threads<1||threads>4)throw std::invalid_argument("threads");
    opts_.SetIntraOpNumThreads(threads);
    opts_.SetInterOpNumThreads(1);
    opts_.SetGraphOptimizationLevel(GraphOptimizationLevel::ORT_ENABLE_ALL);
    opts_.AddConfigEntry("session.intra_op.allow_spinning","0");
    auto open=[&](const char* name){return std::make_unique<Ort::Session>(env_,(dir+"/"+name).c_str(),opts_);};
    text_=open("text_encoder.onnx");dur_=open("duration_predictor.onnx");
    vector_=open("vector_estimator.onnx");codec_=open("codec_decoder.onnx");
  }
  // Pre-phonemized IDs include BOS/EOS. Voice and null arrays have fixed graph shapes.
  // Call serially, as with the existing native TTS inference owner.
  std::vector<float> generate(std::vector<int64_t> ids,int64_t bos,int64_t eos,int64_t pad,
       std::vector<float> spk,std::vector<float> style,std::vector<float> null_spk,
       std::vector<float> null_style,float fps,int steps,float cfg,float sway,float speed,uint32_t seed) {
    if(ids.size()<2||ids.size()>1024||ids.front()!=bos||ids.back()!=eos||
       spk.size()!=192||null_spk.size()!=192||style.size()!=12800||null_style.size()!=12800||
       !std::isfinite(fps)||fps<=0||fps>100||steps<1||steps>32||
       !std::isfinite(cfg)||cfg<0||cfg>5||!std::isfinite(sway)||sway< -1||sway>1||
       !std::isfinite(speed)||speed<.25||speed>4)throw std::invalid_argument("Nano parameters");
    auto mask=std::make_unique<bool[]>(ids.size());
    for(size_t i=0;i<ids.size();++i){if(ids[i]<0)throw std::invalid_argument("phone ID");mask[i]=ids[i]!=pad;}
    std::vector<int64_t> null_ids={bos,eos};
    bool null_mask[]={bos!=pad,eos!=pad};
    auto ctx=encode(ids,style);
    auto cond=conditioning(ctx,ids,mask.get(),spk);
    auto log_duration=run(*dur_,{"ctx","ctx_mask","spk"},cond);
    if(log_duration.GetTensorTypeAndShapeInfo().GetElementCount()!=1)throw std::runtime_error("duration shape");
    float log_s=log_duration.GetTensorData<float>()[0];
    if(!std::isfinite(log_s))throw std::runtime_error("duration");
    auto frames=std::max<int64_t>(2,std::lround(std::min(15.0,std::exp(std::min(30.0,(double)log_s))/speed)*fps));
    std::vector<float> x(144*frames);
    std::mt19937 rng(seed);std::normal_distribution<float> normal;
    for(auto& v:x)v=normal(rng);
    auto unconditional=encode(null_ids,null_style);
    auto grid=[&](int i){double u=double(i)/steps;return u+sway*(std::cos(1.5707963267948966*u)-1+u);};
    for(int i=0;i<steps;++i){
      float t=grid(i),dt=grid(i+1)-grid(i);
      auto v=velocity(x,frames,t,ctx,ids,mask.get(),spk,style);
      if(v.GetTensorTypeAndShapeInfo().GetElementCount()!=x.size())throw std::runtime_error("velocity shape");
      const float* a=v.GetTensorData<float>();
      if(cfg>0){
        auto vu=velocity(x,frames,t,unconditional,null_ids,null_mask,null_spk,null_style);
        if(vu.GetTensorTypeAndShapeInfo().GetElementCount()!=x.size())throw std::runtime_error("null velocity shape");
        const float* b=vu.GetTensorData<float>();
        for(size_t j=0;j<x.size();++j)x[j]+=dt*(b[j]+cfg*(a[j]-b[j]));
      }else for(size_t j=0;j<x.size();++j)x[j]+=dt*a[j];
    }
    std::vector<Ort::Value> in;
    in.push_back(tensor(x.data(),x.size(),{1,144,frames}));
    auto wav=run(*codec_,{"x"},in);
    auto shape=wav.GetTensorTypeAndShapeInfo().GetShape();
    if(shape.size()!=3||shape[0]!=1||shape[1]!=1||shape[2]<=0||shape[2]>24000*17)throw std::runtime_error("wave shape");
    auto data=wav.GetTensorData<float>();std::vector<float> out(shape[2]);
    for(size_t i=0;i<out.size();++i){if(!std::isfinite(data[i]))throw std::runtime_error("wave non-finite");out[i]=std::clamp(data[i],-1.f,1.f);}
    return out;
  }
};
}

// Experimental V3 Turbo INT8 graph runner (preset prompt inputs).
// Based on the graph contract in upstream onnx_runtime_lite.py, revision in README.
// Bounded nonstreaming frame generation, with incremental codec decoding.
#pragma once
#include "nano.h"
#include <fstream>
#include <numeric>
#include <unordered_map>

namespace bilidub_turbo {
template<class T> T read(std::istream& s){
  T x{};if(!s.read(reinterpret_cast<char*>(&x),sizeof(T)))throw std::runtime_error("Turbo fixture");return x;
}
template<class T> std::vector<T> readn(std::istream& s,size_t n){
  std::vector<T> x(n);if(!s.read(reinterpret_cast<char*>(x.data()),n*sizeof(T)))throw std::runtime_error("Turbo fixture");return x;
}
struct Fixture {
  int H,L,local_layers,local_heads,Q,Vt,Va,sgs,eos,T;
  std::vector<float> text,audio,anchor,prompt;
  explicit Fixture(const std::string& path){
    std::ifstream f(path,std::ios::binary);
    if(read<uint32_t>(f)!=0x31545642)throw std::runtime_error("Turbo fixture version");
    H=read<int32_t>(f);L=read<int32_t>(f);local_layers=read<int32_t>(f);local_heads=read<int32_t>(f);
    Q=read<int32_t>(f);Vt=read<int32_t>(f);Va=read<int32_t>(f);sgs=read<int32_t>(f);eos=read<int32_t>(f);T=read<int32_t>(f);
    if(H<1||H>2048||L<1||L>32||local_layers<1||local_layers>8||local_heads<1||H%local_heads||
      Q<1||Q>32||Va<1||Va>16384||Vt<1||Vt>16384||sgs<0||sgs>=Vt||eos<0||eos>=Vt||T<1||T>1024||
      static_cast<uint64_t>(Q)*Va*H>100000000)throw std::runtime_error("Turbo fixture sizes");
    text=readn<float>(f,size_t(Vt)*H);audio=readn<float>(f,size_t(Q)*Va*H);
    anchor=readn<float>(f,H);prompt=readn<float>(f,size_t(T)*H);
    if(f.peek()!=EOF)throw std::runtime_error("Turbo fixture trailing data");
  }
  const float* a(int ch,int id) const {return audio.data()+(size_t(ch)*Va+id)*H;}
  const float* t(int id) const {return text.data()+size_t(id)*H;}
};
class Engine {
  Ort::Env env_{ORT_LOGGING_LEVEL_WARNING,"vieneu-turbo"};
  Ort::SessionOptions opts_;
  Ort::MemoryInfo mem_=Ort::MemoryInfo::CreateCpu(OrtArenaAllocator,OrtMemTypeDefault);
  std::unique_ptr<Ort::Session> pre_,dec_,ac_,codec_;
  std::mt19937 rng_{17};
  struct CodecState {std::string input,output;Ort::Value value{nullptr};};
  template<class T> Ort::Value tensor(T* p,size_t n,const std::vector<int64_t>& shape){
    return Ort::Value::CreateTensor<T>(mem_,p,n,shape.data(),shape.size());
  }
  Ort::Value alias(Ort::Value& value){
    auto info=value.GetTensorTypeAndShapeInfo();auto shape=info.GetShape();
    switch(info.GetElementType()){
      case ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT:return tensor(value.GetTensorMutableData<float>(),info.GetElementCount(),shape);
      case ONNX_TENSOR_ELEMENT_DATA_TYPE_INT32:return tensor(value.GetTensorMutableData<int32_t>(),info.GetElementCount(),shape);
      default:throw std::runtime_error("Turbo state dtype");
    }
  }
  using Values=std::vector<Ort::Value>;
  Values run(Ort::Session& s,const std::vector<std::string>& names,Values& in){
    Ort::AllocatorWithDefaultOptions a;
    std::vector<Ort::AllocatedStringPtr> owners;
    std::vector<const char*> input,out;
    for(auto& n:names)input.push_back(n.c_str());
    for(size_t i=0;i<s.GetOutputCount();++i)owners.push_back(s.GetOutputNameAllocated(i,a));
    for(auto& p:owners)out.push_back(p.get());
    return s.Run(Ort::RunOptions{nullptr},input.data(),in.data(),in.size(),out.data(),out.size());
  }
  void reuse(Values& state,int layers,std::vector<std::string>& keys,Values& inputs){
    if(state.size()!=size_t(1+2*layers))throw std::runtime_error("Turbo KV count");
    for(int i=0;i<layers;++i){keys.push_back("past_k_"+std::to_string(i));inputs.push_back(alias(state[1+i]));}
    for(int i=0;i<layers;++i){keys.push_back("past_v_"+std::to_string(i));inputs.push_back(alias(state[1+layers+i]));}
  }
  static std::vector<float> logits(const float* h,const float* emb,int rows,int width){
    std::vector<float> out(rows);
    for(int i=0;i<rows;++i){
      const float* row=emb+size_t(i)*width;
      float z=0;for(int j=0;j<width;++j)z+=h[j]*row[j];
      if(!std::isfinite(z))throw std::runtime_error("Turbo nonfinite logits");
      out[i]=z;
    }return out;
  }
  int sample(std::vector<float> score,const std::vector<int>& previous){
    for(int id:previous)score.at(id)=score[id]<0?score[id]*1.2f:score[id]/1.2f;
    std::vector<int> ix(score.size());std::iota(ix.begin(),ix.end(),0);
    int k=std::min<int>(25,ix.size());std::partial_sort(ix.begin(),ix.begin()+k,ix.end(),[&](int a,int b){return score[a]>score[b];});
    std::vector<double> p(k);double sum=0;
    for(int i=0;i<k;++i){p[i]=std::exp((score[ix[i]]-score[ix[0]])/.8);sum+=p[i];}
    double cumulative=0;
    for(auto& v:p){if(cumulative>=.95)v=0;else cumulative+=v/sum;}
    return ix[std::discrete_distribution<int>(p.begin(),p.end())(rng_)];
  }
  static const float* hidden(Ort::Value& v,int H,int index){
    auto info=v.GetTensorTypeAndShapeInfo();
    if(info.GetElementType()!=ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT||info.GetElementCount()<size_t(index+1)*H)
      throw std::runtime_error("Turbo hidden shape");
    return v.GetTensorData<float>()+size_t(index)*H;
  }
  std::pair<std::vector<int>,bool> acoustic(const Fixture& f,const float* h,std::vector<std::vector<int>>& history){
    std::vector<float> tokens(h,h+f.H);tokens.insert(tokens.end(),f.t(f.sgs),f.t(f.sgs)+f.H);
    std::vector<int64_t> pos{0,1};float dummy=0;
    Values in;in.push_back(tensor(tokens.data(),tokens.size(),{1,2,f.H}));in.push_back(tensor(pos.data(),2,{1,2}));
    std::vector<std::string> keys{"token_emb","position_ids"};
    for(auto prefix:{"past_k_","past_v_"})for(int i=0;i<f.local_layers;++i){
      keys.push_back(prefix+std::to_string(i));in.push_back(tensor(&dummy,0,{1,f.local_heads,0,f.H/f.local_heads}));
    }
    auto state=run(*ac_,keys,in);
    auto stop=logits(hidden(state.at(0),f.H,0),f.text.data(),f.Vt,f.H);
    bool eos=std::max_element(stop.begin(),stop.end())-stop.begin()==f.eos;
    std::vector<int> codes;
    for(int q=0;q<f.Q;++q){
      if(q){
        auto prev=f.a(q-1,codes.back());std::vector<float> token(prev,prev+f.H);
        int64_t p=q+1;Values x;
        x.push_back(tensor(token.data(),token.size(),{1,1,f.H}));x.push_back(tensor(&p,1,{1,1}));
        std::vector<std::string> names{"token_emb","position_ids"};reuse(state,f.local_layers,names,x);
        state=run(*ac_,names,x);
      }
      auto score=logits(hidden(state.at(0),f.H,q?0:1),f.a(q,0),f.Va,f.H);
      auto prev=history[q];std::sort(prev.begin(),prev.end());prev.erase(std::unique(prev.begin(),prev.end()),prev.end());
      int id=sample(std::move(score),prev);codes.push_back(id);
      history[q].push_back(id);if(history[q].size()>64)history[q].erase(history[q].begin());
    }
    return {codes,eos};
  }
  std::vector<CodecState> codec_state(const std::string& path){
    std::ifstream f(path);std::vector<CodecState> out;
    std::string in,o,type;int value,n;
    Ort::AllocatorWithDefaultOptions alloc;
    while(f>>in>>o>>type>>value>>n){
      if(n<1||n>6||out.size()>128)throw std::runtime_error("Turbo codec metadata");
      std::vector<int64_t> shape(n);size_t count=1;
      for(auto& d:shape){if(!(f>>d)||d<0||d>1000000||count>100000000/std::max<int64_t>(1,d))throw std::runtime_error("Turbo codec shape");count*=d;}
      auto val=Ort::Value::CreateTensor(alloc,shape.data(),shape.size(),type=="f"?ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT:ONNX_TENSOR_ELEMENT_DATA_TYPE_INT32);
      if(type=="f")std::fill_n(val.GetTensorMutableData<float>(),count,float(value));
      else if(type=="i")std::fill_n(val.GetTensorMutableData<int32_t>(),count,value);
      else throw std::runtime_error("Turbo codec dtype");
      out.push_back({in,o,std::move(val)});
    }
    if(!f.eof()||out.empty())throw std::runtime_error("Turbo codec metadata");
    return out;
  }
  std::vector<float> decode(const std::vector<int32_t>& codes,int Q,const std::string& metadata){
    auto state=codec_state(metadata);
    Ort::AllocatorWithDefaultOptions a;
    std::unordered_map<std::string,size_t> outputs;
    for(size_t i=0;i<codec_->GetOutputCount();++i){auto n=codec_->GetOutputNameAllocated(i,a);outputs.emplace(n.get(),i);}
    std::vector<float> wave;
    for(size_t off=0;off<codes.size();off+=25*Q){
      int32_t frames=std::min<size_t>(25,(codes.size()-off)/Q);
      std::vector<int32_t> block(codes.begin()+off,codes.begin()+off+frames*Q);
      Values in;in.push_back(tensor(block.data(),block.size(),{1,frames,Q}));in.push_back(tensor(&frames,1,{1}));
      std::vector<std::string> names{"audio_codes","audio_code_lengths"};
      for(auto& s:state){names.push_back(s.input);in.push_back(alias(s.value));}
      auto result=run(*codec_,names,in);
      auto& audio=result.at(outputs.at("audio"));auto shape=audio.GetTensorTypeAndShapeInfo().GetShape();
      auto len=result.at(outputs.at("audio_lengths")).GetTensorData<int32_t>()[0];
      if(shape.size()!=3||shape[0]!=1||shape[1]<1||shape[1]>8||shape[2]<len||len<0||wave.size()+size_t(len)>48000*30)
        throw std::runtime_error("Turbo codec output shape");
      const float* pcm=audio.GetTensorData<float>();
      for(int i=0;i<len;++i){float x=0;for(int c=0;c<shape[1];++c)x+=pcm[c*shape[2]+i]/shape[1];
        if(!std::isfinite(x))throw std::runtime_error("Turbo codec nonfinite");wave.push_back(std::clamp(x,-1.f,1.f));}
      for(auto& s:state)s.value=std::move(result.at(outputs.at(s.output)));
    }
    return wave;
  }
 public:
  Engine(const std::string& dir,int threads=2){
    opts_.SetIntraOpNumThreads(threads);opts_.SetInterOpNumThreads(1);
    opts_.SetGraphOptimizationLevel(GraphOptimizationLevel::ORT_ENABLE_ALL);
    opts_.AddConfigEntry("session.intra_op.allow_spinning","0");
    auto open=[&](const char* n){return std::make_unique<Ort::Session>(env_,(dir+"/"+n).c_str(),opts_);};
    pre_=open("vieneu_prefill.onnx");dec_=open("vieneu_decode_step.onnx");ac_=open("vieneu_acoustic_cached.onnx");codec_=open("moss_audio_tokenizer_decode_step.onnx");
  }
  std::vector<float> generate(Fixture& f,const std::string& meta,int max_frames){
    if(max_frames<1||max_frames>300)throw std::invalid_argument("Turbo frame cap");
    Values in;in.push_back(tensor(f.prompt.data(),f.prompt.size(),{1,f.T,f.H}));
    auto state=run(*pre_,{"inputs_embeds"},in);
    auto hs=state.at(0).GetTensorTypeAndShapeInfo().GetShape();
    if(hs.size()!=3||hs[0]!=1||hs[1]<1||hs[2]!=f.H)throw std::runtime_error("Turbo prefill shape");
    auto h=hidden(state.at(0),f.H,hs[1]-1);
    std::vector<int32_t> codes;std::vector<std::vector<int>> history(f.Q);
    for(int t=0;t<max_frames;++t){
      auto frame=acoustic(f,h,history);
      codes.insert(codes.end(),frame.first.begin(),frame.first.end());
      if(frame.second)break;
      std::vector<float> token(f.H);
      for(int j=0;j<f.H;++j)token[j]=f.t(f.sgs)[j]+f.anchor[j];
      for(int q=0;q<f.Q;++q)for(int j=0;j<f.H;++j)token[j]+=f.a(q,frame.first[q])[j];
      int64_t pos=f.T+t;std::vector<std::string> names{"inputs_embeds","position_ids"};
      Values x;x.push_back(tensor(token.data(),token.size(),{1,1,f.H}));x.push_back(tensor(&pos,1,{1,1}));
      reuse(state,f.L,names,x);state=run(*dec_,names,x);h=hidden(state.at(0),f.H,0);
    }
    return decode(codes,f.Q,meta);
  }
};
}

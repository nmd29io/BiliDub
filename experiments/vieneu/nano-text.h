// Text frontend for the pinned Nano experiment, using the upstream SEA-G2P C ABI.
// No new inference runtime, Python, or pronunciation rule reimplementation.
#pragma once
#include "nano.h"
#include "sea_g2p.h"
#include <fstream>
#include <unordered_map>

namespace bilidub_nano {
template<class T> T read_scalar(std::istream& f) {
  T v{};
  if(!f.read(reinterpret_cast<char*>(&v),sizeof(v)))throw std::runtime_error("Nano metadata");
  return v;
}
template<class T> std::vector<T> read_array(std::istream& f,size_t n) {
  std::vector<T> a(n);
  if(!f.read(reinterpret_cast<char*>(a.data()),n*sizeof(T)))throw std::runtime_error("Nano metadata");
  return a;
}
struct G2p {
  sea_g2p* handle=nullptr;
  explicit G2p(const std::string& path) {
    if(sea_g2p_abi_version()!=SEA_G2P_ABI_VERSION)throw std::runtime_error("SEA-G2P ABI");
    handle=sea_g2p_open(path.c_str());
    if(!handle)throw std::runtime_error("SEA-G2P dictionary");
  }
  ~G2p(){sea_g2p_close(handle);}
  G2p(const G2p&)=delete;
  G2p& operator=(const G2p&)=delete;
  std::string phones(const std::string& text) {
    if(text.empty()||text.size()>4096||text.find('\0')!=std::string::npos)throw std::invalid_argument("text");
    std::unique_ptr<char,decltype(&sea_g2p_string_free)> result(sea_g2p_phonemize(handle,text.c_str(),1),sea_g2p_string_free);
    if(!result)throw std::runtime_error("SEA-G2P phonemization");
    return result.get();
  }
};
class TextEngine {
  G2p g2p_;
  std::unordered_map<std::string,int64_t> vocab_;
  int64_t bos_,eos_,pad_;
  float fps_;
  std::vector<float> spk_,style_,nullspk_,nullstyle_;
  std::unique_ptr<Engine> engine_;
 public:
  TextEngine(const std::string& dir,const std::string& dictionary,int threads)
      :g2p_(dictionary) {
    std::ifstream f(dir+"/text-metadata.bin",std::ios::binary);
    if(read_scalar<uint32_t>(f)!=0x314e5642)throw std::runtime_error("Nano metadata version");
    bos_=read_scalar<int64_t>(f);eos_=read_scalar<int64_t>(f);pad_=read_scalar<int64_t>(f);
    fps_=read_scalar<float>(f);
    auto n=read_scalar<uint32_t>(f);
    if(n==0||n>4096)throw std::runtime_error("Nano vocab size");
    for(uint32_t i=0;i<n;++i){
      auto len=read_scalar<uint32_t>(f);
      if(len==0||len>4)throw std::runtime_error("Nano vocab token");
      auto bytes=read_array<char>(f,len);
      auto id=read_scalar<int64_t>(f);
      if(id<0||!vocab_.emplace(std::string(bytes.begin(),bytes.end()),id).second)throw std::runtime_error("Nano vocab id");
    }
    spk_=read_array<float>(f,192);style_=read_array<float>(f,12800);
    nullspk_=read_array<float>(f,192);nullstyle_=read_array<float>(f,12800);
    if(f.peek()!=EOF)throw std::runtime_error("Nano metadata trailing bytes");
    for(auto* arr:{&spk_,&style_,&nullspk_,&nullstyle_})
      for(auto x:*arr)if(!std::isfinite(x))throw std::runtime_error("Nano non-finite voice");
    engine_=std::make_unique<Engine>(dir,threads);
  }
  std::string phones(const std::string& text){return g2p_.phones(text);}
  std::vector<int64_t> encode(const std::string& phones) const {
    std::vector<int64_t> out{bos_};
    for(size_t pos=0;pos<phones.size();){
      unsigned char c=phones[pos];
      size_t n=c<0x80?1:c<0xe0?2:c<0xf0?3:4;
      if(pos+n>phones.size())throw std::runtime_error("Nano malformed UTF-8");
      const auto found=vocab_.find(phones.substr(pos,n));
      if(found!=vocab_.end())out.push_back(found->second);
      pos+=n;
      if(out.size()>1023)throw std::invalid_argument("Nano input too long");
    }
    if(out.size()<2)throw std::runtime_error("Nano no supported phones");
    out.push_back(eos_);
    return out;
  }
  std::vector<float> generate(const std::string& text,int steps,uint32_t seed){
    return engine_->generate(encode(phones(text)),bos_,eos_,pad_,spk_,style_,nullspk_,nullstyle_,fps_,steps,3,-1,1,seed);
  }
};
}

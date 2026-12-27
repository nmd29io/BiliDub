#include "nano.h"
#include <chrono>
#include <fstream>
#include <iostream>
#include <numeric>
template<class T> T read(std::istream& f){
  T data{};if(!f.read(reinterpret_cast<char*>(&data),sizeof(T)))throw std::runtime_error("fixture");
  return data;
}
template<class T> std::vector<T> data(std::istream& f,size_t count){
  std::vector<T> x(count);if(!f.read(reinterpret_cast<char*>(x.data()),sizeof(T)*count))throw std::runtime_error("fixture");
  return x;
}
int main(int argc,char** argv){
 try{
    if(argc!=2)throw std::invalid_argument("model directory");
    std::ifstream f(std::string(argv[1])+"/fixture.bin",std::ios::binary);
    auto n=read<uint32_t>(f);auto bos=read<int64_t>(f),eos=read<int64_t>(f),pad=read<int64_t>(f);auto fps=read<float>(f);
    if(n<2||n>1024)throw std::runtime_error("token count");
    auto ids=data<int64_t>(f,n);
    auto spk=data<float>(f,192),style=data<float>(f,12800),nullspk=data<float>(f,192),nullstyle=data<float>(f,12800);
    auto start=std::chrono::steady_clock::now();
    bilidub_nano::Engine model(argv[1]);
    auto loaded=std::chrono::steady_clock::now();
    for(int steps:{8,16}){
      auto t=std::chrono::steady_clock::now();
      auto v=model.generate(ids,bos,eos,pad,spk,style,nullspk,nullstyle,fps,steps,3,-1,1,17);
      auto sec=std::chrono::duration<double>(std::chrono::steady_clock::now()-t).count();
      double rms=std::sqrt(std::inner_product(v.begin(),v.end(),v.begin(),0.0)/v.size());
      if(v.empty()||rms<1e-5)throw std::runtime_error("silent inference");
      std::cout<<"PASS Nano graph inference "<<steps<<" steps, "<<v.size()<<" samples, rms "<<rms<<", host RTF "<<sec/(v.size()/24000.)<<std::endl;
    }
    std::cout<<"Host model load seconds "<<std::chrono::duration<double>(loaded-start).count()<<std::endl;
    return 0;
 }catch(const std::exception& e){std::cerr<<e.what()<<std::endl;return 1;}
}

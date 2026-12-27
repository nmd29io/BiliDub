#include "nano-text.h"
#include <iostream>
#include <numeric>
int main(int argc,char** argv){
 try{
  if(argc!=3)throw std::invalid_argument("model dir + dictionary");
  bilidub_nano::TextEngine model(argv[1],argv[2],2);
  for(auto sentence:{"Xin chào, bạn khỏe không?", "Hẹn lúc 8:30 ngày 27/12.", "Tôi nói English và tiếng Việt.", "Giá 4.200,5 đồng."}){
    auto phones=model.phones(sentence);
    if(phones.empty()||phones==sentence||model.encode(phones).size()<5)throw std::runtime_error("normalization/phonemization");
    auto wav=model.generate(sentence,8,17);
    if(wav.empty())throw std::runtime_error("no waveform");
    double rms=std::sqrt(std::inner_product(wav.begin(),wav.end(),wav.begin(),0.0)/wav.size());
    if(rms<1e-5)throw std::runtime_error("silent waveform");
    std::cout<<"PASS SEA-G2P -> Nano: "<<sentence<<" | "<<phones<<" | "<<wav.size()<<" samples"<<std::endl;
  }
  try{model.generate("",8,17);throw std::logic_error("accepted empty input");}
  catch(const std::invalid_argument&){}
  return 0;
 }catch(const std::exception& e){std::cerr<<e.what()<<std::endl;return 1;}
}

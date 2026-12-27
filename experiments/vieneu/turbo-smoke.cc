#include "turbo.h"
#include <iostream>
#include <chrono>
int main(int argc,char** argv){
 try{
    if(argc!=2)throw std::invalid_argument("Turbo model directory");
    std::string dir(argv[1]);
    bilidub_turbo::Fixture f(dir+"/turbo-fixture.bin");
    bilidub_turbo::Engine e(dir,2);
    auto t=std::chrono::steady_clock::now();
    auto wav=e.generate(f,dir+"/codec-state.txt",50);
    if(wav.empty())throw std::runtime_error("empty waveform");
    auto rms=std::sqrt(std::inner_product(wav.begin(),wav.end(),wav.begin(),0.0)/wav.size());
    if(rms<1e-5)throw std::runtime_error("silent waveform");
    std::cout<<"PASS Turbo INT8 cached graph inference: "<<wav.size()<<" samples, RMS "<<rms<<" RTF "<<std::chrono::duration<double>(std::chrono::steady_clock::now()-t).count()/(wav.size()/48000.)<<std::endl;
    return 0;
 }catch(const std::exception& e){std::cerr<<e.what()<<std::endl;return 1;}
}

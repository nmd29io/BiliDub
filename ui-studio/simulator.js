// Pure simulation projection; never calls playback, network or Android APIs.
import {dispatch,main,supported} from './model.js';
export const defaultState=()=>({ready:true,playing:true,video:true,captions:true,muted:false,comments:true,series:true,author:true,subtitleApi:true});
export function simulate(chain,input){
  const n={...input,state:{...input.state},events:[]};
  dispatch(chain,id=>{
    const s=n.state;
    if(n.closed||(['play','back10','forward10'].includes(id)&&!s.ready)||!supported(id,s)||(!main(n.mode)&&['fullscreen','fullscreenMenu','transcript'].includes(id))){
      n.events.push({id,blocked:true});return false;
    }
    const e={id,blocked:false};n.events.push(e);
    switch(id){
      case 'play':s.playing=!s.playing;break;
      case 'back10':n.position=Math.max(0,n.position-10);break;
      case 'forward10':n.position=Math.min(300,n.position+10);break;
      case 'captions':s.captions=!s.captions;break;
      case 'ttsMute':s.muted=!s.muted;break;
      case 'controls':n.controls=!n.controls;break;
      case 'minimize':n.mode='mini';break;
      case 'expand':n.mode='portrait';break;
      case 'fullscreen':n.mode=n.mode==='portrait'?'fullscreen':'portrait';break;
      case 'close':n.closed=true;return false;
      case 'pip':e.note=s.ready&&s.video?'PiP hệ thống được yêu cầu (ngoài schema; không phải floating)':'PiP không khả dụng (mô phỏng)';break;
      case 'background':e.note='Yêu cầu nghe nền (mô phỏng; không phát âm thanh)';break;
      default:e.note='Native dialog / action (mô phỏng)';
    }return true;
  });
  return n;
}

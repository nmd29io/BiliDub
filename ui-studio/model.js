import {contract as C} from './contract.js';

export const MODES = ['portrait','fullscreen','mini','floating'];
export const clone = value => JSON.parse(JSON.stringify(value));
export const defaults = () => clone(C.DEFAULT);
export const main = mode => mode === 'portrait' || mode === 'fullscreen';
export const slots = mode => main(mode) ? ['left','right','bottom'] : ['bottom'];
export const allowed = mode => main(mode) ? C.MAIN : C.MINI;
export const caps = (mode, slot) => slot !== 'bottom' ? 3 : main(mode) ? 8 : mode === 'mini' ? 3 : 2;
export const defaultBinding = id => ({
  click: [id], hold: ({minimize:['pip'], quality:['mode'], fullscreen:['fullscreenMenu']})[id] || [], when:'always'
});
export const binding = (config, id) => ({...defaultBinding(id),...config.buttons[id]});
export const visible = (when, state) => ({
  always:true, ready:state.ready, playing:state.ready&&state.playing, paused:state.ready&&!state.playing,
  video:state.video, captions:state.captions
})[when] ?? false;
export const supported = (id,state) => !['comments','series','author','subtitleApi'].includes(id) || !!state[id];

const object = x => x !== null && typeof x === 'object' && !Array.isArray(x);
const fail = (path,msg) => {throw new Error(path+': '+msg)};
const keys = (o, permitted, path) => {
  if(!object(o)) fail(path,'phải là object');
  for(const k of Object.keys(o)) if(!permitted.includes(k)) fail(path+'.'+k,'không hỗ trợ');
};
const list = (a, permitted, max, path) => {
  if(!Array.isArray(a)) fail(path,'phải là danh sách');
  if(a.length>max) fail(path,'tối đa '+max+' mục');
  for(const id of a) if(!permitted.includes(id)) fail(path,'ID không hỗ trợ: '+String(id));
  return a;
};
const integer = (n,min,max,path) => {
  if(!Number.isInteger(n)||n<min||n>max) fail(path,'số nguyên '+min+'–'+max);
};
const actions = (a,path) => {
  list(a,C.ACTIONS,4,path);
  if(a.slice(0,-1).some(x=>!C.CHAIN.includes(x))) fail(path,'hành động chuyển trạng thái phải ở cuối');
};
export function validate(c) {
  keys(c,['version','profiles','buttons','gesture','fadeMs','hideMs','buttonDp'],'config');
  if(JSON.stringify(c).length>24000) fail('config','tối đa 24000 ký tự');
  integer(c.version,1,1,'version');
  keys(c.profiles,MODES,'profiles');
  for(const mode of MODES){
    const p=c.profiles[mode], path='profiles.'+mode;
    keys(p,slots(mode),path);
    const all=slots(mode).flatMap(s=>list(p[s],allowed(mode),caps(mode,s),path+'.'+s));
    if(main(mode)&&p.left.length+p.right.length>4) fail(path,'top tối đa 4 nút');
    if(new Set(all).size!==all.length) fail(path,'nút trùng');
    if(!all.includes('play')||!all.includes(main(mode)?'settings':'close')) fail(path,'thiếu play/'+(main(mode)?'settings':'close'));
    for(const id of ['time','space','quality']) if(all.includes(id)&&!p.bottom.includes(id)) fail(path,id+' phải ở bottom');
  }
  keys(c.buttons,[...C.MAIN,...C.MINI].filter(id=>!['time','space'].includes(id)),'buttons');
  for(const [id,b] of Object.entries(c.buttons)){
    const path='buttons.'+id;
    keys(b,['click','hold','when'],path);
    const x=binding(c,id);
    actions(x.click,path+'.click');actions(x.hold,path+'.hold');
    if(!C.CONDITIONS.includes(x.when)||(C.PROTECTED.includes(id)&&x.when!=='always')) fail(path+'.when','điều kiện không hợp lệ');
    if(['settings','play','close'].includes(id)&&JSON.stringify(x.click)!==JSON.stringify([id])) fail(path+'.click','phải giữ action chính');
  }
  keys(c.gesture,['tap','doubleLeft','doubleRight','doubleCenter','hold','swipe','pinch'],'gesture');
  for(const g of ['tap','doubleLeft','doubleRight','doubleCenter']) actions(c.gesture[g],'gesture.'+g);
  for(const g of ['hold','swipe','pinch']) if(typeof c.gesture[g]!=='boolean') fail('gesture.'+g,'phải là boolean');
  integer(c.fadeMs,0,500,'fadeMs');integer(c.hideMs,0,15000,'hideMs');integer(c.buttonDp,40,56,'buttonDp');
  if(c.hideMs>0&&!c.gesture.tap.includes('controls')) fail('gesture.tap','cần controls khi tự ẩn');
  return c;
}
export function parse(raw) {
  if(typeof raw!=='string'||raw.length>24000) fail('JSON','tối đa 24000 ký tự');
  return validate(JSON.parse(raw));
}
export function serialize(config) {
  validate(config);
  const json=JSON.stringify(config,null,2);
  if(json.length>24000) fail('JSON','tối đa 24000 ký tự khi export');
  return json;
}
export function edit(config, mutate) {
  const n=clone(config);mutate(n);validate(n);return n;
}
export function locate(config,mode,id) {
  return slots(mode).find(s=>config.profiles[mode][s].includes(id)) ?? null;
}
// Index is the destination in the row AFTER removal. Null removes a control.
export function move(config,mode,id,target,index=Infinity){
  if(!allowed(mode).includes(id)) fail('control','không hỗ trợ trong '+mode);
  if(target!==null&&!slots(mode).includes(target)) fail('slot','không hỗ trợ');
  return edit(config,n=>{
    const p=n.profiles[mode];
    for(const s of slots(mode))p[s]=p[s].filter(x=>x!==id);
    if(target!==null)p[target].splice(Math.max(0,Math.min(index,p[target].length)),0,id);
  });
}
export function copyProfile(config,from,to){
  if(!main(from)||!main(to)||from===to) fail('profile','chỉ sao chép portrait ↔ fullscreen');
  return edit(config,n=>{n.profiles[to]=clone(n.profiles[from])});
}
export function dispatch(chain,host){
  for(const action of chain) if(host(action)===false) break;
}

import {appContract} from './app-contract.js';
import {defaults,validate,parse,clone} from './model.js';
export const appDefaults=()=>clone(appContract.defaults);
export const studioDefaults=()=>({...appDefaults(),player:defaults()});
function exact(o,keys,name){
 if(!o||typeof o!=='object'||Array.isArray(o)||Object.keys(o).length!==keys.length||keys.some(k=>!Object.hasOwn(o,k)))throw Error(name+': thiếu hoặc thừa trường');
}
export function validateApp(a){
 exact(a,['version','surfaces','tokens'],'App UI');
 if(a.version!==2)throw Error('App UI: phiên bản không hỗ trợ');
 exact(a.surfaces,Object.keys(appContract.defaults.surfaces),'surfaces');
 for(const [key,known] of Object.entries(appContract.defaults.surfaces)){
  const order=a.surfaces[key];
  if(!Array.isArray(order)||order.length!==known.length||new Set(order).size!==known.length||order.some(id=>!known.includes(id)))throw Error(key+': cần giữ đủ ID native, không trùng');
 }
 exact(a.tokens,Object.keys(appContract.spec),'tokens');
 for(const [key,spec] of Object.entries(appContract.spec)){const v=a.tokens[key];if(typeof spec[0]==='boolean'?typeof v!=='boolean':!Number.isInteger(v)||v<spec[1]||v>spec[2])throw Error(key+': giá trị ngoài giới hạn');}
 return a;
}
export function validateStudio(s){
 exact(s,['version','surfaces','tokens','player'],'Studio');
 const {player,...app}=s;validateApp(app);validate(player);return s;
}
export function parseStudio(raw,current=studioDefaults()){
 if(typeof raw!=='string'||raw.length>56000)throw Error('JSON quá lớn');
 const s=JSON.parse(raw);return s.version===1?validateStudio({...current,player:parse(raw)}):clone(validateStudio(s));
}
export function serializeStudio(s){return JSON.stringify(validateStudio(s),null,2)}
export function reorderApp(a,surface,order){const next=clone(a);next.surfaces[surface]=[...order];return validateApp(next)}
export function tokenApp(a,key,value){const next=clone(a);next.tokens[key]=value;return validateApp(next)}

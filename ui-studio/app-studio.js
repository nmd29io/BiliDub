import {appContract} from './app-contract.js';
import {reorderApp,tokenApp,appDefaults} from './app-model.js';
export function createAppStudio({getApp,commitApp}){
 const node=(tag,cls,txt)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(txt!==undefined)n.textContent=txt;return n};
 const button=(txt,fn,cls='')=>{const n=node('button',cls,txt);n.type='button';n.onclick=fn;return n};
 const pick=id=>document.getElementById(id);
 const groups={shell:'Điều hướng',home:'Trang cá nhân',explore:'Khám phá',video:'Thẻ video',player:'Chi tiết trình phát',comments:'Bình luận',library:'Thư viện',history:'Lịch sử',account:'Tài khoản',web:'Nguồn web',catalog:'Danh sách video',author:'Tác giả',settings:'Cài đặt',runtime:'Runtime',piper:'Piper',asr:'Nhận dạng âm thanh'};
 const names={header:'Thanh tiêu đề',navigation:'Điều hướng dưới',dashboard:'Trang cá nhân',tools:'Công cụ',settings:'Danh mục',tabs:'Thanh tab',sheet:'Bottom sheet',biliTabs:'Tab Bilibili',xTabs:'Tab X',options:'Tùy chọn',search:'Tìm kiếm',toolbar:'Thanh công cụ',bilibili:'Bilibili',card:'Thẻ video',details:'Nội dung thẻ',controls:'Điều khiển',footer:'Cuối danh sách',body:'Nội dung',info:'Thông tin video',transcriptHeader:'Công cụ bản chép lời',transcriptLayers:'Lớp bản chép lời',transcriptBody:'Nội dung bản chép lời',series:'Danh sách tập',x:'X',player:'Trình phát',background:'Phát nền',volume:'Âm lượng',translation:'Dịch thuật',voice:'Giọng đọc',sync:'Đồng bộ',captions:'Phụ đề',storage:'Dữ liệu & bộ nhớ',diagnostics:'Chẩn đoán',modules:'Các runtime',actions:'Thao tác runtime',sources:'Nguồn model',import:'Nhập model',modelRow:'Dòng model',sampleRow:'Dòng mẫu giọng',configuration:'Cấu hình ASR'};
 const ids={title:'Tiêu đề',search:'Tìm kiếm',settings:'Cài đặt',link:'Mở liên kết',explore:'Khám phá',following:'Đang theo dõi',personal:'Cá nhân',profile:'Hồ sơ',library:'Thư viện',tools:'Công cụ',voice:'Giọng đọc',translation:'Dịch thuật',asr:'ASR',accounts:'Tài khoản',player:'Trình phát',captions:'Phụ đề',storage:'Dữ liệu và bộ nhớ',appearance:'Giao diện',studio:'UI Studio · JSON',diagnostics:'Chẩn đoán',about:'Thông tin ứng dụng',info:'Thông tin',comments:'Bình luận',transcript:'Bản chép lời',series:'Series',handle:'Tay kéo',heading:'Tiêu đề sheet',recommend:'Đề xuất',popular:'Phổ biến',forYou:'Dành cho bạn',translate:'Dịch',account:'Tài khoản',back:'Quay lại',query:'Ô tìm kiếm',history:'Lịch sử',likes:'Đã thích',saved:'Đã lưu',layout:'Bố cục',menu:'Menu',device:'Thiết bị',status:'Trạng thái',qr:'Mã QR',login:'Đăng nhập',cookie:'Cookie',verify:'Xác minh',logout:'Đăng xuất',cover:'Ảnh bìa',text:'Nội dung',metadata:'Lượt xem · thời lượng',source:'Nguồn',add:'Thêm',manage:'Quản lý',refresh:'Làm mới',more:'Xem thêm',video:'Video',followers:'Người theo dõi',sort:'Sắp xếp',list:'Danh sách',owner:'Tác giả',social:'Tương tác',follow:'Theo dõi vị trí',textRules:'Xử lý văn bản',original:'Bản gốc',translated:'Bản dịch',pinyin:'Pinyin',layers:'Các lớp',notice:'Thông báo',episodes:'Các tập',quality:'Chất lượng',mode:'Chế độ',decoder:'Giải mã',mini:'Miniplayer',autoPip:'PiP tự động',backgroundAudio:'Phát nền',tts:'TTS',duck:'Giảm âm video',translator:'Bộ dịch',style:'Phong cách',test:'Thử dịch',engine:'Engine TTS',androidTts:'TTS Android',preview:'Nghe thử',merge:'Gộp câu',adaptive:'Đồng bộ thích ứng',enabled:'Hiện phụ đề',size:'Kích thước',runtime:'Runtime',cache:'Cache',ram:'Model trong RAM',log:'Nhật ký',deep:'Chẩn đoán sâu',mpv:'MPV',piper:'Piper',sherpa:'Sherpa-ONNX',primary:'Thao tác chính',options:'Tùy chọn',close:'Đóng',hub:'PiperHub',nghi:'Nguồn giọng',model:'Model ONNX',config:'Cấu hình',import:'Nhập',lexicon:'Từ điển',label:'Tên model',listen:'Nghe',delete:'Xóa',language:'Ngôn ngữ',summary:'Tóm tắt',vad:'VAD',vadModel:'Model VAD',vadInfo:'Thông tin VAD',message:'Thông báo',choose:'Chọn',operation:'Tải / Xóa',toolbar:'Thanh công cụ'};
 const tokenNames={headerHeightDp:'Chiều cao header',headerCollapse:'Header thu gọn',headerSnapMs:'Thời gian snap header',navLabels:'Hiện nhãn điều hướng',homePaddingDp:'Lề trang cá nhân',homeCategoryRadiusDp:'Bo góc danh mục',homeCategoryMinDp:'Chiều cao danh mục',homeRowMinDp:'Chiều cao hàng',transitionMs:'Chuyển màn hình (−1: mặc định)',tabHeightDp:'Chiều cao tab',tabSwipe:'Vuốt đổi tab',sheetRadiusDp:'Bo góc sheet',sheetTitleSp:'Cỡ tiêu đề sheet',sheetHandleDp:'Chiều rộng tay kéo',sheetOpenMs:'Mở sheet',sheetCloseMs:'Đóng sheet',sheetSnapMs:'Snap sheet',sheetSwipeDp:'Ngưỡng vuốt sheet',sheetBodyDrag:'Kéo từ nội dung sheet',cardCornerDp:'Bo góc thẻ',thumbCornerDp:'Bo góc ảnh',cardGapDp:'Khoảng cách trong thẻ',cardBottomGapDp:'Khoảng cách giữa thẻ',cardTextScalePct:'Cỡ chữ thẻ',cardMetadata:'Hiện metadata',cardSubtitleBadge:'Hiện nhãn phụ đề',feedPaddingDp:'Lề danh sách',accountPaddingDp:'Lề tài khoản',accountButtonDp:'Chiều cao nút tài khoản',transcriptTextSp:'Cỡ chữ transcript',transcriptTimeSp:'Cỡ thời gian',transcriptRowPaddingDp:'Lề transcript',managerPaddingDp:'Lề quản lý model',managerButtonDp:'Chiều cao nút quản lý'};
 let selected='shell.navigation',allTokens=false,sorter=null,preview=false,sheetState='LOWER';
 const label=k=>names[k]||k;
 const title=s=>groups[s.split('.')[0]]+' · '+label(s.split('.')[1]);
 const horiz=s=>/\.(header|navigation|tabs|biliTabs|xTabs|options|search|toolbar|controls|footer|transcriptHeader|transcriptLayers|modelRow|sampleRow|actions|sources)$/.test(s);
 const tokenKeys=s=>Object.keys(appContract.spec).filter(k=>{
  const p=s.split('.')[0];return allTokens||k==='transitionMs'||(p==='shell'&&/^(header|nav)/.test(k))||(['home','settings'].includes(p)&&k.startsWith('home'))||(/tabs$/i.test(s)&&k.startsWith('tab'))||(s==='player.sheet'&&k.startsWith('sheet'))||(['video','explore','web','catalog','history','author','library'].includes(p)&&/^(card|thumb|feed)/.test(k))||(p==='account'&&k.startsWith('account'))||(p==='player'&&s.includes('transcript')&&k.startsWith('transcript'))||(['runtime','piper','asr'].includes(p)&&k.startsWith('manager'));
 });
 function render(){
  if(sorter){sorter.destroy();sorter=null}
  const a=getApp(),t=a.tokens,p=selected.split('.')[0],order=a.surfaces[selected];
  const list=pick('appSurfaces'),query=pick('appSearch').value.toLowerCase();list.replaceChildren();
  for(const [group,name] of Object.entries(groups)){
   const matches=Object.keys(a.surfaces).filter(s=>s.startsWith(group+'.')&&(title(s)+' '+s).toLowerCase().includes(query));
   if(!matches.length)continue;list.append(node('h3','app-group',name));
   for(const s of matches){const b=button(label(s.split('.')[1]),()=>{selected=s;render()},s===selected?'active':'');b.dataset.surface=s;list.append(b)}
  }
  pick('appTitle').textContent=title(selected);pick('appId').textContent=selected;
  const phone=pick('appPhone');phone.replaceChildren();phone.style.setProperty('--app-pad',(p==='account'?t.accountPaddingDp:['piper','asr','runtime'].includes(p)?t.managerPaddingDp:['home','settings'].includes(p)?t.homePaddingDp:t.feedPaddingDp)+'px');phone.style.setProperty('--app-radius',(selected==='player.sheet'?t.sheetRadiusDp:p==='video'?t.cardCornerDp:t.homeCategoryRadiusDp)+'px');phone.style.setProperty('--app-gap',t.cardGapDp+'px');
  const status=node('div','native-status','9:41  •••                          ▰');phone.append(status);
  const header=node('div','native-header',p==='shell'?'BiliDub':groups[p]);header.style.minHeight=t.headerHeightDp+'px';header.style.transitionDuration=t.headerSnapMs+'ms';phone.append(header);
  if(p==='player'){const vid=node('div','native-video');vid.append(node('span','','▶'),node('small','','MPV · video mô phỏng'));phone.append(vid)}
  const body=node('div','native-body '+(horiz(selected)?'horizontal':''));
  for(const id of order){
   if(p==='video'&&id==='metadata'&&!t.cardMetadata)continue;
   const item=button(ids[id]||id,()=>{if(preview)pick('appFeedback').textContent='Sự kiện native: '+selected+' / '+id+' (mô phỏng).'},'native-item');item.dataset.node=id;
   if(selected==='shell.navigation'&&!t.navLabels){item.setAttribute('aria-label',ids[id]||id);item.textContent=({explore:'⌂',following:'♡',personal:'●'})[id]||'•'}
   if(/tabs$/i.test(selected))item.style.minHeight=t.tabHeightDp+'px';
   else if(['asr','runtime','piper'].includes(p))item.style.minHeight=t.managerButtonDp+'px';
   else if(p==='account')item.style.minHeight=t.accountButtonDp+'px';
   else if(p==='home'||p==='settings')item.style.minHeight=(selected==='home.settings'?t.homeCategoryMinDp:t.homeRowMinDp)+'px';
   if(p==='video'){item.style.marginBottom=t.cardBottomGapDp+'px';item.style.fontSize=(14*t.cardTextScalePct/100)+'px';if(id==='cover'){item.classList.add('native-cover');item.style.borderRadius=t.thumbCornerDp+'px';item.append(node('small','',t.cardSubtitleBadge?'▶  12:40  ·  CC':'▶  12:40'))}}
   if(selected.includes('transcript')){item.style.fontSize=t.transcriptTextSp+'px';item.style.padding=t.transcriptRowPaddingDp+'px';if(id==='list'){const tm=node('small','','00:12');tm.style.fontSize=t.transcriptTimeSp+'px';item.append(tm,node('div','','Xin chào, hôm nay chúng ta…'))}}
   if(selected==='player.sheet'&&id==='handle'){item.classList.add('native-handle');item.textContent='';const grip=node('span','native-grip');grip.style.width=t.sheetHandleDp+'px';item.append(grip);item.setAttribute('aria-label','Tay kéo')}
   if(selected==='player.sheet'&&id==='heading')item.style.fontSize=t.sheetTitleSp+'px';
   body.append(item);
  }
  if(selected==='player.sheet'){
   phone.classList.add('sheet-demo');const states=node('div','native-sheet-states');const sample=node('div','native-sheet-sample','Nội dung / danh sách mô phỏng');
   body.append(sample);body.classList.add('native-sheet');phone.append(node('div','native-fill',''),states,body);
   const stateButtons=[];
   const setSheet=(next,animate=true)=>{const prior=sheetState;sheetState=next;body.style.transitionDuration=(animate?(next==='CLOSED'?t.sheetCloseMs:prior==='CLOSED'?t.sheetOpenMs:t.sheetSnapMs):0)+'ms';body.dataset.state=next;stateButtons.forEach(b=>b.classList.toggle('active',b.dataset.state===next));pick('appFeedback').textContent='Sheet · '+({CLOSED:'Đóng',LOWER:'Dưới player',FULL:'Toàn màn hình'})[next]};
   for(const [key,name] of Object.entries({CLOSED:'Đóng',LOWER:'Dưới player',FULL:'Toàn màn hình'})){const b=button(name,()=>setSheet(key));b.dataset.state=key;stateButtons.push(b);states.append(b)}
   let down=null;body.onpointerdown=e=>{if(!preview||(!e.target.closest('.native-handle')&&!t.sheetBodyDrag))return;down=e.clientY;body.setPointerCapture(e.pointerId)};body.onpointerup=e=>{if(down===null)return;const dy=e.clientY-down;down=null;if(dy < -t.sheetSwipeDp)setSheet('FULL');else if(dy>t.sheetSwipeDp)setSheet(sheetState==='FULL'?'LOWER':'CLOSED')};body.onpointercancel=()=>{down=null};
   setSheet(sheetState,false);
  }else{
   phone.classList.remove('sheet-demo');if(selected==='shell.navigation')phone.append(node('div','native-fill','Khám phá'),body);else phone.append(body,node('div','native-fill',''));
   let startX=0,startY=0;body.onpointerdown=e=>{startX=e.clientX;startY=e.clientY};body.onpointerup=e=>{if(preview&&/tabs$/i.test(selected)&&Math.abs(e.clientX-startX)>40)pick('appFeedback').textContent=t.tabSwipe?'Vuốt đổi tab · mô phỏng':'Vuốt đổi tab đã tắt';if(preview&&p==='shell'&&Math.abs(e.clientY-startY)>35){header.style.minHeight=(t.headerCollapse&&e.clientY<startY?0:t.headerHeightDp)+'px';header.style.maxHeight=(t.headerCollapse&&e.clientY<startY?0:t.headerHeightDp)+'px';header.style.overflow='hidden';pick('appFeedback').textContent=t.headerCollapse?'Header thu gọn · mô phỏng':'Thu gọn header đã tắt'}};
  }
  phone.append(node('div','native-system','━'));
  const orderList=pick('appOrder');orderList.replaceChildren();
  order.forEach((id,i)=>{const r=node('div','app-order-row');r.dataset.id=id;const handle=node('span','app-drag','⠿');handle.title='Kéo để sắp xếp';r.append(handle,node('span','app-node-name',ids[id]||id));const move=d=>{const next=[...order];[next[i],next[i+d]]=[next[i+d],next[i]];commitApp(reorderApp(a,selected,next),'Đã đổi thứ tự')};const up=button('↑',()=>move(-1)),down=button('↓',()=>move(1));up.disabled=i===0;down.disabled=i===order.length-1;up.title='Lên';down.title='Xuống';r.append(up,down);orderList.append(r)});
  if(window.Sortable)sorter=Sortable.create(orderList,{handle:'.app-drag',animation:150,onEnd:()=>{const next=[...orderList.children].map(n=>n.dataset.id);commitApp(reorderApp(a,selected,next),'Đã đổi thứ tự')}});
  const container=pick('appTokens');container.replaceChildren();
  for(const key of tokenKeys(selected)){const spec=appContract.spec[key],row=node('label','app-token'),caption=node('span','',tokenNames[key]||key),input=node('input');input.dataset.token=key;row.append(caption,input);if(typeof spec[0]==='boolean'){input.type='checkbox';input.checked=t[key];input.onchange=()=>commitApp(tokenApp(a,key,input.checked),'Đã cập nhật thuộc tính')}else{input.type='number';input.min=spec[1];input.max=spec[2];input.step=1;input.value=t[key];input.onchange=()=>{if(!input.checkValidity()||input.value===''){input.value=t[key];return}commitApp(tokenApp(a,key,Number(input.value)),'Đã cập nhật thuộc tính')}}container.append(row)}
  pick('appResetSurface').onclick=()=>commitApp(reorderApp(a,selected,appDefaults().surfaces[selected]),'Đã khôi phục thứ tự vùng');
  pick('appPreview').textContent=preview?'Dừng chạy thử':'Chạy thử';pick('appFeedback').textContent=preview?'Chọn một nút để mô phỏng sự kiện native.':'Preview bố cục theo registry Java; không gọi API hoặc phát video.';
 }
 pick('appSearch').oninput=render;pick('appAllTokens').onchange=e=>{allTokens=e.target.checked;render()};pick('appPreview').onclick=()=>{preview=!preview;render()};
 return {render};
}

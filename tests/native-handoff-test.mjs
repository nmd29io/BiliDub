import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
const script=readFileSync(new URL('../BiliDub.user.js',import.meta.url),'utf8');
function run(href) {
  const location={href}; let open; const alerts=[];
  runInNewContext(script,{location,URL,alert:m=>alerts.push(m),GM_registerMenuCommand:(label,cb)=>{assert.equal(label,'Mở bằng BiliDub');open=cb;}});
  assert.equal(location.href,href);
  open();return {href:location.href,alerts};
}
test('opens BiliDub with current BV URL and part, omitting tracking parameters',()=>{
  const r=run('https://m.bilibili.com/video/BV1o1rHBxEbe/?p=3&spm=abc#foo');
  assert.equal(r.href,'intent://video?url='+encodeURIComponent('https://www.bilibili.com/video/BV1o1rHBxEbe/?p=3')+'#Intent;scheme=bilidub;package=io.nmd29.bilidub;end');
  assert.equal(r.alerts.length,0);
});
test('AV video works without part',()=>{
  assert.match(run('https://www.bilibili.com/video/av123').href,/intent:\/\/video\?url=https%3A%2F%2Fwww.bilibili.com%2Fvideo%2Fav123#/);
});
test('rejects unsupported URL and malformed/duplicate part',()=>{
  for(const href of ['https://example.org/video/av123','https://www.bilibili.com/video/invalid','https://www.bilibili.com/video/av1?p=0','https://www.bilibili.com/video/av1?p=1&p=2']){
    const r=run(href);assert.equal(r.href,href);assert.equal(r.alerts.length,1);
  }
});
test('localized video URL from b23.tv resolves to the canonical video URL',()=>{
  const r=run('https://www.bilibili.com/en/video/BV1v3y6zAEnF?p=1&share_source=COPY');
  assert.equal(r.href,'intent://video?url='+encodeURIComponent('https://www.bilibili.com/video/BV1v3y6zAEnF?p=1')+'#Intent;scheme=bilidub;package=io.nmd29.bilidub;end');
  assert.equal(r.alerts.length,0);
});
test('Bangumi season and episode handoff',()=>{
  for(const path of ['/bangumi/play/ss118920','/bangumi/play/ep12345']){
    const r=run('https://m.bilibili.com'+path+'?spm=abc');
    assert.equal(r.href,'intent://video?url='+encodeURIComponent('https://www.bilibili.com'+path)+'#Intent;scheme=bilidub;package=io.nmd29.bilidub;end');
    assert.equal(r.alerts.length,0);
  }
});

const webScript=readFileSync(new URL('../BiliDub.web.user.js',import.meta.url),'utf8');
function webRun(href,isTop=true){
  const location={href},self={},window={self,top:isTop?self:{}};
  let command;const alerts=[];
  runInNewContext(webScript,{location,window,URL,alert:m=>alerts.push(m),GM_registerMenuCommand:(_label,cb)=>{command=cb;}});
  assert.equal(location.href,href);
  if(command)command();
  return {href:location.href,alerts,registered:!!command};
}
test('web companion hands off only after explicit command, without fragment or headers',()=>{
  assert.equal(webRun('https://example.com/watch#player').href,
    'intent://video?url='+encodeURIComponent('https://example.com/watch')+'#Intent;scheme=bilidub;package=io.nmd29.bilidub;end');
  assert.equal(webRun('https://example.com/watch',false).registered,false);
});
test('web companion rejects query, private names and credentials',()=>{
  for(const url of ['https://example.com/watch?token=private','https://127.0.0.1/','https://host.local/','https://u:p@example.com/watch','http://example.com/watch']){
    const result=webRun(url);assert.equal(result.href,url);assert.equal(result.alerts.length,1);
  }
});

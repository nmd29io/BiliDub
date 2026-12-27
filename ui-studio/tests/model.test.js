import test from 'node:test';
import assert from 'node:assert/strict';
import {defaults,validate,parse,serialize,edit,move,binding,dispatch,visible,supported,copyProfile} from '../model.js';
test('canonical Android default and round trip',()=>{
  const c=defaults();assert.deepEqual(validate(c),c);assert.deepEqual(parse(serialize(c)),c);
  assert.deepEqual(binding(c,'minimize').hold,['pip']);
});
test('native profile constraints, drag/reorder, protected controls',()=>{
  const c=defaults(),n=move(c,'portrait','volume','bottom',1);
  assert.equal(n.profiles.portrait.bottom[1],'volume');
  assert.equal(c.profiles.portrait.bottom.includes('volume'),false);
  assert.throws(()=>move(c,'mini','volume','bottom'));
  assert.throws(()=>move(c,'portrait','play',null));
  assert.throws(()=>move(c,'portrait','time','left'));
  assert.throws(()=>move(c,'floating','expand','bottom'));
  assert.deepEqual(copyProfile(n,'portrait','fullscreen').profiles.fullscreen,n.profiles.portrait);
});
test('validation mirrors native rejection cases',()=>{
  for(const change of [
    c=>c.script='evil',c=>c.version=2,c=>c.fadeMs=99999,
    c=>c.profiles.portrait.left=['play'],c=>c.profiles.mini.bottom=['play'],
    c=>c.buttons.settings={click:['close']},c=>c.buttons.captions={click:['launchUrl']},
    c=>c.buttons.captions={click:['close','play']},c=>c.gesture.tap=[],
    c=>c.profiles.portrait.left=['time'],c=>c.buttons.play={when:'ready'},
    c=>c.profiles.fullscreen.right=['settings','captions','pip','mode'],
    c=>c.gesture.hold='true',c=>c.buttons.volume={extra:'x'}
  ])assert.throws(()=>edit(defaults(),change));
  assert.throws(()=>parse(' '.repeat(24001)));assert.throws(()=>parse('{"__proto__":{}}'));
});
test('valid action chain, predicate and capability simulation',()=>{
  const c=edit(defaults(),c=>{c.buttons.volume={click:['captions','volume'],when:'ready'}});
  const calls=[];dispatch(binding(c,'volume').click,x=>{calls.push(x);return true});
  assert.deepEqual(calls,['captions','volume']);calls.length=0;dispatch(binding(c,'volume').click,x=>{calls.push(x);return false});assert.deepEqual(calls,['captions']);
  assert.equal(visible('paused',{ready:true,playing:false}),true);
  assert.equal(visible('playing',{ready:false,playing:true}),false);
  assert.equal(supported('series',{series:false}),false);
});

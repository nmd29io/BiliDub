import test from 'node:test';
import assert from 'node:assert/strict';
import {simulate,defaultState} from '../simulator.js';
const initial=()=>({state:defaultState(),mode:'portrait',position:4,controls:true,closed:false});
test('playback simulation is isolated from caller and applies ordered chains',()=>{
 const i=initial(),n=simulate(['captions','back10','play'],i);
 assert.equal(n.position,0);assert.equal(n.state.captions,false);assert.equal(n.state.playing,false);
 assert.equal(i.position,4);assert.equal(i.state.captions,true);
});
test('host guards stop invalid chain and unavailable actions',()=>{
 const i=initial();i.state.ready=false;
 const n=simulate(['back10','captions'],i);assert.equal(n.events.length,1);assert.equal(n.events[0].blocked,true);assert.equal(n.state.captions,true);
 i.state.series=false;assert.equal(simulate(['series'],i).events[0].blocked,true);
});
test('system PiP is not floating mini profile; mode and close are independent',()=>{
 const i=initial(),pip=simulate(['pip'],i);assert.equal(pip.mode,'portrait');assert.match(pip.events[0].note,/PiP hệ thống/);
 const mini=simulate(['minimize'],i);assert.equal(mini.mode,'mini');
 assert.equal(simulate(['fullscreen'],mini).events[0].blocked,true);
 assert.equal(simulate(['expand'],mini).mode,'portrait');
 assert.equal(simulate(['close','play'],mini).events.length,1);
});

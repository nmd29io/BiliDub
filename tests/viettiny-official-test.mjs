// Official source is pinned byte-for-byte; no JS engine or Python in the app UI.
import {readFileSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {test} from 'node:test';
import assert from 'node:assert/strict';
const source=readFileSync(new URL('../android-tts-bridge/app/src/main/assets/viettiny/g2p.js',import.meta.url));
const {G2P,normalize,normalizeEnglish}=await import('data:text/javascript;base64,'+source.toString('base64'));
test('unmodified VietTiny source at d52da44',()=>{
  assert.equal(createHash('sha256').update(source).digest('hex'),'ad16c4df06c6ca3b98835f5d69f48fe6c4349b8ec817f44105137d9309497bca');
});
test('official Vietnamese and English text normalization',()=>{
  assert.match(normalize('Giá 1.500.000 đồng.'),/một triệu năm trăm nghìn đồng/);
  assert.match(normalize('Ngày 31/12/2026.'),/ba mươi mốt tháng mười hai năm hai nghìn không trăm hai mươi sáu/);
  assert.match(normalizeEnglish('I have 12 apples and 3.5 liters.'),/twelve apples and three point five liters/);
  assert.match(normalizeEnglish('Dr. Smith paid $12.50.'),/doctor smith paid twelve dollars and fifty cents/);
});
test('official lexicon and language-style frontend',async()=>{
  const g=new G2P('xin\tsˈin\nchào\ttʃˈaː2w\nbạn\tbˈaː6n\nhello\thəlˈoʊ\nwelcome\twˈɛlkʌm\nworld\twˈɜːld\n\nABC\t*\n\nabc\n\nxin\t1\n\nread\ta\tb\t0');
  await g.learn('Xin chào bạn! Hello, welcome world!');
  assert.deepEqual(g.styled('Xin chào bạn! Hello, welcome world!'),[
    ['sˈin tʃˈaː2w bˈaː6n!',false],['həlˈoʊ, wˈɛlkʌm wˈɜːld!',true],
  ]);
});

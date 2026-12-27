import {readFileSync,writeFileSync} from 'node:fs';
import {execFileSync} from 'node:child_process';
import {fileURLToPath} from 'node:url';
import {contract as old} from '../contract.js';
const root=fileURLToPath(new URL('../../',import.meta.url));
const source=readFileSync(root+old.source,'utf8');
const data={source:old.source,base:old.base};
for(const k of ['MAIN','MINI','ACTIONS','CHAIN','CONDITIONS','PROTECTED']){
  const m=source.match(new RegExp('static final Set<String> '+k+'=set\\(([^;]*)\\);'));
  if(!m)throw Error('Engine registry changed: '+k);
  data[k]=Array.from(m[1].matchAll(/"([^"]+)"/g),x=>x[1]);
}
data.DEFAULT=JSON.parse(JSON.parse(source.match(/static final String DEFAULT=("(?:\\.|[^"\\])*");/)[1]));
if(process.argv.includes('--check')){
  if(JSON.stringify(data)!==JSON.stringify(old))throw Error('Contract drift; review native rules before regenerating.');
  console.log('PASS Java contract registry + defaults');
}else{
  data.base=execFileSync('git',['rev-parse','HEAD'],{cwd:root,encoding:'utf8'}).trim();
  writeFileSync(new URL('../contract.js',import.meta.url),'// Generated from PlayerUiConfig.java; see tools/sync-contract.mjs.\nexport const contract = '+JSON.stringify(data,null,2)+';\n');
}

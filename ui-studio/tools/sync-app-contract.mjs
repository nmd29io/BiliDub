import {readFileSync,writeFileSync} from 'node:fs';
const java=readFileSync(new URL('../../android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/settings/AppUiConfig.java',import.meta.url),'utf8');
const extract=name=>JSON.parse(JSON.parse(java.match(new RegExp('String '+name+'=(".*?");'))[1]));
const expected='// Generated from AppUiConfig.java — do not edit by hand.\nexport const appContract = '+JSON.stringify({defaults:extract('DEFAULT'),spec:extract('TOKEN_SPEC')},null,2)+';\n';
const path=new URL('../app-contract.js',import.meta.url);
if(process.argv.includes('--check')){if(readFileSync(path,'utf8')!==expected)throw Error('Native app contract drift')}else writeFileSync(path,expected);

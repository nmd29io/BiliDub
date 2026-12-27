// Run separately on a Chromium-capable machine: npm exec playwright install chromium
import {chromium} from 'playwright';
import assert from 'node:assert/strict';
import {createServer} from 'node:http';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
const file=fileURLToPath(new URL('../dist/BiliDub-UI-Studio.html',import.meta.url));
const server=createServer((req,res)=>{res.setHeader('Content-Type','text/html; charset=utf-8');res.end(readFileSync(file))});
await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
let browser;
try{
 browser=await chromium.launch({headless:true});
 const page=await browser.newPage({viewport:{width:1440,height:940}}),errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 await page.goto('http://127.0.0.1:'+server.address().port);
 await page.waitForSelector('.device');
 assert.equal(await page.evaluate(()=>typeof window.Sortable),'function');
 assert.equal(await page.locator('.chip').count(),8);
 await page.locator('.palette-item[title="volume"]').click();
 await page.getByRole('button',{name:'Thêm vào bố cục'}).click();
 assert.equal(await page.locator('.chip').count(),9);
 await page.locator('#undo').click();assert.equal(await page.locator('.chip').count(),8);
 await page.locator('#redo').click();assert.equal(await page.locator('.chip').count(),9);
 await page.locator('.palette-item[title="back10"]').dragTo(page.locator('.drop-row').last());
 assert.equal(await page.locator('.chip').count(),10);
 await page.locator('#viewMode [data-view="preview"]').click();
 await page.locator('.control.play').click();assert.match(await page.locator('#log').textContent(),/play/);
 await page.locator('#inspectorTabs [data-tab="json"]').click();
 const json=await page.getByRole('textbox',{name:'JSON player config'}).inputValue();assert.equal(JSON.parse(json).profiles.portrait.bottom.includes('back10'),true);
 await page.locator('#import').click();await page.locator('#dialog textarea').fill('{"version":2}');await page.locator('#dialog').getByRole('button',{name:'Áp dụng'}).click();assert.ok(await page.locator('#dialog .error').textContent());
 await page.locator('#dialog').getByRole('button',{name:'×'}).click();
 await page.locator('#android').click();assert.match(await page.locator('#dialog').textContent(),/Giao diện động/);
 await page.locator('#dialog').getByRole('button',{name:'×'}).click();
 await page.setViewportSize({width:390,height:844});assert.ok(await page.locator('.device').isVisible());assert.equal(errors.length,0,errors.join('\n'));
 console.log('PASS browser editor smoke');
}finally{await browser?.close();server.close()}

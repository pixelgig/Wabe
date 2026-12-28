import {readFile} from 'node:fs/promises';
import {test} from 'node:test';
import assert from 'node:assert/strict';
const code=(await readFile(new URL('worker.mjs',import.meta.url),'utf8')).replace("import page from './page.html';","const page='%%VERSION%%';");
const {selectRelease,default:worker}=await import('data:text/javascript;base64,'+Buffer.from(code).toString('base64'));
const pinned='https://raw.githubusercontent.com/pixelgig/Wabe/'+'a'.repeat(40)+'/Wabe.apk';
const old={tag_name:'v1',published_at:'2026-01-01',body:'[Download]('+pinned+')'};
const url='https://github.com/pixelgig/Wabe/releases/download/v2/Wabe.apk';
const latest={tag_name:'v2',published_at:'2026-02-01',assets:[{state:'uploaded',name:'Wabe.apk',browser_download_url:url}]};
test('newest published APK wins',()=>assert.equal(selectRelease([old,latest]).url,url));
test('drafts and unrelated links are skipped',()=>{
  assert.equal(selectRelease([old,{...latest,draft:true},{...latest,assets:[],body:'https://example.com/evil.apk'}]).url,pinned);
});
test('preview release with pinned APK',()=>assert.equal(selectRelease([{...old,prerelease:true}]).preview,true));
test('unsigned hooks fail',async()=>{
  const r=await worker.fetch(new Request('https://wabe.pixelgig.top/github-release',{method:'POST'}),{},{});
  assert.equal(r.status,401);
});

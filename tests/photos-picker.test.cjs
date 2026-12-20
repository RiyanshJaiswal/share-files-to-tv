const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const html = fs.readFileSync('app/src/main/assets/index.html','utf8');
assert.match(html, /id="photos" type="file" accept="image\/\*,video\/\*"/);
assert.match(html, /id="files" type="file" multiple/);
const makeInput = () => ({
  files: [], disabled: false,
  set value(v) { assert.equal(v,''); this.files=[]; }
});
const elements={photos:makeInput(),files:makeInput(),selection:{},send:{},progress:{},speed:{},status:{}};
const sent=[];
let clock=0;
const key='1234567890abcdef'.repeat(2);
class XHR {
  constructor(){this.upload={};this.headers={};}
  open(method,path){assert.equal(method,'POST');assert.equal(path,'/upload');}
  setRequestHeader(name,value){this.headers[name]=value;}
  send(file){
    sent.push({file,headers:this.headers});
    clock+=1000;this.upload.onprogress({loaded:file.size/2});
    assert.match(elements.speed.textContent,/Live:/);
    clock+=1000;this.upload.onprogress({loaded:file.size});
    assert.equal(elements.speed.textContent,'Saving on receiver…');
    this.status=201;this.onload();
  }
}
vm.runInNewContext(html.match(/<script>([\s\S]*?)<\/script>/)[1],{
 document:{getElementById:id=>elements[id]},location:{hash:'#'+key},performance:{now:()=>clock},XMLHttpRequest:XHR
});
(async()=>{
 const movie={name:'Camera roll.mov',size:60000000,type:'video/quicktime'};
 elements.files.files=[{name:'previous.txt',size:1}];
 elements.photos.files=[movie]; elements.photos.onchange();
 assert.equal(elements.files.files.length,0);
 assert.match(elements.selection.textContent,/Camera roll\.mov \(60\.0 MB\)/);
 await elements.send.onclick();
 assert.equal(sent.length,1); assert.equal(sent[0].file,movie);
 assert.equal(sent[0].headers['X-File-Name'],'Camera%20roll.mov');
 assert.equal(sent[0].headers['X-TV-Pair'],key);
 assert.match(elements.status.textContent,/Average: 30\.0 MB\/s/);
 assert.equal(elements.photos.disabled,false); assert.equal(elements.photos.files.length,0);
 console.log('PASS direct Photos video selection, byte-based speed display and sender reset');
 const doc={name:'document.pdf',size:8000000};
 elements.photos.files=[movie]; elements.files.files=[doc]; elements.files.onchange();
 assert.equal(elements.photos.files.length,0);
 await elements.send.onclick();
 assert.equal(sent.length,2); assert.equal(sent[1].file,doc);
 console.log('PASS ordinary Files route still works');
})().catch(e=>{console.error(e);process.exitCode=1});

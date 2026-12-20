'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const script=fs.readFileSync('app/src/main/assets/index.html','utf8').match(/<script>([\s\S]*?)<\/script>/)[1];
function make(hash,replies) {
  const input = () => ({ files: [], disabled: false, set value(v) { if (v === '') this.files = []; } });
  const elements={send:{disabled:false},files:input(),photos:input(),selection:{},speed:{},progress:{value:0},status:{textContent:''}};
  const uploads=[];
  let clock=0;
  class XHR {
    constructor(){this.upload={};this.headers={};}
    open(method,url){this.method=method;this.url=url;}
    setRequestHeader(k,v){this.headers[k]=v;}
    send(file){
      uploads.push({file,headers:this.headers,url:this.url,method:this.method});
      const status=replies.shift();
      this.status=status;
      this.responseText=status===201?'Saved':'Scan the current QR code';
      this.upload.onprogress({lengthComputable:true,loaded:1,total:2});
      this.onload();
    }
  }
  vm.runInNewContext(script,{document:{getElementById:id=>elements[id]},location:{hash},XMLHttpRequest:XHR,performance:{now:()=>clock+=1000}});
  return {elements,uploads};
}
(async()=>{
 const invalid=make('#bad',[]);
 assert.equal(invalid.elements.send.disabled,true);
 assert.match(invalid.elements.status.textContent,/Scan the current QR/);
 console.log('PASS sender refuses missing or invalid pairing token');
 const key='a'.repeat(32), c=make('#'+key,[201,201]);
 await c.elements.send.onclick();
 assert.match(c.elements.status.textContent,/Choose at least one/);
 console.log('PASS sender requests a file before uploading');
 c.elements.files.files=[{name:'photo.jpg',size:30000000},{name:'फ़ाइल.mp4',size:30000000}];
 await c.elements.send.onclick();
 assert.deepEqual(c.uploads.map(x=>x.file.name),['photo.jpg','फ़ाइल.mp4']);
 assert.equal(c.uploads[1].headers['X-File-Name'],encodeURIComponent('फ़ाइल.mp4'));
 assert.equal(c.uploads[1].headers['X-TV-Pair'],key);
 assert.equal(c.elements.progress.value,100);
 assert.match(c.elements.status.textContent,/2 file\(s\) saved/);
 assert.match(c.elements.status.textContent,/10\.0 MB\/s/);
 console.log('PASS sender queues selected files, encodes names and reports success');
 const f=make('#'+key,[403,201]);
 f.elements.files.files=[{name:'one.jpg'},{name:'two.jpg'}];
 await f.elements.send.onclick();
 assert.equal(f.uploads.length,1);
 assert.match(f.elements.status.textContent,/Scan the current QR/);
 assert.equal(f.elements.send.disabled,false);
 console.log('PASS sender presents rejection and restores controls');
})().catch(e=>{ console.error(e); process.exitCode=1; });

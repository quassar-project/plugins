const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs/promises');
const path=require('node:path');
const os=require('node:os');
const http=require('node:http');
const {DocumentationRepository,unzip}=require('../documentation-repository');
const {DocumentationIndex}=require('../documentation-index');
const fixture=path.resolve(__dirname,'../../fixtures/documentation/source.zip');
test('loads the configured model ZIP and shares the IDE-owned cache',async()=>{
 const archive=await fs.readFile(fixture);let requests=0;
 const server=http.createServer((request,response)=>{requests++;response.writeHead(200,{'Content-Type':'application/zip'});response.end(archive);});
 const storage=await fs.mkdtemp(path.join(os.tmpdir(),'quassar-doc-cache-'));
 await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
 try{
  const url=`http://127.0.0.1:${server.address().port}/model.zip`;
  const client={workspace:{isTrusted:true}};
  const first=new DocumentationRepository(client,storage);
  const sources=await first.remote(url);
  assert.ok(new DocumentationIndex(sources).at('Architecture network',2).html.includes('<table'));
  assert.equal((await first.remote(url)).length,sources.length);
  const second=new DocumentationRepository(client,storage);
  assert.equal((await second.remote(url)).length,sources.length);
  assert.equal(requests,1);
  assert.equal((await fs.readdir(storage)).length,1);
 }finally{server.closeAllConnections();await new Promise(resolve=>server.close(resolve));await fs.rm(storage,{recursive:true,force:true});}
});
test('untrusted workspaces do not fetch or poison the later trusted cache',async()=>{
 const repository=new DocumentationRepository({workspace:{isTrusted:false}},'/unused');
 assert.deepEqual(await repository.remote('https://example.com/model.zip'),[]);
 assert.equal(repository.cache.size,0);
});
test('rejects invalid archives instead of attempting filesystem extraction',()=>{
 assert.throws(()=>unzip(Buffer.from('not a zip')));
});

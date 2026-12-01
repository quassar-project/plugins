const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const actualAdapters = require('../documentation-adapters');
async function fixture(supportsWindows) {
  let provider, action, panel;
  const commands=[];
  const vscode={
    languages:{registerHoverProvider(language, implementation){provider=implementation;return{dispose(){}};}},
    commands:{registerCommand(name, implementation){action=implementation;return{dispose(){}};},async getCommands(){return supportsWindows?['workbench.action.moveEditorToNewWindow']:[];},async executeCommand(command){commands.push(command);}},
    window:{createWebviewPanel(){panel={active:true,webview:{}};return panel;}},ViewColumn:{Active:1},
    MarkdownString:class{constructor(value){this.value=value;}},Hover:class{constructor(contents,range){this.contents=contents;this.range=range;}},Range:class{}
  };
  const scope={module:{exports:{}},require(name){if(name==='vscode')return vscode;if(name==='./documentation-adapters')return actualAdapters;if(name==='./documentation-repository')return{DocumentationRepository:class{async index(){return{at(){return{title:'Architecture',html:'<table><tr><td>Encoder</td></tr></table>',start:0,end:12};}};}}};throw new Error(name);}};
  vm.runInNewContext(fs.readFileSync(require.resolve('../extension'),'utf8'),scope);
  scope.module.exports.activate({globalStorageUri:{fsPath:'/tmp/docs'},subscriptions:[]});
  const hover=await provider.provideHover({uri:{toString:()=> 'file:///model.tara'},getText:()=> 'Architecture network',offsetAt:()=>1,positionAt:offset=>offset},{},{isCancellationRequested:false});
  return{hover,commands,async open(){await action('file:///model.tara:0');return panel;},async unknown(){await action('unknown');return panel;}};
}
test('hover offers an explicit full-documentation action and opens a separate window',async()=>{
 const state=await fixture(true);
 assert.ok(state.hover.contents[1].value.includes('Open in new window'));
 assert.equal(state.hover.contents[0].isTrusted,false);
 const panel=await state.open();
 assert.ok(panel.webview.html.includes('<table>'));
 assert.ok(panel.webview.html.includes("default-src 'none'"));
 assert.deepEqual(state.commands,['workbench.action.moveEditorToNewWindow']);
});
test('clients without floating windows retain an independent documentation editor',async()=>{
 const state=await fixture(false);const panel=await state.open();assert.ok(panel.webview.html.includes('Encoder'));assert.equal(state.commands.length,0);
});
test('a stale or arbitrary documentation key cannot open a window',async()=>{
 const state=await fixture(true);assert.equal(await state.unknown(),undefined);assert.equal(state.commands.length,0);
});

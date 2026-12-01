const {test} = require('node:test');
const assert = require('node:assert/strict');
const {DocumentationIndex, entries} = require('../documentation-index');
const {HtmlDocumentationAdapter, MarkdownDocumentationAdapter} = require('../documentation-adapters');
const {modelSource} = require('../documentation-repository');
const source = `dsl metta
!! <h2>Architecture</h2><table><tr><th>Step</th></tr><tr><td>Encode</td></tr></table>
Concept Architecture
    !! <p>A section.</p>
    Concept Section
!! <p>A layer.</p>
Concept Layer as component
    !! <p>A dense layer.</p>
    sub Dense
        !! <p>Number of units.</p>
        def integer units
    sub Derived
`;
for (const [text, token, expected] of [
 ['dsl demo\nArchitecture network', 'Architecture', '<h2>Architecture'],
 ['dsl demo\nArchitecture network\n    Section encoder', 'Section', 'A section'],
 ['dsl demo\nDense(units=64) dense', 'Dense', 'A dense layer'],
 ['dsl demo\nDense(units=64) dense', 'units', 'Number of units'],
 ['dsl demo\nDerived layer', 'Derived', 'A layer']
]) test(`resolves docs for ${token}`, () => {
 const index = new DocumentationIndex([{uri:'definitions.tara',text:source}]);
 assert.ok(index.at(text, text.indexOf(token)+1)?.html.includes(expected));
});
test('documentation stays attached to the following declaration', () => {
 const index = entries(source); assert.equal(index.find(e=>e.name==='Layer').documentation, '<p>A layer.</p>');
 assert.equal(index.find(e=>e.name==='units').documentation, '<p>Number of units.</p>');
});
test('does not resolve words inside comments, documentation, or quoted values', () => {
 const index = new DocumentationIndex([{uri:'definitions.tara',text:source}]);
 for (const text of ['// Architecture', '!! Architecture', 'Item(title="Architecture") item']) assert.equal(index.at(text,text.indexOf('Architecture')+1),null);
});
test('does not select the first of ambiguous definitions', () => {
 const index = new DocumentationIndex([{uri:'a.tara',text:'!! A\nConcept Item'}, {uri:'b.tara',text:'!! B\nConcept Item'}]);
 assert.equal(index.at('Item example',1),null);
});
test('HTML adapter retains layout while removing active content and unsafe CSS', async () => {
 const html = await new HtmlDocumentationAdapter().render('<div style="display:flex;gap:12px;position:fixed;background:url(https://evil)"><b>Architecture</b><script>alert(1)</script><img src="https://example.com/diagram.svg" onerror="x()"><a href="javascript:alert(1)">bad</a></div>');
 assert.ok(html.includes('display:flex')); assert.ok(html.includes('gap:12px')); assert.ok(html.includes('https://example.com/diagram.svg'));
 for (const forbidden of ['script','onerror','javascript','position:fixed','background:url','alert(1)']) assert.ok(!html.includes(forbidden),html);
});
test('Markdown adapter preserves tables, images, links and code', async () => {
 const result = await new MarkdownDocumentationAdapter().render('<h2>Architecture</h2><table><tr><th>Step</th></tr><tr><td>Encode</td></tr></table><img src="https://example.com/a.png" alt="Diagram"><a href="https://example.com/guide">Guide</a><pre>Layer input\n  Dense output</pre>');
 for (const expected of ['## Architecture','| Step |','| Encode |','![Diagram]','[Guide]','Dense output']) assert.ok(result.includes(expected),result);
});
test('Markdown text cannot introduce a trusted command', async () => {
 const result = await new MarkdownDocumentationAdapter().render('<p>[run](command:evil)</p>');
 assert.ok(result.includes('\\[run\\]')); assert.ok(!result.includes('[run]('));
});
test('discovers the model source only from the Quassar Maven plugin', () => {
 const pom = '<project><properties><dsl.version>1.0</dsl.version></properties><plugin><groupId>io.quassar</groupId><artifactId>maven-plugin</artifactId><configuration><input-model>https://site.test/models/dsl/${dsl.version}?x=1&amp;y=2</input-model></configuration></plugin></project>';
 assert.equal(modelSource(pom,'/project'),'https://site.test/models/dsl/1.0?x=1&y=2');
 assert.equal(modelSource(pom.replace('io.quassar','unrelated'),'/project'),null);
});

test('properties inherit their documentation from the declared parent type', () => {
 const index = new DocumentationIndex([{uri:'definitions.tara',text:'Concept Base\n    !! Base units\n    def integer units\n    sub Derived\n'}]);
 assert.equal(index.at('Derived(units=64) item',10).html,'Base units');
});
test('local documentation overrides the published definition', () => {
 const index = new DocumentationIndex([{uri:'local',text:'!! Local\nConcept Item'}, {uri:'remote',text:'!! Remote\nConcept Item',external:true}]);
 assert.equal(index.at('Item example',1).html,'Local');
});

test('full HTML retains internal documentation anchors', async () => { const html=await new HtmlDocumentationAdapter().render('<h2 id="stages">Architecture</h2><a href="#stages">Back</a>'); assert.ok(html.includes('id="stages"')); assert.ok(html.includes('href="#stages"')); });

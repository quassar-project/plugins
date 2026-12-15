const { test, before } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { Registry } = require('vscode-textmate');
const oniguruma = require('vscode-oniguruma');

let registry;
before(async () => {
  const wasm = fs.readFileSync(require.resolve('vscode-oniguruma/release/onig.wasm'));
  await oniguruma.loadWASM(wasm.buffer.slice(wasm.byteOffset, wasm.byteOffset + wasm.byteLength));
  registry = new Registry({
    onigLib: Promise.resolve({ createOnigScanner: patterns => new oniguruma.OnigScanner(patterns), createOnigString: text => new oniguruma.OnigString(text) }),
    loadGrammar: async scope => JSON.parse(fs.readFileSync(path.join(__dirname, `../syntaxes/${scope === 'source.tara' ? 'tara' : 'itrules'}.tmLanguage.json`), 'utf8'))
  });
});

test('Itrules preserves body text and colors the original categories', async () => {
  const grammar = await registry.loadGrammar('source.itrules');
  let state;
  const scopes = (line) => {
    const result = grammar.tokenizeLine(line, state);
    state = result.ruleStack;
    return result.tokens.map(t => [line.slice(t.startIndex, t.endIndex), t.scopes.join(' ')]);
  };
  const header = scopes('rule type(Person) and not attribute(hidden)');
  assert.ok(header.some(([text, scope]) => text === 'rule' && scope.includes('keyword.control')));
  assert.ok(header.some(([text, scope]) => text === 'not' && scope.includes('keyword.operator')));
  const body = scopes('    public class $name+firstUpperCase { <<$children...[, ]>> $$ $<< $>> }');
  assert.ok(body.some(([text, scope]) => text.includes('public class') && !scope.includes('keyword')));
  assert.ok(body.some(([text, scope]) => text === '$name' && scope.includes('string.interpolated')));
  assert.ok(body.some(([text, scope]) => text === '+firstUpperCase' && scope.includes('entity.name.function')));
  assert.ok(body.some(([text, scope]) => text === '$$' && scope.includes('constant.character.escape')));
  assert.ok(!scopes('    ~rule literal').some(([, scope]) => scope.includes('keyword.control')));
});

test('Tara handles multiline comments and strings without any metamodel', async () => {
  const grammar = await registry.loadGrammar('source.tara');
  const first = grammar.tokenizeLine('/* dsl ignored');
  const second = grammar.tokenizeLine('still comment */', first.ruleStack);
  assert.ok(second.tokens[0].scopes.includes('comment.block.tara'));
  const third = grammar.tokenizeLine('def string title = "Hello" // comment', second.ruleStack);
  const scopes = third.tokens.flatMap(t => t.scopes);
  assert.ok(scopes.includes('keyword.control.tara'));
  assert.ok(scopes.includes('storage.type.tara'));
  assert.ok(scopes.includes('string.quoted.double.tara'));
});

test('Tara matches the shared IntelliJ highlighting corpus', async () => {
  const parity = require('./tara-parity');
  const actual = parity.spans(await registry.loadGrammar('source.tara'));
  if (process.env.UPDATE_TARA_SCOPES === '1') fs.writeFileSync(parity.expected, actual);
  assert.equal(actual, fs.readFileSync(parity.expected, 'utf8'));
});

for (const [label, line, expected] of [
  ['scope declaration', 'def Layer source within Architecture Pipeline', [['within', 'keyword.control.tara'], ['Architecture', 'entity.name.type.tara']]],
  ['interpolation', 'message = "Value ${amount}; ${count(components())}"', [['${', 'punctuation.section.interpolation.begin.tara'], ['}', 'punctuation.section.interpolation.end.tara'], ['amount', 'variable.other.property.tara']]],
  ['expression constants', 'message = "${true and not false}; ${42}"', [['true', 'constant.language.tara'], ['and', 'keyword.control.tara'], ['42', 'constant.numeric.tara']]],
  ['escaped interpolation', 'message = "literal $${amount}"', [['$${', 'constant.character.escape.tara']]],
  ['ordinary text', 'message = "within"', [['within', 'string.quoted.double.tara']]],
]) {
  test(`Tara highlights ${label}`, async () => {
    const grammar = await registry.loadGrammar('source.tara');
    const tokens = grammar.tokenizeLine(line).tokens;
    for (const [word, scope] of expected) {
      assert.ok(tokens.some(t => line.slice(t.startIndex, t.endIndex).includes(word) && t.scopes.includes(scope)), `${word}: expected ${scope}`);
    }
  });
}

test('Tara resets an unfinished message expression at the next line', async () => {
  const grammar = await registry.loadGrammar('source.tara');
  const broken = grammar.tokenizeLine('message = "bad ${count(');
  const recovered = grammar.tokenizeLine('def string title = "fine"', broken.ruleStack);
  assert.ok(recovered.tokens.some(t => t.scopes.includes('storage.type.tara')));
});


test('Tara treats use as an ordinary identifier', async () => {
  const grammar = await registry.loadGrammar('source.tara');
  const line = 'def boolean use = true';
  const index = line.indexOf('use');
  const token = grammar.tokenizeLine(line).tokens.find(t => t.startIndex <= index && t.endIndex > index);
  assert.ok(token);
  assert.ok(!token.scopes.some(scope => scope.startsWith('keyword.')));
});


test('object is not advertised as a property type', async () => {
  const grammar = await registry.loadGrammar('source.tara');
  const line = 'def object value';
  const result = grammar.tokenizeLine(line);
  const token = result.tokens.find(t => t.startIndex <= line.indexOf('object') && t.endIndex > line.indexOf('object'));
  assert.ok(token);
  assert.ok(token.scopes.every(scope => !scope.startsWith('storage.type')));
});


for (const [label, line, expected] of [
  ['lambda declaration', 'def lambda total = (amount, fee = 2) -> self.rate * amount + fee', [
    ['lambda','storage.type.tara'], ['total','variable.other.property.tara'],
    ['amount','variable.parameter.tara'], ['fee','variable.parameter.tara'],
    ['self','keyword.control.tara'], ['rate','variable.other.property.tara'],
    ['->','keyword.operator.tara'], ['*','keyword.operator.tara']]],
  ['function calls', 'forward = (x) -> sigmoid.forward(projection.forward(x)) + sin(pi)', [
    ['forward','entity.name.function.tara'], ['sin','entity.name.function.tara'], ['pi','variable.other.tara']]],
  ['symbolic operators', 'forward = (x, y) -> x × y @ self.weights : 2 + x! % 3 ^ 2', [
    ['×','keyword.operator.tara'], ['@','keyword.operator.tara'], [':','keyword.operator.tara'],
    ['!','keyword.operator.tara'], ['%','keyword.operator.tara'], ['^','keyword.operator.tara']]],
  ['comparisons and composition', 'valid = (x) -> !(x gt 0 && x let 10) || x := 2; () -> first :: second', [
    ['gt','keyword.operator.tara'], ['let','keyword.operator.tara'], ['&&','keyword.operator.tara'],
    [':=','keyword.operator.tara'], ['::','keyword.operator.tara'], [';','keyword.operator.tara']]],
  ['scientific numbers', 'epsilon = 1e-3 + 2.5E+4', [['1e-3','constant.numeric.tara'], ['2.5E+4','constant.numeric.tara']]],
]) {
  test(`Tara formula coloring: ${label}`, async () => {
    const grammar = await registry.loadGrammar('source.tara');
    const tokens = grammar.tokenizeLine(line).tokens;
    for (const [word, scope] of expected)
      assert.ok(tokens.some(t => line.slice(t.startIndex,t.endIndex) === word && t.scopes.includes(scope)), `${word}: expected ${scope}`);
  });
}

test('formula colors do not leak into strings, comments or the next declaration', async () => {
  const grammar = await registry.loadGrammar('source.tara');
  for (const line of ['// forward = (x) -> sin(x)', '!! def lambda f = self.value', 'label = "self.rate * sin(x)"']) {
    const tokens = grammar.tokenizeLine(line).tokens;
    assert.ok(!tokens.some(t => t.scopes.includes('entity.name.function.tara')));
  }
  const broken = grammar.tokenizeLine('forward = (x) -> sin(');
  const next = grammar.tokenizeLine('Concept Product', broken.ruleStack);
  assert.ok(next.tokens.some(t => t.scopes.includes('entity.name.type.tara')));
  assert.ok(!next.tokens.some(t => t.scopes.includes('variable.other.tara')));
});

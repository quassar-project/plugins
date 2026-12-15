const fs = require('node:fs');
const path = require('node:path');
const fixture = path.resolve(__dirname, '../../fixtures/highlighting/tara.tara');
const expected = fixture.replace('.tara', '.scopes.tsv');
const categories = {
  'keyword.operator.tara': 'OPERATOR', 'entity.name.function.tara': 'FUNCTION',
  'variable.parameter.tara': 'PARAMETER', 'variable.other.property.tara': 'PROPERTY',
  'variable.other.tara': 'VARIABLE', 'keyword.control.tara': 'KEYWORD', 'storage.type.tara': 'STORAGE_TYPE',
  'constant.language.tara': 'CONSTANT', 'constant.numeric.tara': 'NUMBER',
  'punctuation.section.interpolation.begin.tara': 'INTERPOLATION',
  'punctuation.section.interpolation.end.tara': 'INTERPOLATION',
  'entity.name.type.tara': 'TYPE', 'constant.character.escape.tara': 'CHARACTER_ESCAPE'
};
function spans(grammar) {
  let state, offset = 0;
  const result = [];
  for (const line of fs.readFileSync(fixture, 'utf8').split('\n')) {
    const tokens = grammar.tokenizeLine(line, state);
    state = tokens.ruleStack;
    for (const token of tokens.tokens) {
      const end = Math.min(line.length, token.endIndex);
      if (end <= token.startIndex) continue;
      const scope = token.scopes.at(-1);
      const kind = categories[scope] || (scope.startsWith('comment.') ? 'COMMENT' : scope.startsWith('string.') ? 'STRING' : 'TEXT');
      result.push(`${offset + token.startIndex}\t${offset + end}\t${kind}`);
    }
    offset += line.length + 1;
  }
  return result.join('\n') + '\n';
}
module.exports = { fixture, expected, spans };

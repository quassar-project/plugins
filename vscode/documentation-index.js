const NAME = '[\\p{L}_][\\p{L}\\p{N}_-]*';
const declaration = new RegExp(`^(\\s*)(Concept|MetaConcept|sub|facet)(?::(?:\\{[^}]*\\}|[\\p{L}\\p{N}_.-]+))*\\s*(?:\\([^)]*\\)\\s*)?(${NAME})\\b(.*)$`, 'u');
const property = new RegExp(`^\\s*def\\s+[\\p{L}\\p{N}_.-]+(?:\\[[^\\]]*\\])?(?::(?:\\{[^}]*\\}|[\\p{L}\\p{N}_.-]+))?\\s+(${NAME})\\b`, 'u');
const word = /[\p{L}\p{N}_.-]/u;
function mask(text) {
  return text.replace(/^\s*!![^\r\n]*/gm, s => s.replace(/[^\r\n]/g, ' '))
    .replace(/\/\*[\s\S]*?(?:\*\/|$)|\/\/[^\r\n]*|"""[\s\S]*?(?:"""|$)|"(?:\\.|[^"\\\r\n])*"|'(?:\\.|[^'\\\r\n])*'/g, s => s.replace(/[^\r\n]/g, ' '));
}
function entries(text, source = '') {
  const lines = text.split(/\r?\n/), masked = mask(text).split(/\r?\n/);
  const result = [], stack = [];
  let pending = [];
  for (let i = 0; i < lines.length; i++) {
    if (/^\s*!!/.test(lines[i])) { pending.push(lines[i].replace(/^\s*!!\s?/, '').trim()); continue; }
    const line = masked[i], indent = line.match(/^\s*/)[0].replace(/\t/g, '    ').length;
    if (!line.trim()) { pending = []; continue; }
    while (stack.length && stack.at(-1).indent >= indent) stack.pop();
    const parent = stack.at(-1);
    let match = declaration.exec(line), entry;
    if (match) {
      const kind = match[2], name = match[3];
      const owner = kind === 'sub' ? parent?.owner || '' : parent?.qualifiedName || '';
      entry = {kind, name, owner, qualifiedName: [owner, name].filter(Boolean).join('.'),
        parent: match[4].match(/\bextends\s+([\p{L}\p{N}_.-]+)/u)?.[1] || (kind === 'sub' ? parent?.qualifiedName : null),
        documentation: pending.join('\n'), source, line: i, indent};
      stack.push(entry);
    } else if ((match = property.exec(line)) && parent) {
      entry = {kind: 'property', name: match[1], owner: parent.qualifiedName,
        qualifiedName: parent.qualifiedName + '.' + match[1], documentation: pending.join('\n'), source, line: i};
    }
    if (entry) result.push(entry);
    pending = [];
  }
  return result;
}
function unique(items) {
  const map = new Map(items.map(item => [item.source + ':' + item.line + ':' + item.qualifiedName, item]));
  return [...map.values()];
}
class DocumentationIndex {
  constructor(sources) {
    const local = sources.filter(source => !source.external).flatMap(source => entries(source.text, source.uri));
    const names = new Set(local.map(entry => entry.qualifiedName));
    const external = sources.filter(source => source.external).flatMap(source => entries(source.text, source.uri)).filter(entry => !names.has(entry.qualifiedName));
    this.entries = unique([...local, ...external]);
  }
  declaration(name, kind = 'type') {
    const exact = this.entries.filter(e => (kind === 'property') === (e.kind === 'property') && e.qualifiedName === name);
    if (exact.length === 1) return exact[0];
    if (exact.length > 1) return null;
    const short = this.entries.filter(e => (kind === 'property') === (e.kind === 'property') && e.name === name);
    return short.length === 1 ? short[0] : null;
  }
  documented(entry, seen = new Set()) {
    if (!entry || seen.has(entry.qualifiedName)) return null;
    seen.add(entry.qualifiedName);
    if (entry.documentation) return entry;
    if (entry.kind === 'property') {
      const owner = this.declaration(entry.owner);
      if (!owner?.parent) return null;
      return this.documented(this.declaration(owner.parent + '.' + entry.name, 'property'), seen);
    }
    return this.documented(this.declaration(entry.parent), seen);
  }
  property(ownerName, name, seen = new Set()) {
    if (!ownerName || seen.has(ownerName)) return null;
    seen.add(ownerName);
    const direct = this.declaration(ownerName + '.' + name, 'property');
    if (direct) return direct;
    const owner = this.declaration(ownerName);
    return owner?.parent ? this.property(owner.parent, name, seen) : null;
  }
  at(text, offset) {
    const masked = mask(text);
    if (offset < 0 || offset >= text.length || !word.test(masked[offset])) return null;
    let start = offset, end = offset;
    while (start > 0 && word.test(masked[start - 1])) start--;
    while (end < masked.length && word.test(masked[end])) end++;
    const name = text.slice(start, end);
    const before = masked.slice(0, start).split(/\r?\n/), line = before.length - 1;
    const own = entries(text).find(e => e.line === line && e.name === name);
    let match = own?.documentation ? own : null;
    const contexts = [];
    const stack = [];
    const typePattern = new RegExp(`^(\\s*)(${NAME}(?:\\.${NAME})*)(?:\\s|\\(|$)`, 'u');
    for (const textLine of masked.slice(0, end).split(/\r?\n/)) {
      const m = typePattern.exec(textLine);
      if (!m || /^(dsl|use|has|def|constraint|message)$/.test(m[2])) continue;
      const indent = m[1].replace(/\t/g, '    ').length;
      while (stack.length && stack.at(-1).indent >= indent) stack.pop();
      const facets = textLine.split(/\bis\s+/)[1]?.match(new RegExp(NAME, 'gu')) || [];
      stack.push({type: m[2], indent, facets});
    }
    for (const frame of stack.toReversed()) contexts.push(...frame.facets, frame.type);
    if (!match) for (const context of contexts) {
      const property = this.property(context, name);
      if (property) { match = this.documented(property); break; }
      const candidates = this.entries.filter(e => e.kind !== 'property' && e.name === name && (e.owner === context || e.qualifiedName === context));
      if (candidates.length === 1) { match = this.documented(candidates[0]); break; }
    }
    if (!match) match = this.documented(this.declaration(name));
    if (!match) return null;
    return {title: name, html: match.documentation, start, end};
  }
}
module.exports = {DocumentationIndex, entries, mask};

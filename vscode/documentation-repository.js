const fs = require('node:fs/promises');
const path = require('node:path');
const crypto = require('node:crypto');
const {inflateRawSync} = require('node:zlib');
const {DocumentationIndex} = require('./documentation-index');
const LIMIT = 24 * 1024 * 1024;
function unzip(buffer) {
  if (buffer.length > LIMIT) throw new Error('Documentation archive is too large');
  const sources = [];
  let manifest, total = 0;
  let end = buffer.length - 22;
  while (end >= Math.max(0, buffer.length - 65557) && buffer.readUInt32LE(end) !== 0x06054b50) end--;
  if (end < 0 || buffer.readUInt32LE(end) !== 0x06054b50) throw new Error('Invalid documentation ZIP');
  let position = buffer.readUInt32LE(end + 16);
  const count = buffer.readUInt16LE(end + 10);
  if (count > 2000) throw new Error('Too many documentation files');
  for (let i = 0; i < count; i++) {
    if (buffer.readUInt32LE(position) !== 0x02014b50) throw new Error('Invalid ZIP directory');
    const method = buffer.readUInt16LE(position + 10), compressed = buffer.readUInt32LE(position + 20), size = buffer.readUInt32LE(position + 24);
    const nameSize = buffer.readUInt16LE(position + 28), extra = buffer.readUInt16LE(position + 30), comment = buffer.readUInt16LE(position + 32);
    const name = buffer.toString('utf8', position + 46, position + 46 + nameSize);
    const local = buffer.readUInt32LE(position + 42);
    position += 46 + nameSize + extra + comment;
    if (!name.endsWith('.tara') && name !== 'manifest.json') continue;
    total += size;
    if (total > LIMIT || size > 2 * 1024 * 1024) throw new Error('Documentation content is too large');
    if (buffer.readUInt32LE(local) !== 0x04034b50) throw new Error('Invalid ZIP entry');
    const start = local + 30 + buffer.readUInt16LE(local + 26) + buffer.readUInt16LE(local + 28);
    const data = buffer.subarray(start, start + compressed);
    const text = (method === 0 ? data : method === 8 ? inflateRawSync(data, {maxOutputLength: size || 1}) : Buffer.alloc(0)).toString('utf8');
    if (name.endsWith('.tara')) sources.push({uri: name, text});
    else manifest = JSON.parse(text);
  }
  return {sources, manifest};
}
function modelSource(pom, directory) {
  pom = pom.replace(/<!--[\s\S]*?-->/g, '');
  const properties = {basedir: directory, 'project.basedir': directory};
  const decode = text => text.replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').trim();
  for (const section of pom.matchAll(/<properties\b[^>]*>([\s\S]*?)<\/properties>/g))
    for (const m of section[1].matchAll(/<([\w.-]+)>([^<]*)<\/\1>/g)) properties[m[1]] = decode(m[2]);
  const urls = [];
  for (const plugin of pom.replace(/<!--[\s\S]*?-->/g, '').matchAll(/<plugin\b[^>]*>([\s\S]*?)<\/plugin>/g)) {
    if (!/<groupId>\s*io\.quassar\s*<\/groupId>/.test(plugin[1]) || !/<artifactId>\s*maven-plugin\s*<\/artifactId>/.test(plugin[1])) continue;
    const match = /<input-model>([\s\S]*?)<\/input-model>/.exec(plugin[1]) || /<input\b[^>]*>[\s\S]*?<model>([\s\S]*?)<\/model>/.exec(plugin[1]);
    if (!match) continue;
    let value = decode(match[1]);
    for (let i = 0; i < 10; i++) value = value.replace(/\$\{([^}]+)\}/g, (all, key) => properties[key] ?? all);
    if (!value.includes('${')) urls.push(value);
  }
  return [...new Set(urls)].length === 1 ? urls[0] : null;
}
class DocumentationRepository {
  constructor(vscode, storage) { this.vscode = vscode; this.storage = storage; this.cache = new Map(); }
  async remote(url) {
    if (/^https?:/.test(url) && !this.vscode.workspace.isTrusted) return [];
    const existing = this.cache.get(url);
    if (!url.startsWith('file:') && existing && Date.now() - existing.time < 300000) return existing.promise;
    const promise = (async () => {
      const target = new URL(url);
      if (!['https:', 'http:', 'file:'].includes(target.protocol)) return [];
      if (target.protocol === 'file:') {
        const uri = this.vscode.Uri.parse(url);
        const stat = await this.vscode.workspace.fs.stat(uri);
        if (stat.type === 2) {
          const sources = [], pending = [uri];
          for (let visited = 0; pending.length && visited < 1000; visited++) {
            const folder = pending.pop();
            for (const [name, type] of await this.vscode.workspace.fs.readDirectory(folder)) {
              if (['.git', 'node_modules', 'target', 'out', 'build', '.idea'].includes(name)) continue;
              const child = this.vscode.Uri.joinPath(folder, name);
              if (type === 2) pending.push(child);
              else if (type === 1 && name.endsWith('.tara')) sources.push({uri:child.toString(), text:Buffer.from(await this.vscode.workspace.fs.readFile(child)).toString('utf8')});
              if (sources.length >= 1000) return sources;
            }
          }
          return sources;
        }
        if (stat.size > LIMIT) return [];
        const buffer = Buffer.from(await this.vscode.workspace.fs.readFile(uri));
        if (/\.tara$/i.test(target.pathname)) return [{uri: url, text: buffer.toString('utf8')}];
        return unzip(buffer).sources;
      }
      if (!this.vscode.workspace.isTrusted) return [];
      const key = crypto.createHash('sha256').update(url).digest('hex') + '.json';
      const cacheFile = path.join(this.storage, key);
      try {
        const stored = JSON.parse(await fs.readFile(cacheFile, 'utf8'));
        if (Date.now() - stored.time < 300000) return stored.sources;
      } catch {}
      const response = await fetch(url, {signal: AbortSignal.timeout(10000)});
      if (!response.ok) throw new Error('Could not load DSL documentation');
      let total = 0; const chunks = [];
      for await (const chunk of response.body) { total += chunk.length; if (total > LIMIT) throw new Error('Documentation archive too large'); chunks.push(chunk); }
      const sources = unzip(Buffer.concat(chunks)).sources;
      await fs.mkdir(this.storage, {recursive: true});
      await fs.writeFile(cacheFile, JSON.stringify({time: Date.now(), sources}));
      return sources;
    })().catch(() => []);
    this.cache.set(url, {time: Date.now(), promise});
    return promise;
  }
  async index(document) {
    const vscode = this.vscode;
    const folder = vscode.workspace.getWorkspaceFolder(document.uri);
    if (!folder) return new DocumentationIndex([{uri: document.uri.toString(), text: document.getText()}]);
    let directory = path.dirname(document.uri.fsPath), root = folder.uri.fsPath, pom;
    while (directory.startsWith(root)) {
      const uri = vscode.Uri.file(path.join(directory, 'pom.xml'));
      try { pom = Buffer.from(await vscode.workspace.fs.readFile(uri)).toString('utf8'); root = directory; break; } catch {}
      if (directory === path.dirname(directory)) break;
      directory = path.dirname(directory);
    }
    const files = await vscode.workspace.findFiles(new vscode.RelativePattern(vscode.Uri.file(root), '**/*.tara'), '**/{.git,node_modules,target,out,build,.idea}/**', 1000);
    const sources = await Promise.all(files.map(async uri => {
      try { const file = await vscode.workspace.openTextDocument(uri); return {uri: uri.toString(), text: file.getText()}; } catch { return null; }
    }));
    const url = pom && modelSource(pom, root);
    if (url) sources.push(...(await this.remote(url)).map(source => ({...source, external:true})));
    return new DocumentationIndex(sources.filter(Boolean));
  }
}
module.exports = {DocumentationRepository, modelSource, unzip};

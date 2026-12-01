const vscode = require('vscode');
const {DocumentationRepository} = require('./documentation-repository');
const {HtmlDocumentationAdapter, MarkdownDocumentationAdapter, escapeText} = require('./documentation-adapters');
function activate(context) {
  const repository = new DocumentationRepository(vscode, context.globalStorageUri.fsPath);
  const markdown = new MarkdownDocumentationAdapter(), html = new HtmlDocumentationAdapter();
  const documents = new Map();
  context.subscriptions.push(vscode.languages.registerHoverProvider('quassar-tara', {
    async provideHover(document, position, token) {
      const index = await repository.index(document);
      if (token.isCancellationRequested) return null;
      const content = index.at(document.getText(), document.offsetAt(position));
      if (!content) return null;
      const key = document.uri.toString() + ':' + content.start;
      documents.set(key, content);
      if (documents.size > 200) documents.delete(documents.keys().next().value);
      const body = new vscode.MarkdownString('**' + content.title.replace(/\*/g, '\\*') + '**\n\n' + await markdown.render(content.html));
      body.isTrusted = false;
      const link = new vscode.MarkdownString(`[Open in new window](command:quassar.documentation.show?${encodeURIComponent(JSON.stringify([key]))})`);
      link.isTrusted = {enabledCommands: ['quassar.documentation.show']};
      return new vscode.Hover([body, link], new vscode.Range(document.positionAt(content.start), document.positionAt(content.end)));
    }
  }));
  context.subscriptions.push(vscode.commands.registerCommand('quassar.documentation.show', async key => {
    const content = documents.get(key);
    if (!content) return;
    const safe = await html.render(content.html);
    const commands = await vscode.commands.getCommands(true);
    const panel = vscode.window.createWebviewPanel('quassar.documentation', content.title, vscode.ViewColumn.Active, {enableScripts: false, localResourceRoots: []});
    panel.webview.html = `<!doctype html><html><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: http:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none';"><title>${escapeText(content.title)}</title><style>body{font-family:var(--vscode-font-family);font-size:var(--vscode-font-size);color:var(--vscode-editor-foreground);background:var(--vscode-editor-background);padding:20px;line-height:1.5}img{max-width:100%;height:auto}table{border-collapse:collapse}td,th{padding:8px;border:1px solid var(--vscode-panel-border)}pre{overflow:auto}a{color:var(--vscode-textLink-foreground)}</style></head><body>${safe}</body></html>`;
    if (panel.active && commands.includes('workbench.action.moveEditorToNewWindow')) {
      try { await vscode.commands.executeCommand('workbench.action.moveEditorToNewWindow'); } catch { /* Older clients keep the independent documentation editor. */ }
    }
  }));
}
module.exports = {activate};

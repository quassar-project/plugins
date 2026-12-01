const TAGS = new Set('h1 h2 h3 h4 h5 h6 p div section span details summary br hr b strong i em u ul ol li table thead tbody tr th td pre code a img blockquote'.split(' '));
const BLOCKED = new Set('script style iframe object embed form input button svg math meta base link'.split(' '));
const STYLES = new Set('color background-color font-size font-weight font-family text-align border border-collapse border-radius padding margin width max-width height display gap align-items justify-content flex-direction flex-wrap grid-template-columns'.split(' '));
function url(value) { if (/^#[^\s<>]*$/.test(value)) return value; try { const uri = new URL(value); return ['https:', 'http:', 'mailto:'].includes(uri.protocol) ? uri.href : null; } catch { return null; } }
const escapeText = text => text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const markdownText = text => text.replace(/[\\`*_[\]<>]/g, value => '\\' + value);
async function clean(source) {
  const {parseFragment, serialize} = await import('parse5');
  const root = parseFragment(source);
  function visit(parent) {
    parent.childNodes = (parent.childNodes || []).flatMap(node => {
      if (node.nodeName === '#text') return [node];
      if (!node.tagName || BLOCKED.has(node.tagName)) return [];
      visit(node);
      if (!TAGS.has(node.tagName)) return node.childNodes;
      node.attrs = node.attrs.filter(attribute => {
        if (['href', 'src'].includes(attribute.name)) { const safe = url(attribute.value); if (safe) attribute.value = safe; return !!safe; }
        if (attribute.name === 'style') {
          attribute.value = attribute.value.split(';').filter(part => {
            const index = part.indexOf(':');
            return index > 0 && STYLES.has(part.slice(0, index).trim().toLowerCase()) && /^[-#(),.%\w\s]+$/.test(part.slice(index + 1)) && !/url|expression|import|javascript/i.test(part);
          }).join(';');
          return !!attribute.value;
        }
        return ['alt', 'title', 'id', 'name', 'colspan', 'rowspan', 'width', 'height'].includes(attribute.name);
      });
      return [node];
    });
  }
  visit(root);
  return {root, html: serialize(root)};
}
const attr = (node, name) => node.attrs?.find(attribute => attribute.name === name)?.value;
function markdown(node) {
  if (node.nodeName === '#text') return markdownText(node.value);
  const children = () => (node.childNodes || []).map(markdown).join('');
  const text = children();
  switch (node.tagName) {
    case 'h1': case 'h2': case 'h3': case 'h4': case 'h5': case 'h6': return `\n\n${'#'.repeat(Number(node.tagName[1]))} ${text.trim()}\n\n`;
    case 'p': case 'div': case 'section': case 'details': return `\n\n${text.trim()}\n\n`;
    case 'strong': case 'b': return `**${text}**`;
    case 'em': case 'i': return `*${text}*`;
    case 'br': return '\n'; case 'hr': return '\n\n---\n\n';
    case 'li': return '\n- ' + text.trim();
    case 'ul': case 'ol': return '\n' + text + '\n';
    case 'pre': { const raw = plain(node); let fence = '```'; while (raw.includes(fence)) fence += '`'; return `\n\n${fence}\n${raw}\n${fence}\n\n`; }
    case 'code': return '`' + plain(node).replace(/`/g, '\\`') + '`';
    case 'a': return attr(node, 'href') ? `[${text}](<${attr(node, 'href').replace(/>/g, '%3E')}>)` : text;
    case 'img': return attr(node, 'src') ? `![${markdownText(attr(node, 'alt') || '')}](<${attr(node, 'src').replace(/>/g, '%3E')}>)` : markdownText(attr(node, 'alt') || '');
    case 'table': {
      const rows = [];
      const collect = n => { if (n.tagName === 'tr') rows.push(n); else (n.childNodes || []).forEach(collect); }; collect(node);
      return '\n\n' + rows.map((row, i) => { const cells = row.childNodes.filter(n => n.tagName === 'td' || n.tagName === 'th'); return '| ' + cells.map(n => markdown(n).trim().replace(/\|/g, '\\|').replace(/\n/g, ' ')).join(' | ') + ' |\n' + (i ? '' : '| ' + cells.map(() => '---').join(' | ') + ' |\n'); }).join('') + '\n';
    }
    default: return text;
  }
}
function plain(node) { return node.nodeName === '#text' ? node.value : (node.childNodes || []).map(plain).join(''); }
/** Adapter contract: render(source) -> a client-specific representation, preserving source separately. */
class HtmlDocumentationAdapter { async render(source) { return (await clean(source)).html; } }
class MarkdownDocumentationAdapter { async render(source) { return markdown((await clean(source)).root).trim().replace(/\n{3,}/g, '\n\n'); } }
module.exports = {HtmlDocumentationAdapter, MarkdownDocumentationAdapter, escapeText};

package io.quassar.ide.documentation;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import java.util.Set;

public final class DocumentationAdapters {
    private DocumentationAdapters() {}
    public static final DocumentationAdapter HTML = source -> clean(source).html();
    public static final DocumentationAdapter MARKDOWN = source -> markdown(clean(source)).strip().replaceAll("\\n{3,}", "\n\n");
    private static final Set<String> STYLES = Set.of("color", "background-color", "font-size", "font-weight", "font-family",
            "text-align", "border", "border-collapse", "border-radius", "padding", "margin", "width", "max-width",
            "height", "display", "gap", "align-items", "justify-content", "flex-direction", "flex-wrap", "grid-template-columns");

    private static Element clean(String source) {
        var document = Jsoup.parseBodyFragment(source == null ? "" : source);
        document.select("script,style,iframe,object,embed,form,input,button,svg,math").remove();
        var allowed = Safelist.relaxed().addTags("h1", "h2", "h3", "h4", "h5", "h6", "section", "details", "summary", "hr")
                .addAttributes(":all", "style", "id").addAttributes("a", "name").addProtocols("a", "href", "#").addAttributes("img", "width", "height");
        var body = new Cleaner(allowed).clean(document).body();
        body.ownerDocument().outputSettings().prettyPrint(false);
        for (var element : body.getAllElements()) if (element.hasAttr("style")) {
            StringBuilder style = new StringBuilder();
            for (String declaration : element.attr("style").split(";")) {
                String[] pair = declaration.split(":", 2);
                if (pair.length != 2 || !STYLES.contains(pair[0].strip().toLowerCase())) continue;
                String value = pair[1].strip();
                if (!value.matches("[-#(),.%\\w\\s]+") || value.toLowerCase().matches(".*(?:url|expression|import|javascript).*")) continue;
                style.append(pair[0].strip()).append(':').append(value).append(';');
            }
            element.attr("style", style.toString());
        }
        return body;
    }

    private static String children(Element element) {
        StringBuilder text = new StringBuilder();
        for (Node node : element.childNodes()) text.append(markdown(node));
        return text.toString();
    }
    private static String markdown(Node node) {
        if (node instanceof TextNode text) return text.getWholeText().replace("\\", "\\\\").replace("<", "&lt;").replace(">", "&gt;");
        if (!(node instanceof Element element)) return "";
        String tag = element.normalName();
        String content = children(element);
        return switch (tag) {
            case "h1", "h2", "h3", "h4", "h5", "h6" -> "\n\n" + "#".repeat(tag.charAt(1) - '0') + " " + content.strip() + "\n\n";
            case "p", "div", "section", "details", "blockquote" -> "\n\n" + content.strip() + "\n\n";
            case "br" -> "\n";
            case "hr" -> "\n\n---\n\n";
            case "strong", "b" -> "**" + content + "**";
            case "em", "i" -> "*" + content + "*";
            case "li" -> "\n- " + content.strip();
            case "ul", "ol" -> "\n" + content + "\n";
            case "pre" -> {
                String code = element.wholeText();
                String fence = "```";
                while (code.contains(fence)) fence += "`";
                yield "\n\n" + fence + "\n" + code.strip() + "\n" + fence + "\n\n";
            }
            case "code" -> "`" + element.text().replace("`", "\\`") + "`";
            case "a" -> element.hasAttr("href") ? "[" + content.replace("]", "\\]") + "](<" + element.attr("href").replace(">", "%3E") + ">)" : content;
            case "img" -> element.hasAttr("src") ? "![" + element.attr("alt").replace("]", "\\]") + "](<" + element.attr("src").replace(">", "%3E") + ">)" : element.attr("alt");
            case "table" -> table(element);
            default -> content;
        };
    }
    private static String table(Element table) {
        StringBuilder result = new StringBuilder("\n\n");
        int rowIndex = 0;
        for (Element row : table.select("tr")) {
            var cells = row.children().stream().filter(cell -> cell.normalName().matches("th|td")).toList();
            if (cells.isEmpty()) continue;
            result.append("| ").append(String.join(" | ", cells.stream().map(cell -> children(cell).strip().replace("|", "\\|").replace("\n", " ")).toList())).append(" |\n");
            if (rowIndex++ == 0) result.append("| ").append("--- | ".repeat(cells.size())).append('\n');
        }
        return result.append('\n').toString();
    }
}

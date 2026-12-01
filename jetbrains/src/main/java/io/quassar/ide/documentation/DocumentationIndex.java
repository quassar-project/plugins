package io.quassar.ide.documentation;

import java.util.*;
import java.util.regex.Pattern;

/** A documentation index, not a validator or a replacement for the language server. */
public final class DocumentationIndex {
    private static final String NAME = "[\\p{L}_][\\p{L}\\p{N}_-]*";
    private static final Pattern DECLARATION = Pattern.compile("^(\\s*)(Concept|MetaConcept|sub|facet)(?::(?:\\{[^}]*\\}|[\\p{L}\\p{N}_.-]+))*\\s*(?:\\([^)]*\\)\\s*)?(" + NAME + ")\\b(.*)$");
    private static final Pattern PROPERTY = Pattern.compile("^\\s*def\\s+[\\p{L}\\p{N}_.-]+(?:\\[[^\\]]*\\])?(?::(?:\\{[^}]*\\}|[\\p{L}\\p{N}_.-]+))?\\s+(" + NAME + ")\\b");
    private static final Pattern LITERALS = Pattern.compile("/\\*[\\s\\S]*?(?:\\*/|$)|//[^\\r\\n]*|\"\"\"[\\s\\S]*?(?:\"\"\"|$)|\"(?:\\\\.|[^\"\\\\\\r\\n])*\"|'(?:\\\\.|[^'\\\\\\r\\n])*'");
    public record Entry(String kind, String name, String owner, String qualifiedName, String parent, String documentation, String source, int line, int indent) {}
    public record Content(String title, String html, int start, int end) {}
    private final List<Entry> entries;
    public DocumentationIndex(Map<String, String> sources) {
        entries = sources.entrySet().stream().flatMap(e -> parse(e.getValue(), e.getKey()).stream()).toList();
    }
    public DocumentationIndex(Map<String, String> local, Map<String, String> external) {
        List<Entry> sources = new ArrayList<>(local.entrySet().stream().flatMap(e -> parse(e.getValue(), e.getKey()).stream()).toList());
        Set<String> names = new HashSet<>();
        sources.forEach(e -> names.add(e.qualifiedName));
        external.forEach((uri, text) -> parse(text, uri).stream().filter(e -> !names.contains(e.qualifiedName)).forEach(sources::add));
        entries = List.copyOf(sources);
    }
    private static String blanks(String text) { return text.replaceAll("[^\\r\\n]", " "); }
    public static String mask(String text) {
        String docs = Pattern.compile("(?m)^\\s*!![^\\r\\n]*").matcher(text).replaceAll(m -> blanks(m.group()));
        return LITERALS.matcher(docs).replaceAll(m -> blanks(m.group()));
    }
    public static List<Entry> parse(String text, String source) {
        String[] lines = text.split("\\r?\\n", -1), masked = mask(text).split("\\r?\\n", -1);
        List<Entry> result = new ArrayList<>(), stack = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].stripLeading().startsWith("!!")) { pending.add(lines[i].stripLeading().substring(2).strip()); continue; }
            String line = masked[i];
            if (line.isBlank()) { pending.clear(); continue; }
            int indent = line.substring(0, line.length() - line.stripLeading().length()).replace("\t", "    ").length();
            while (!stack.isEmpty() && stack.getLast().indent >= indent) stack.removeLast();
            Entry parent = stack.isEmpty() ? null : stack.getLast();
            var declaration = DECLARATION.matcher(line);
            Entry entry = null;
            if (declaration.matches()) {
                String kind = declaration.group(2), name = declaration.group(3);
                String owner = parent == null ? "" : kind.equals("sub") ? parent.owner : parent.qualifiedName;
                var extendsMatch = Pattern.compile("\\bextends\\s+([\\p{L}\\p{N}_.-]+)").matcher(declaration.group(4));
                String inherited = extendsMatch.find() ? extendsMatch.group(1) : kind.equals("sub") && parent != null ? parent.qualifiedName : null;
                entry = new Entry(kind, name, owner, owner.isEmpty() ? name : owner + "." + name, inherited, String.join("\n", pending), source, i, indent);
                stack.add(entry);
            } else {
                var property = PROPERTY.matcher(line);
                if (parent != null && property.find()) entry = new Entry("property", property.group(1), parent.qualifiedName,
                        parent.qualifiedName + "." + property.group(1), null, String.join("\n", pending), source, i, indent);
            }
            if (entry != null) result.add(entry);
            pending.clear();
        }
        return result;
    }
    private Entry declaration(String name, boolean property) {
        if (name == null) return null;
        var exact = entries.stream().filter(e -> e.kind.equals("property") == property && e.qualifiedName.equals(name)).toList();
        if (!exact.isEmpty()) return exact.size() == 1 ? exact.getFirst() : null;
        var shortNames = entries.stream().filter(e -> e.kind.equals("property") == property && e.name.equals(name)).toList();
        return shortNames.size() == 1 ? shortNames.getFirst() : null;
    }
    private Entry documented(Entry entry, Set<String> visited) {
        if (entry == null || !visited.add(entry.qualifiedName)) return null;
        if (!entry.documentation.isBlank()) return entry;
        if (entry.kind.equals("property")) {
            Entry owner = declaration(entry.owner, false);
            return owner == null || owner.parent == null ? null : documented(declaration(owner.parent + "." + entry.name, true), visited);
        }
        return documented(declaration(entry.parent, false), visited);
    }
    private Entry documented(Entry entry) { return documented(entry, new HashSet<>()); }
    private Entry property(String ownerName, String name, Set<String> visited) {
        if (ownerName == null || !visited.add(ownerName)) return null;
        Entry direct = declaration(ownerName + "." + name, true);
        if (direct != null) return direct;
        Entry owner = declaration(ownerName, false);
        return owner == null ? null : property(owner.parent, name, visited);
    }
    private static boolean word(char value) { return Character.isLetterOrDigit(value) || "_.-".indexOf(value) >= 0; }
    public Content at(String text, int offset) {
        String masked = mask(text);
        if (offset < 0 || offset >= text.length() || !word(masked.charAt(offset))) return null;
        int start = offset, end = offset;
        while (start > 0 && word(masked.charAt(start - 1))) start--;
        while (end < text.length() && word(masked.charAt(end))) end++;
        String name = text.substring(start, end);
        int line = (int) text.substring(0, start).chars().filter(c -> c == '\n').count();
        Entry match = parse(text, "").stream().filter(e -> e.line == line && e.name.equals(name) && !e.documentation.isBlank()).findFirst().orElse(null);
        var pattern = Pattern.compile("^(\\s*)(" + NAME + "(?:\\." + NAME + ")*)(?:\\s|\\(|$)");
        List<String[]> stack = new ArrayList<>();
        for (String current : masked.substring(0, end).split("\\r?\\n")) {
            var m = pattern.matcher(current);
            if (!m.find() || Set.of("dsl", "use", "has", "def", "constraint", "message").contains(m.group(2))) continue;
            int indent = m.group(1).replace("\t", "    ").length();
            while (!stack.isEmpty() && Integer.parseInt(stack.getLast()[0]) >= indent) stack.removeLast();
            stack.add(new String[]{String.valueOf(indent), m.group(2), current});
        }
        for (int i = stack.size() - 1; match == null && i >= 0; i--) {
            List<String> contexts = new ArrayList<>();
            String[] parts = stack.get(i)[2].split("\\bis\\s+", 2);
            if (parts.length > 1) { var facets = Pattern.compile(NAME).matcher(parts[1]); while (facets.find()) contexts.add(facets.group()); }
            contexts.add(stack.get(i)[1]);
            for (String context : contexts) {
                Entry property = property(context, name, new HashSet<>());
                if (property != null) { match = documented(property); break; }
                var candidates = entries.stream().filter(e -> !e.kind.equals("property") && e.name.equals(name) && (e.owner.equals(context) || e.qualifiedName.equals(context))).toList();
                if (candidates.size() == 1) { match = documented(candidates.getFirst()); break; }
            }
        }
        if (match == null) match = documented(declaration(name, false));
        return match == null ? null : new Content(name, match.documentation, start, end);
    }
}

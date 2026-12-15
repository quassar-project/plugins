package io.quassar.ide;

import java.util.regex.Pattern;

/** A lexical highlighter only. Template body text is deliberately left untouched. */
public final class SimpleTokens {
    public enum Kind { TEXT, KEYWORD, STRING, FORMATTER, COMMENT, NUMBER, TYPE, STORAGE_TYPE, CONSTANT, CHARACTER_ESCAPE, INTERPOLATION, OPERATOR, FUNCTION, PROPERTY, VARIABLE, PARAMETER }
    public record Token(int end, int state, Kind kind) {}
    private static final String NAME = "[\\p{L}_][\\p{L}\\p{N}_-]*";
    private static final Pattern RULE = Pattern.compile("(?m)^rule\\b");
    private static final Pattern LOGIC = Pattern.compile("\\b(?:and|or|not)\\b");
    private static final Pattern ESCAPE = Pattern.compile("\\$(?:\\$|<<|>>|~)");
    private static final Pattern MARK = Pattern.compile("\\$(?:<[^>\\r\\n]+>)?" + NAME);
    private static final Pattern FORMAT = Pattern.compile("\\+" + NAME);
    private static final Pattern KEYWORD = Pattern.compile("\\b(?:dsl|def|sub|facet|has|as|is|with|within|constraint|and|or|not|in|like|matches|into|extends|concept|abstract|component|terminal)\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern STORAGE_TYPE = Pattern.compile("\\b(?:string|integer|long|double|boolean|word|date|time|instant|resource|lambda)\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern TYPE = Pattern.compile("\\b\\p{Lu}[\\p{L}\\p{N}_-]*\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern VALUE = Pattern.compile("\\b(?:true|false|empty)\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern NUMBER = Pattern.compile("(?<![\\w.])-?\\b[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?(?:[a-zA-Z]+|%)?", Pattern.UNICODE_CHARACTER_CLASS);

    private static final String EXPRESSION_NAME = "[\\p{L}_][\\p{L}\\p{N}_]*";
    private static final Pattern FUNCTION = Pattern.compile(EXPRESSION_NAME + "(?=\\s*\\()");
    private static final Pattern PROPERTY = Pattern.compile(EXPRESSION_NAME + "(?=\\s*=(?!=))");
    private static final Pattern SELF = Pattern.compile("self\\b");
    private static final Pattern PARAMETER_TAIL = Pattern.compile(EXPRESSION_NAME + "[^()\\r\\n]*\\)\\s*->");
    private static final Pattern IDENTIFIER = Pattern.compile(EXPRESSION_NAME);
    private static final Pattern SYMBOL = Pattern.compile("->|::|:=|==|!=|>=|<=|&&|\\|\\||[+*/%^!×@=:\\[\\]{}(),.;<>-]");
    private static final Pattern WORD_OPERATOR = Pattern.compile("\\b(?:gt|lt|get|let|and|or|not|is|in|like|matches)\\b|\\bstarts\\s+with\\b", Pattern.UNICODE_CHARACTER_CLASS);

    private static boolean expression(CharSequence text, int offset) {
        int start = offset;
        while (start > 0 && text.charAt(start - 1) != '\n' && text.charAt(start - 1) != '\r') start--;
        boolean quoted = false;
        for (int i = start; i < offset; i++) {
            char c = text.charAt(i);
            if (quoted && c == '\\') { i++; continue; }
            if (c == '"') quoted = !quoted;
            if (!quoted && c == '=') return true;
        }
        return false;
    }

    private static boolean parameter(CharSequence text, int offset, int end) {
        int previous = offset - 1;
        while (previous >= 0 && (text.charAt(previous) == ' ' || text.charAt(previous) == '\t')) previous--;
        if (previous < 0 || "(,".indexOf(text.charAt(previous)) < 0) return false;
        return PARAMETER_TAIL.matcher(text).region(offset, end).lookingAt();
    }

    public static Token next(CharSequence text, int offset, int end, int state, boolean itr) {
        int n;
        if (itr) {
            if ((n = match(RULE, text, offset, end)) > 0) return new Token(n, 1, Kind.KEYWORD);
            if (state == 1) {
                if (text.charAt(offset) == '\n' || text.charAt(offset) == '\r') return new Token(offset + 1, 0, Kind.TEXT);
                if ((n = match(LOGIC, text, offset, end)) > 0) return new Token(n, state, Kind.KEYWORD);
                return new Token(offset + 1, state, Kind.TEXT);
            }
            if ((n = match(ESCAPE, text, offset, end)) > 0) return new Token(n, state, Kind.STRING);
            if ((n = match(MARK, text, offset, end)) > 0) return new Token(n, state, Kind.STRING);
            if ((n = match(FORMAT, text, offset, end)) > 0) return new Token(n, state, Kind.FORMATTER);
            if (at(text, offset, end, "...[")) {
                n = offset + 4;
                while (n < end && text.charAt(n) != ']' && text.charAt(n) != '\n') n++;
                return new Token(n < end && text.charAt(n) == ']' ? n + 1 : n, state, Kind.FORMATTER);
            }
            if (at(text, offset, end, "<<") || at(text, offset, end, ">>")) return new Token(offset + 2, state, Kind.KEYWORD);
        } else {
            // States 5/6 are a message expression and its escaped quoted literal.
            if (state == 5 || state == 6) {
                char c = text.charAt(offset);
                if (c == '\n' || c == '\r') return new Token(offset + 1, 0, Kind.TEXT);
                if (state == 6) {
                    if (at(text, offset, end, "\\\"")) return new Token(offset + 2, 5, Kind.STRING);
                    if (at(text, offset, end, "\\\\")) {
                        n = offset + 2;
                        if (at(text, n, end, "\\\"") || at(text, n, end, "\\\\")) n += 2;
                        return new Token(n, 6, Kind.CHARACTER_ESCAPE);
                    }
                    n = offset + 1;
                    while (n < end && "\\\"\r\n".indexOf(text.charAt(n)) < 0) n++;
                    return new Token(n, 6, Kind.STRING);
                }
                if (c == '}') return new Token(offset + 1, 4, Kind.INTERPOLATION);
                if (c == '"') return new Token(offset + 1, 0, Kind.STRING);
                if (at(text, offset, end, "\\\"")) return new Token(offset + 2, 6, Kind.STRING);
                if ((n = match(FUNCTION, text, offset, end)) > 0) return new Token(n, 5, Kind.FUNCTION);
                if ((n = match(SYMBOL, text, offset, end)) > 0) return new Token(n, 5, Kind.OPERATOR);
                if (match(SELF, text, offset, end) > 0) return new Token(offset + 4, 5, Kind.KEYWORD);
                if ((n = match(KEYWORD, text, offset, end)) > 0) return new Token(n, 5, Kind.KEYWORD);
                if ((n = match(VALUE, text, offset, end)) > 0) return new Token(n, 5, Kind.CONSTANT);
                if ((n = match(STORAGE_TYPE, text, offset, end)) > 0) return new Token(n, 5, Kind.STORAGE_TYPE);
                if ((n = match(TYPE, text, offset, end)) > 0) return new Token(n, 5, Kind.TYPE);
                if ((n = match(NUMBER, text, offset, end)) > 0) return new Token(n, 5, Kind.NUMBER);
                n = offset + 1;
                if (Character.isLetterOrDigit(c) || c == '_')
                    while (n < end && (Character.isLetterOrDigit(text.charAt(n)) || text.charAt(n) == '_' || text.charAt(n) == '-')) n++;
                return new Token(n, 5, Character.isLetter(c) || c == '_' ? Kind.PROPERTY : Kind.TEXT);
            }
            if (state == 2 || (state != 4 && at(text, offset, end, "/*"))) return until(text, offset, end, state == 2 ? offset : offset + 2, "*/", 2, Kind.COMMENT);
            if (state == 3 || (state != 4 && at(text, offset, end, "\"\"\""))) return until(text, offset, end, state == 3 ? offset : offset + 3, "\"\"\"", 3, Kind.STRING);
            if (state != 4 && (at(text, offset, end, "//") || at(text, offset, end, "!!"))) {
                n = offset + 2;
                while (n < end && text.charAt(n) != '\n' && text.charAt(n) != '\r') n++;
                return new Token(n, 0, Kind.COMMENT);
            }
            if (state == 4 || text.charAt(offset) == '"') {
                char first = text.charAt(offset);
                if (state == 4 && at(text, offset, end, "$${")) return new Token(offset + 3, 4, Kind.CHARACTER_ESCAPE);
                if (state == 4 && at(text, offset, end, "${")) return new Token(offset + 2, 5, Kind.INTERPOLATION);
                if (state == 4 && first == '\\' && offset + 1 < end
                        && text.charAt(offset + 1) != '\n' && text.charAt(offset + 1) != '\r')
                    return new Token(offset + 2, 4, Kind.CHARACTER_ESCAPE);
                if (state == 4 && first == '"') return new Token(offset + 1, 0, Kind.STRING);
                if (first != '\n' && first != '\r') {
                    n = state == 4 ? offset : offset + 1;
                    while (n < end && text.charAt(n) != '\n' && text.charAt(n) != '\r') {
                        if (at(text, n, end, "${") || at(text, n, end, "$${")) return new Token(n, 4, Kind.STRING);
                        if (text.charAt(n) == '\\' && n + 1 < end
                                && text.charAt(n + 1) != '\n' && text.charAt(n + 1) != '\r')
                            return new Token(n, 4, Kind.STRING);
                        if (text.charAt(n++) == '"') return new Token(n, 0, Kind.STRING);
                    }
                    return new Token(n, n < end ? 0 : 4, Kind.STRING);
                }
                return new Token(offset + 1, 0, Kind.TEXT);
            }
            boolean formula = expression(text, offset);
            if (formula && (n = match(IDENTIFIER, text, offset, end)) > 0 && parameter(text, offset, end)) return new Token(n, 0, Kind.PARAMETER);
            if ((n = match(PROPERTY, text, offset, end)) > 0) return new Token(n, 0, Kind.PROPERTY);
            if (formula && (n = match(WORD_OPERATOR, text, offset, end)) > 0) return new Token(n, 0, Kind.OPERATOR);
            if (formula && (n = match(FUNCTION, text, offset, end)) > 0) return new Token(n, 0, Kind.FUNCTION);
            if (match(SELF, text, offset, end) > 0) return new Token(offset + 4, 0, Kind.KEYWORD);
            if ((n = match(KEYWORD, text, offset, end)) > 0) return new Token(n, 0, Kind.KEYWORD);
            if ((n = match(VALUE, text, offset, end)) > 0) return new Token(n, 0, formula ? Kind.KEYWORD : Kind.CONSTANT);
            if ((n = match(STORAGE_TYPE, text, offset, end)) > 0) return new Token(n, 0, Kind.STORAGE_TYPE);
            if (!formula && (n = match(TYPE, text, offset, end)) > 0) return new Token(n, 0, Kind.TYPE);
            if ((n = match(NUMBER, text, offset, end)) > 0) return new Token(n, 0, Kind.NUMBER);
            if ((n = match(FUNCTION, text, offset, end)) > 0) return new Token(n, 0, Kind.FUNCTION);
            if ((n = match(SYMBOL, text, offset, end)) > 0) return new Token(n, 0, Kind.OPERATOR);
            if (formula && (n = match(IDENTIFIER, text, offset, end)) > 0) {
                Kind kind = offset > 0 && text.charAt(offset - 1) == '.' ? Kind.PROPERTY : Kind.VARIABLE;
                return new Token(n, 0, kind);
            }

        }
        n = offset + 1;
        if (itr && state == 0 && text.charAt(offset) != '\n' && text.charAt(offset) != '\r') {
            while (n < end && "$+<>.\r\n".indexOf(text.charAt(n)) < 0) n++;
        } else if (Character.isLetterOrDigit(text.charAt(offset)) || text.charAt(offset) == '_') {
            while (n < end && (Character.isLetterOrDigit(text.charAt(n)) || text.charAt(n) == '_' || (itr && text.charAt(n) == '-'))) n++;
        }
        return new Token(n, state, Kind.TEXT);
    }

    private static Token until(CharSequence text, int offset, int end, int from, String close, int state, Kind kind) {
        for (int i = from; i < end; i++) if (at(text, i, end, close)) return new Token(i + close.length(), 0, kind);
        return new Token(end, state, kind);
    }

    private static int match(Pattern pattern, CharSequence text, int offset, int end) {
        var matcher = pattern.matcher(text).region(offset, end).useTransparentBounds(true).useAnchoringBounds(false);
        return matcher.lookingAt() ? matcher.end() : -1;
    }

    private static boolean at(CharSequence text, int offset, int end, String value) {
        if (offset + value.length() > end) return false;
        for (int i = 0; i < value.length(); i++) if (text.charAt(offset + i) != value.charAt(i)) return false;
        return true;
    }
}

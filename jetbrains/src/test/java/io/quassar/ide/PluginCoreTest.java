package io.quassar.ide;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class PluginCoreTest {
    @Test void objectIsNotAPropertyType() {
        assertEquals(SimpleTokens.Kind.TEXT, SimpleTokens.next("object", 0, 6, 0, false).kind());
    }

    @Test void useIsAnOrdinaryIdentifier() {
        var token = SimpleTokens.next("use", 0, 3, 0, false);
        assertEquals(SimpleTokens.Kind.TEXT, token.kind());
    }

    @Test void itrHighlightsMarksAndFormattersButLeavesTargetLanguageAlone() {
        String text = "rule type(Person) and not attribute(hidden)\n    public class $name+firstUpperCase { <<$children...[, ]>> $$ }\n    ~rule literal\n";
        var tokens = tokens(text, true);
        assertTrue(tokens.contains("KEYWORD:rule"));
        assertTrue(tokens.contains("KEYWORD:not"));
        assertTrue(tokens.contains("STRING:$name"));
        assertTrue(tokens.contains("FORMATTER:+firstUpperCase"));
        assertFalse(tokens.contains("KEYWORD:public"));
        assertEquals(1, tokens.stream().filter("KEYWORD:rule"::equals).count());
    }
    @Test void taraLexerResumesMultilineTokensAndHandlesCrLf() {
        String text = "/* comment\r\nstill comment */\r\ndef string name = \"Hello\"\n";
        var result = tokens(text, false);
        assertTrue(result.contains("KEYWORD:def"));
        assertTrue(result.contains("STORAGE_TYPE:string"));
        assertTrue(result.contains("STRING:\"Hello\""));
        String part = "/* unfinished";
        var token = SimpleTokens.next(part, 0, part.length(), 0, false);
        assertEquals(2, token.state());
        String continuation = "comment */ def";
        var resumed = SimpleTokens.next(continuation, 0, continuation.length(), token.state(), false);
        assertEquals(SimpleTokens.Kind.COMMENT, resumed.kind());
        assertEquals(0, resumed.state());
    }
    @Test void taraMatchesActualVsCodeTextMateScopes() throws Exception {
        var fixture = java.nio.file.Path.of("../fixtures/highlighting/tara.tara");
        String text = java.nio.file.Files.readString(fixture);
        var expected = new SimpleTokens.Kind[text.length()];
        for (String line : java.nio.file.Files.readAllLines(fixture.resolveSibling("tara.scopes.tsv"))) {
            String[] fields = line.split("\\t");
            java.util.Arrays.fill(expected, Integer.parseInt(fields[0]), Integer.parseInt(fields[1]), SimpleTokens.Kind.valueOf(fields[2]));
        }
        int state = 0;
        for (int offset = 0; offset < text.length();) {
            var token = SimpleTokens.next(text, offset, text.length(), state, false);
            assertTrue(token.end() > offset);
            for (int i = offset; i < token.end(); i++) {
                if (expected[i] != null) assertEquals(expected[i], token.kind(), "At character " + i);
            }
            offset = token.end();
            state = token.state();
        }
    }

    @Test void highlightsScopesAndMessageExpressions() {
        var result = tokens("def Layer source within Architecture Pipeline\nmessage = \"Value ${amount}; ${true and not false}; ${42}\"", false);
        assertTrue(result.contains("KEYWORD:within"));
        assertTrue(result.contains("INTERPOLATION:${"));
        assertTrue(result.contains("INTERPOLATION:}"));
        assertTrue(result.contains("TEXT:amount"));
        assertTrue(result.contains("CONSTANT:true"));
        assertTrue(result.contains("KEYWORD:and"));
        assertTrue(result.contains("NUMBER:42"));
    }
    @Test void escapedMessageMarkersAndCommentsRemainLiteral() {
        var result = tokens("message = \"$${amount}\"\n// ${name()} within\n", false);
        assertTrue(result.contains("CHARACTER_ESCAPE:$${"));
        assertFalse(result.stream().anyMatch(t -> t.startsWith("INTERPOLATION:")));
    }
    @Test void incompleteInterpolationRecoversOnTheNextLine() {
        var result = tokens("message = \"bad ${count(\ndef string title = \"fine\"", false);
        assertTrue(result.contains("STORAGE_TYPE:string"));
        assertTrue(result.contains("STRING:\"fine\""));
    }
    @Test void lexerCanRestartAtEveryTokenInMessageExpressions() {
        String text = "message = \"${count(components())}; literal $${name()}\"";
        int state = 0;
        for (int offset = 0; offset < text.length();) {
            var token = SimpleTokens.next(text, offset, text.length(), state, false);
            String suffix = text.substring(offset);
            var restarted = SimpleTokens.next(suffix, 0, suffix.length(), state, false);
            assertEquals(token.kind(), restarted.kind());
            assertEquals(token.state(), restarted.state());
            assertEquals(token.end() - offset, restarted.end());
            assertTrue(token.end() > offset);
            offset = token.end(); state = token.state();
        }
        assertEquals(0, state);
    }
    private static java.util.List<String> tokens(String text, boolean itr) {
        var result = new ArrayList<String>();
        int state = 0;
        for (int offset = 0; offset < text.length();) {
            var token = SimpleTokens.next(text, offset, text.length(), state, itr);
            assertTrue(token.end() > offset);
            result.add(token.kind() + ":" + text.substring(offset, token.end()));
            state = token.state(); offset = token.end();
        }
        return result;
    }
}

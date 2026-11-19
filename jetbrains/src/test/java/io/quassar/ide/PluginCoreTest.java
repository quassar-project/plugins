package io.quassar.ide;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class PluginCoreTest {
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

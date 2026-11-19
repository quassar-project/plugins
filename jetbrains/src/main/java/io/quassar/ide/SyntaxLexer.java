package io.quassar.ide;

import com.intellij.lexer.LexerBase;
import com.intellij.psi.tree.IElementType;
import org.jetbrains.annotations.NotNull;

public final class SyntaxLexer extends LexerBase {
    private static final IElementType[] TYPES = java.util.Arrays.stream(SimpleTokens.Kind.values())
            .map(kind -> new IElementType(kind.name(), LanguageHolder.LANGUAGE)).toArray(IElementType[]::new);
    private static final class LanguageHolder { static final com.intellij.lang.Language LANGUAGE = QuassarLanguages.TARA; }
    private final boolean itr;
    private CharSequence buffer = "";
    private int offset, end, state;
    private SimpleTokens.Token token;
    public SyntaxLexer(boolean itr) { this.itr = itr; }
    @Override public void start(@NotNull CharSequence buffer, int start, int end, int initialState) {
        this.buffer = buffer; this.offset = start; this.end = end; this.state = initialState;
        locate();
    }
    private void locate() { token = offset < end ? SimpleTokens.next(buffer, offset, end, state, itr) : null; }
    @Override public int getState() { return state; }
    @Override public IElementType getTokenType() { return token == null ? null : TYPES[token.kind().ordinal()]; }
    @Override public int getTokenStart() { return offset; }
    @Override public int getTokenEnd() { return token == null ? end : token.end(); }
    @Override public void advance() { if (token != null) { offset = token.end(); state = token.state(); locate(); } }
    @Override public @NotNull CharSequence getBufferSequence() { return buffer; }
    @Override public int getBufferEnd() { return end; }
}

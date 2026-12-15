package io.quassar.ide;

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighter;
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase;
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.tree.IElementType;
import com.intellij.lexer.Lexer;
import org.jetbrains.annotations.NotNull;

public class HighlighterFactory extends SyntaxHighlighterFactory {
    public static final TextAttributesKey KEYWORD = TextAttributesKey.createTextAttributesKey("QUASSAR_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD);
    public static final TextAttributesKey MARK = TextAttributesKey.createTextAttributesKey("QUASSAR_MARK", DefaultLanguageHighlighterColors.STRING);
    public static final TextAttributesKey FORMATTER = TextAttributesKey.createTextAttributesKey("QUASSAR_FORMATTER", DefaultLanguageHighlighterColors.INSTANCE_METHOD);
    private static TextAttributesKey tara(String name, TextAttributesKey fallback) {
        return TextAttributesKey.createTextAttributesKey("QUASSAR_TARA_" + name, fallback);
    }
    private static final TextAttributesKey TARA_KEYWORD = tara("KEYWORD", DefaultLanguageHighlighterColors.KEYWORD);
    private static final TextAttributesKey TARA_STRING = tara("STRING", DefaultLanguageHighlighterColors.STRING);
    private static final TextAttributesKey TARA_COMMENT = tara("COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT);
    private static final TextAttributesKey TARA_NUMBER = tara("NUMBER", DefaultLanguageHighlighterColors.NUMBER);
    private static final TextAttributesKey TARA_TYPE = tara("TYPE", DefaultLanguageHighlighterColors.CLASS_NAME);
    private static final TextAttributesKey TARA_STORAGE = tara("STORAGE_TYPE", DefaultLanguageHighlighterColors.KEYWORD);
    private static final TextAttributesKey TARA_CONSTANT = tara("CONSTANT", DefaultLanguageHighlighterColors.KEYWORD);
    private static final TextAttributesKey TARA_ESCAPE = tara("CHARACTER_ESCAPE", DefaultLanguageHighlighterColors.VALID_STRING_ESCAPE);
    private static final TextAttributesKey TARA_OPERATOR = tara("OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN);
    private static final TextAttributesKey TARA_FUNCTION = tara("FUNCTION", DefaultLanguageHighlighterColors.FUNCTION_CALL);
    private static final TextAttributesKey TARA_PROPERTY = tara("PROPERTY", DefaultLanguageHighlighterColors.INSTANCE_FIELD);
    private static final TextAttributesKey TARA_VARIABLE = tara("VARIABLE", DefaultLanguageHighlighterColors.LOCAL_VARIABLE);
    private static final TextAttributesKey TARA_PARAMETER = tara("PARAMETER", DefaultLanguageHighlighterColors.PARAMETER);
    protected boolean itr() { return false; }
    @Override public @NotNull SyntaxHighlighter getSyntaxHighlighter(Project project, VirtualFile file) {
        boolean itr = itr();
        return new SyntaxHighlighterBase() {
            @Override public @NotNull Lexer getHighlightingLexer() { return new SyntaxLexer(itr); }
            @Override public TextAttributesKey @NotNull [] getTokenHighlights(IElementType type) {
                return pack(switch (type.toString()) {
                    case "KEYWORD" -> itr ? KEYWORD : TARA_KEYWORD;
                    case "STRING" -> itr ? MARK : TARA_STRING;
                    case "FORMATTER" -> FORMATTER;
                    case "COMMENT" -> TARA_COMMENT;
                    case "NUMBER" -> TARA_NUMBER;
                    case "TYPE" -> TARA_TYPE;
                    case "OPERATOR" -> TARA_OPERATOR;
                    case "FUNCTION" -> TARA_FUNCTION;
                    case "PROPERTY" -> TARA_PROPERTY;
                    case "VARIABLE" -> TARA_VARIABLE;
                    case "PARAMETER" -> TARA_PARAMETER;
                    case "STORAGE_TYPE" -> TARA_STORAGE;
                    case "CONSTANT" -> TARA_CONSTANT;
                    case "CHARACTER_ESCAPE", "INTERPOLATION" -> TARA_ESCAPE;
                    default -> null;
                });
            }
        };
    }
}

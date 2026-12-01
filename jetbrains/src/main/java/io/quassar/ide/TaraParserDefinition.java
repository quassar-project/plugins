package io.quassar.ide;

import com.intellij.lang.*;
import com.intellij.lexer.Lexer;
import com.intellij.psi.*;
import com.intellij.psi.tree.*;
import com.intellij.extapi.psi.PsiFileBase;
import org.jetbrains.annotations.NotNull;

/** Flat PSI provides documentation targets without introducing validation or inspections. */
public final class TaraParserDefinition implements ParserDefinition {
    private static final IFileElementType FILE = new IFileElementType(QuassarLanguages.TARA);
    @Override public @NotNull Lexer createLexer(com.intellij.openapi.project.Project project) { return new SyntaxLexer(false); }
    @Override public @NotNull PsiParser createParser(com.intellij.openapi.project.Project project) {
        return (root, builder) -> { var marker = builder.mark(); while (!builder.eof()) builder.advanceLexer(); marker.done(root); return builder.getTreeBuilt(); };
    }
    @Override public @NotNull IFileElementType getFileNodeType() { return FILE; }
    @Override public @NotNull TokenSet getCommentTokens() { return TokenSet.EMPTY; }
    @Override public @NotNull TokenSet getStringLiteralElements() { return TokenSet.EMPTY; }
    @Override public @NotNull PsiElement createElement(ASTNode node) { return new com.intellij.extapi.psi.ASTWrapperPsiElement(node); }
    @Override public @NotNull PsiFile createFile(@NotNull FileViewProvider provider) {
        return new PsiFileBase(provider, QuassarLanguages.TARA) {
            @Override public @NotNull com.intellij.openapi.fileTypes.FileType getFileType() { return TaraFileType.INSTANCE; }
        };
    }
}

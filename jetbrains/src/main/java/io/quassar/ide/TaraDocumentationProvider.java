package io.quassar.ide;

import com.intellij.lang.documentation.AbstractDocumentationProvider;
import com.intellij.openapi.editor.Editor;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import io.quassar.ide.documentation.DocumentationAdapters;
import io.quassar.ide.documentation.DocumentationRepository;
import java.nio.file.Path;

public final class TaraDocumentationProvider extends AbstractDocumentationProvider {
    @Override public PsiElement getCustomDocumentationElement(Editor editor, PsiFile file, PsiElement context, int offset) {
        return file.getLanguage().is(QuassarLanguages.TARA) ? file.findElementAt(offset) : null;
    }
    @Override public String generateDoc(PsiElement element, PsiElement original) {
        PsiElement target = original == null ? element : original;
        if (target == null || target.getContainingFile() == null) return null;
        PsiFile file = target.getContainingFile();
        if (file.getVirtualFile() == null || !file.getLanguage().is(QuassarLanguages.TARA)) return null;
        var content = DocumentationRepository.find(file.getProject(), Path.of(file.getVirtualFile().getPath()), file.getText(), target.getTextOffset());
        return content == null ? null : "<html><body>" + DocumentationAdapters.HTML.render(content.html()) + "<hr><p><a href=\"psi_element://quassar.documentation.open\">Open in new window</a></p></body></html>";
    }
    @Override public PsiElement getDocumentationElementForLink(com.intellij.psi.PsiManager manager, String link, PsiElement context) {
        if (!"quassar.documentation.open".equals(link) || context == null || context.getContainingFile() == null) return null;
        var file = context.getContainingFile();
        if (file.getVirtualFile() == null) return null;
        var content = DocumentationRepository.find(file.getProject(), Path.of(file.getVirtualFile().getPath()), file.getText(), context.getTextOffset());
        if (content != null) com.intellij.openapi.application.ApplicationManager.getApplication().invokeLater(() -> {
            if (!file.getProject().isDisposed()) new io.quassar.ide.documentation.DocumentationWindow(file.getProject(), content).show();
        });
        return context;
    }

}

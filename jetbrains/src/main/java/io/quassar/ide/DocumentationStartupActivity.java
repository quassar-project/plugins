package io.quassar.ide;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import io.quassar.ide.documentation.DocumentationRepository;
import org.jetbrains.annotations.NotNull;
public final class DocumentationStartupActivity implements StartupActivity.DumbAware {
    @Override public void runActivity(@NotNull Project project) { DocumentationRepository.prefetch(project); }
}

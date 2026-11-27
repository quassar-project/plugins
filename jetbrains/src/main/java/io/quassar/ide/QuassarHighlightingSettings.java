package io.quassar.ide;

import com.intellij.codeInsight.daemon.impl.analysis.DefaultHighlightingSettingProvider;
import com.intellij.codeInsight.daemon.impl.analysis.FileHighlightingSetting;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Keep lexical editor colors while disabling daemon annotations, including spelling. */
public final class QuassarHighlightingSettings extends DefaultHighlightingSettingProvider {
    @Override
    public @Nullable FileHighlightingSetting getDefaultSetting(@NotNull Project project, @NotNull VirtualFile file) {
        var type = file.getFileType();
        return type instanceof TaraFileType || type instanceof ItrulesFileType
                ? FileHighlightingSetting.SKIP_HIGHLIGHTING : null;
    }
}

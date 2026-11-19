package io.quassar.ide;

import com.intellij.openapi.util.IconLoader;
import com.intellij.openapi.fileTypes.LanguageFileType;
import javax.swing.Icon;
import org.jetbrains.annotations.NotNull;

public final class TaraFileType extends LanguageFileType {
    public static final TaraFileType INSTANCE = new TaraFileType();
    private TaraFileType() { super(QuassarLanguages.TARA); }
    @Override public @NotNull String getName() { return "Quassar Tara"; }
    @Override public @NotNull String getDescription() { return "Tara model (generic highlighting)"; }
    @Override public @NotNull String getDefaultExtension() { return "tara"; }
    @Override public Icon getIcon() { return IconLoader.getIcon("/icons/tara.svg", TaraFileType.class); }
}

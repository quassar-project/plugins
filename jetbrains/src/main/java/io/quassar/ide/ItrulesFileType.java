package io.quassar.ide;

import com.intellij.openapi.fileTypes.LanguageFileType;
import com.intellij.openapi.util.IconLoader;
import javax.swing.Icon;
import org.jetbrains.annotations.NotNull;

public final class ItrulesFileType extends LanguageFileType {
    public static final ItrulesFileType INSTANCE = new ItrulesFileType();
    private ItrulesFileType() { super(QuassarLanguages.ITRULES); }
    @Override public @NotNull String getName() { return "Quassar Itrules"; }
    @Override public @NotNull String getDescription() { return "Itrules template"; }
    @Override public @NotNull String getDefaultExtension() { return "itr"; }
    @Override public Icon getIcon() { return IconLoader.getIcon("/icons/itrules.svg", ItrulesFileType.class); }
}

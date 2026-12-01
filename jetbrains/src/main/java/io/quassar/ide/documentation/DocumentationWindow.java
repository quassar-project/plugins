package io.quassar.ide.documentation;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.Disposer;
import com.intellij.ide.BrowserUtil;
import javax.swing.*;
import javax.swing.event.HyperlinkEvent;
import java.awt.*;

/** A modeless window independent of the transient documentation popup. */
public final class DocumentationWindow extends DialogWrapper {
    private final String html;
    public DocumentationWindow(Project project, DocumentationIndex.Content content) {
        super(project, false);
        Color foreground = UIManager.getColor("Label.foreground");
        Color background = UIManager.getColor("Panel.background");
        String colors = "color:" + color(foreground, Color.BLACK) + ";background:" + color(background, Color.WHITE) + ";";
        html = "<!doctype html><html><head><meta charset=\"utf-8\"><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src https: http:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none';\"><style>body{font:14px/1.5 system-ui,sans-serif;padding:20px;" + colors + "}img{max-width:100%;height:auto}table{border-collapse:collapse}td,th{padding:8px;border:1px solid #888}pre{overflow:auto}</style></head><body>" + DocumentationAdapters.HTML.render(content.html()) + "</body></html>";
        setTitle(content.title()); setModal(false); setOKButtonText("Close"); init();
    }
    @Override protected JComponent createCenterPanel() {
        JComponent renderer = browser();
        if (renderer == null) {
            var pane = new JEditorPane("text/html", html);
            pane.setEditable(false);
            pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
            pane.addHyperlinkListener(event -> {
                if (event.getEventType() == HyperlinkEvent.EventType.ACTIVATED && event.getURL() != null &&
                        java.util.Set.of("http", "https", "mailto").contains(event.getURL().getProtocol())) BrowserUtil.browse(event.getURL().toString());
            });
            renderer = new JScrollPane(pane);
        }
        renderer.setPreferredSize(new Dimension(900, 650));
        return renderer;
    }
    /** Optional browser adapter: IDEs without JCEF continue using their native HTML renderer. */
    private JComponent browser() {
        try {
            var app = Class.forName("com.intellij.ui.jcef.JBCefApp");
            if (!Boolean.TRUE.equals(app.getMethod("isSupported").invoke(null))) return null;
            var type = Class.forName("com.intellij.ui.jcef.JBCefBrowser");
            var browser = type.getConstructor().newInstance();
            if (browser instanceof Disposable disposable) Disposer.register(getDisposable(), disposable);
            type.getMethod("loadHTML", String.class).invoke(browser, html);
            return (JComponent) type.getMethod("getComponent").invoke(browser);
        } catch (ReflectiveOperationException | LinkageError unavailable) { return null; }
    }
    private static String color(Color value, Color fallback) {
        Color color = value == null ? fallback : value;
        return String.format("#%02x%02x%02x",color.getRed(),color.getGreen(),color.getBlue());
    }
    @Override protected Action[] createActions() { return new Action[]{getOKAction()}; }
}

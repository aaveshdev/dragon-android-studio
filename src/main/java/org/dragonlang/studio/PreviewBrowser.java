package org.dragonlang.studio;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.jcef.JBCefApp;
import com.intellij.ui.jcef.JBCefBrowser;
import javax.swing.JComponent;

/** Kept apart from the window, so that an IDE without the embedded browser only fails here. */
final class PreviewBrowser implements Disposable {
    private final JBCefBrowser browser;

    private PreviewBrowser(String url) {
        browser = new JBCefBrowser(url);
        Disposer.register(this, browser);
    }

    static PreviewBrowser create(String url) {
        return JBCefApp.isSupported() ? new PreviewBrowser(url) : null;
    }

    JComponent component() {
        return browser.getComponent();
    }

    @Override
    public void dispose() {}
}

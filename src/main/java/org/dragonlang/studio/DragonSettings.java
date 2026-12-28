package org.dragonlang.studio;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.options.Configurable;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class DragonSettings implements Configurable {
    private JTextField home;
    private JCheckBox reload;

    private static String saved() {
        return PropertiesComponent.getInstance().getValue(DragonSdk.KEY, "");
    }

    @Override public String getDisplayName() { return "Dragon"; }

    @Override
    public JComponent createComponent() {
        home = new JTextField(saved(), 40);
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.add(new JLabel("Dragon folder (the one with dragon.exe):"), BorderLayout.WEST);
        row.add(home, BorderLayout.CENTER);
        reload = new JCheckBox("Hot reload when I save (Ctrl+S)", ReloadOnSave.enabled());
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 8));
        rows.add(row);
        rows.add(reload);
        JPanel page = new JPanel(new BorderLayout());
        page.add(rows, BorderLayout.NORTH);
        return page;
    }

    @Override
    public boolean isModified() {
        return home != null && (!home.getText().trim().equals(saved()) || reload.isSelected() != ReloadOnSave.enabled());
    }

    @Override
    public void apply() {
        PropertiesComponent.getInstance().setValue(DragonSdk.KEY, home.getText().trim());
        PropertiesComponent.getInstance().setValue(ReloadOnSave.KEY, reload.isSelected(), true);
    }

    @Override
    public void reset() {
        if (home == null) return;
        home.setText(saved());
        reload.setSelected(ReloadOnSave.enabled());
    }

    @Override public void disposeUIResources() { home = null; reload = null; }
}

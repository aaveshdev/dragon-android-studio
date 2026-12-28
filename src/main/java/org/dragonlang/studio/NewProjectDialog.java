package org.dragonlang.studio;

import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.ui.FormBuilder;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class NewProjectDialog extends DialogWrapper {
    private final JTextField name = new JTextField("my_app", 30);
    private final JTextField location = new JTextField(System.getProperty("user.home"), 30);
    private final JTextField packageId = new JTextField("com.example.my_app", 30);
    private final JCheckBox android = new JCheckBox("Android", true);
    private final JCheckBox ios = new JCheckBox("iOS", true);
    private final JCheckBox windows = new JCheckBox("Windows", SystemInfo.isWindows);
    private final JCheckBox linux = new JCheckBox("Linux", SystemInfo.isLinux);

    NewProjectDialog(Project project) {
        super(project);
        setTitle("New Dragon Project");
        setOKButtonText("Create");
        init();
    }

    @Override
    protected @NotNull JComponent createCenterPanel() {
        JButton browse = new JButton("Browse...");
        browse.addActionListener(e -> {
            VirtualFile folder = FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFolderDescriptor(), null, null);
            if (folder != null) location.setText(folder.getPath());
        });
        JPanel where = new JPanel(new BorderLayout(8, 0));
        where.add(location, BorderLayout.CENTER);
        where.add(browse, BorderLayout.EAST);
        JPanel targets = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        for (JCheckBox box : List.of(android, ios, windows, linux)) targets.add(box);
        return FormBuilder.createFormBuilder()
            .addLabeledComponent("Project name:", name)
            .addLabeledComponent("Location:", where)
            .addLabeledComponent("Package id:", packageId)
            .addLabeledComponent("Platforms:", targets)
            .getPanel();
    }

    @Override public @Nullable JComponent getPreferredFocusedComponent() { return name; }

    @Override
    protected @Nullable ValidationInfo doValidate() {
        if (!projectName().matches("[a-z][a-z0-9_]*")) return new ValidationInfo("Use small letters, digits and _, starting with a letter.", name);
        if (!Files.isDirectory(location())) return new ValidationInfo("This folder does not exist.", location);
        if (Files.exists(location().resolve(projectName()))) return new ValidationInfo("A folder with this name is already there.", name);
        if (!packageId().matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) return new ValidationInfo("Use a form like com.yourname.app.", packageId);
        if (platforms().isEmpty()) return new ValidationInfo("Choose at least one platform.", android);
        return null;
    }

    String projectName() { return name.getText().trim(); }
    String packageId() { return packageId.getText().trim(); }
    Path location() { return Path.of(location.getText().trim()); }

    List<String> platforms() {
        List<String> chosen = new ArrayList<>();
        if (android.isSelected()) chosen.add("android");
        if (ios.isSelected()) chosen.add("ios");
        if (windows.isSelected()) chosen.add("windows");
        if (linux.isSelected()) chosen.add("linux");
        return chosen;
    }
}

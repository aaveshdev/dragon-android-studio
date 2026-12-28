package org.dragonlang.studio;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.content.ContentFactory;
import com.intellij.ui.treeStructure.Tree;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import org.dragonlang.studio.core.HotPush;
import org.dragonlang.studio.core.Inspect;
import org.jetbrains.annotations.NotNull;

/** The widget tree of the app that is open on the chosen device. */
public final class InspectorWindow implements ToolWindowFactory, DumbAware {
    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow window) {
        Tree tree = new Tree(new DefaultTreeModel(new DefaultMutableTreeNode("Press Refresh with the app open")));
        JTextArea details = new JTextArea();
        details.setEditable(false);
        JButton refresh = new JButton("Refresh");
        JLabel status = new JLabel("Double-click a widget to open its class");

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(status);
        JBSplitter split = new JBSplitter(true, 0.65f);
        split.setFirstComponent(new JBScrollPane(tree));
        split.setSecondComponent(new JBScrollPane(details));
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(top, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);

        refresh.addActionListener(e -> load(project, tree, status, refresh));
        tree.addTreeSelectionListener(e -> {
            Inspect.Node node = selected(tree);
            details.setText(node == null ? "" : node.details());
            details.setCaretPosition(0);
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) open(project, selected(tree));
            }
        });
        window.getContentManager().addContent(ContentFactory.getInstance().createContent(panel, "", false));
    }

    private static Inspect.Node selected(Tree tree) {
        Object last = tree.getLastSelectedPathComponent();
        return last instanceof DefaultMutableTreeNode n && n.getUserObject() instanceof Inspect.Node node ? node : null;
    }

    private static DefaultMutableTreeNode build(Inspect.Node node) {
        DefaultMutableTreeNode item = new DefaultMutableTreeNode(node);
        for (Inspect.Node child : node.children()) item.add(build(child));
        return item;
    }

    private static void load(Project project, Tree tree, JLabel status, JButton refresh) {
        if (project.getBasePath() == null) return;
        Path dir = DragonSdk.appDir(Path.of(project.getBasePath()));
        String id = dir == null ? null : DragonActions.packageId(dir);
        String target = DeviceList.target(project);
        if (id == null || !target.startsWith("android:")) {
            status.setText("Choose an Android device for a Dragon app");
            return;
        }
        refresh.setEnabled(false);
        status.setText("Reading...");
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<Inspect.Node> nodes = List.of();
            String failure = null;
            try {
                nodes = Inspect.read(DragonActions::capture, DeviceList.adb(), target.substring("android:".length()), id, dir);
            } catch (HotPush.Failed e) {
                failure = e.getMessage();
            }
            List<Inspect.Node> found = nodes;
            String problem = failure;
            ApplicationManager.getApplication().invokeLater(() -> {
                refresh.setEnabled(true);
                status.setText(problem == null ? "Double-click a widget to open its class" : problem);
                if (problem != null) return;
                DefaultMutableTreeNode root = new DefaultMutableTreeNode("App");
                for (Inspect.Node node : found) root.add(build(node));
                tree.setModel(new DefaultTreeModel(root));
                for (int row = 0; row < tree.getRowCount() && row < 500; row++) tree.expandRow(row);
            });
        });
    }

    private static void open(Project project, Inspect.Node node) {
        if (node == null || project.getBasePath() == null) return;
        Path dir = DragonSdk.appDir(Path.of(project.getBasePath()));
        for (DragonSdk.Declaration d : DragonSdk.declarations(dir)) {
            if (!d.symbol().kind().equals("class") || !d.symbol().name().equals(node.widget())) continue;
            VirtualFile file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(d.file());
            if (file == null) continue;
            new OpenFileDescriptor(project, file, d.symbol().offset()).navigate(true);
            return;
        }
    }
}

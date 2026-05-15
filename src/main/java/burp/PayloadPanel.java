package burp;

import burp.api.montoya.MontoyaApi;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.*;
import java.util.List;

public class PayloadPanel extends JPanel {

    private final PayloadStore store;
    private final MontoyaApi api;

    // Tree
    private JTree categoryTree;
    private DefaultTreeModel treeModel;

    // Payload list
    private JList<String> payloadList;
    private DefaultListModel<String> payloadListModel;

    // Search
    private JTextField searchField;

    // README viewer
    private JEditorPane readmePane;

    // Status
    private JLabel statusLabel;
    private JLabel intruderLabel;

    // Intruder state
    private List<String> intruderPayloads = Collections.emptyList();
    private String intruderDescription = "";

    // Current selection context
    private String currentCategory;
    private String currentFile;

    public PayloadPanel(PayloadStore store, MontoyaApi api) {
        this.store = store;
        this.api = api;
        buildUI();
        populateTree();
    }

    // ── Intruder API ────────────────────────────────────────────────────────
    public List<String> getIntruderPayloads() {
        return Collections.unmodifiableList(intruderPayloads);
    }

    public String getIntruderLabel() {
        return intruderDescription;
    }

    // ── UI Construction ─────────────────────────────────────────────────────
    private void buildUI() {
        setLayout(new BorderLayout(4, 4));
        setBorder(new EmptyBorder(8, 8, 8, 8));

        add(buildSearchBar(), BorderLayout.NORTH);
        add(buildMainSplit(), BorderLayout.CENTER);
        add(buildBottomBar(), BorderLayout.SOUTH);
    }

    private JPanel buildSearchBar() {
        JPanel panel = new JPanel(new BorderLayout(6, 0));
        searchField = new JTextField();
        searchField.setToolTipText("Filter payloads across all categories");

        JButton clearBtn = new JButton("✕");
        clearBtn.setPreferredSize(new Dimension(28, 24));
        clearBtn.setToolTipText("Clear search");
        clearBtn.addActionListener(e -> { searchField.setText(""); clearSearch(); });

        JButton settingsBtn = new JButton("⚙");
        settingsBtn.setPreferredSize(new Dimension(28, 24));
        settingsBtn.setToolTipText("Set PayloadsAllTheThings path");
        settingsBtn.addActionListener(e -> showPathSettings());

        JPanel right = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        right.add(clearBtn);
        right.add(settingsBtn);

        panel.add(new JLabel("  Search: "), BorderLayout.WEST);
        panel.add(searchField, BorderLayout.CENTER);
        panel.add(right, BorderLayout.EAST);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { doSearch(); }
            @Override public void removeUpdate(DocumentEvent e) { doSearch(); }
            @Override public void changedUpdate(DocumentEvent e) { doSearch(); }
        });

        return panel;
    }

    private JSplitPane buildMainSplit() {
        // ── Top half: tree | payload list ───────────────────────────────
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("root");
        treeModel = new DefaultTreeModel(root);
        categoryTree = new JTree(treeModel);
        categoryTree.setRootVisible(false);
        categoryTree.setShowsRootHandles(true);
        categoryTree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        categoryTree.setCellRenderer(new CountTreeCellRenderer());

        categoryTree.addTreeSelectionListener(e -> {
            TreePath path = categoryTree.getSelectionPath();
            if (path == null) return;
            Object obj = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (!(obj instanceof PayloadNode)) return;
            PayloadNode node = (PayloadNode) obj;
            DefaultMutableTreeNode treeNode = (DefaultMutableTreeNode) path.getLastPathComponent();
            DefaultMutableTreeNode parent = (DefaultMutableTreeNode) treeNode.getParent();

            if (node.isFile && parent != null) {
                Object parentObj = parent.getUserObject();
                if (parentObj instanceof PayloadNode) {
                    currentCategory = ((PayloadNode) parentObj).name;
                    currentFile = node.name;
                    showPayloads(store.getPayloads(currentCategory, currentFile));
                }
            } else {
                currentCategory = node.name;
                currentFile = null;
                List<String> all = new ArrayList<>();
                store.getFiles(currentCategory).values().forEach(all::addAll);
                showPayloads(all);
                loadReadme(currentCategory);
            }
        });

        JScrollPane treeScroll = new JScrollPane(categoryTree);
        treeScroll.setBorder(BorderFactory.createTitledBorder("Categories"));
        treeScroll.setPreferredSize(new Dimension(270, 0));

        payloadListModel = new DefaultListModel<>();
        payloadList = new JList<>(payloadListModel);
        payloadList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        payloadList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        payloadList.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) copySelected();
            }
        });
        payloadList.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) copySelected();
            }
        });

        JScrollPane payloadScroll = new JScrollPane(payloadList);
        payloadScroll.setBorder(BorderFactory.createTitledBorder("Payloads  (double-click to copy)"));

        JSplitPane topSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, treeScroll, payloadScroll);
        topSplit.setDividerLocation(275);
        topSplit.setResizeWeight(0.3);

        // ── Bottom half: README viewer ───────────────────────────────────
        readmePane = new JEditorPane("text/html", "<html><body style='font-family:sans-serif;color:#888;padding:8px'>Select a category to view its description</body></html>");
        readmePane.setEditable(false);

        JScrollPane readmeScroll = new JScrollPane(readmePane);
        readmeScroll.setBorder(BorderFactory.createTitledBorder("README"));

        // Outer vertical split
        JSplitPane outerSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, topSplit, readmeScroll);
        outerSplit.setDividerLocation(340);
        outerSplit.setResizeWeight(0.65);

        return outerSplit;
    }

    private JPanel buildBottomBar() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));

        // Button row
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));

        JButton copyBtn = new JButton("Copy to Clipboard");
        copyBtn.setToolTipText("Copy selected payload to clipboard");
        copyBtn.addActionListener(e -> copySelected());

        JButton setIntruderBtn = new JButton("✓ Set for Intruder");
        setIntruderBtn.setToolTipText("Lock current payload list for use with Burp Intruder (Extension-generated)");
        setIntruderBtn.addActionListener(e -> setForIntruder());

        JButton reloadBtn = new JButton("↺");
        reloadBtn.setToolTipText("Reload payload files from disk");
        reloadBtn.addActionListener(e -> { store.load(); populateTree(); });

        btnRow.add(copyBtn);
        btnRow.add(setIntruderBtn);
        btnRow.add(reloadBtn);

        // Status rows
        statusLabel = new JLabel("  Select a category or file");
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 11f));

        intruderLabel = new JLabel("  Intruder: not set");
        intruderLabel.setFont(intruderLabel.getFont().deriveFont(Font.ITALIC, 11f));
        intruderLabel.setForeground(Color.GRAY);

        JPanel statusPanel = new JPanel(new GridLayout(2, 1, 0, 1));
        statusPanel.add(statusLabel);
        statusPanel.add(intruderLabel);

        panel.add(btnRow, BorderLayout.NORTH);
        panel.add(statusPanel, BorderLayout.SOUTH);
        return panel;
    }

    // ── Tree population ─────────────────────────────────────────────────────
    public void populateTree() {
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) treeModel.getRoot();
        root.removeAllChildren();

        for (String category : store.getCategories()) {
            Map<String, List<String>> files = store.getFiles(category);
            int catTotal = files.values().stream().mapToInt(List::size).sum();

            DefaultMutableTreeNode catNode = new DefaultMutableTreeNode(new PayloadNode(category, catTotal, false));
            for (Map.Entry<String, List<String>> entry : files.entrySet()) {
                catNode.add(new DefaultMutableTreeNode(
                    new PayloadNode(entry.getKey(), entry.getValue().size(), true)
                ));
            }
            root.add(catNode);
        }

        treeModel.reload();
        payloadListModel.clear();
        statusLabel.setText("  " + store.getCategoryCount() + " categories  |  "
            + fmt(store.getTotalPayloadCount()) + " total payloads");
    }

    // ── Payload display ──────────────────────────────────────────────────────
    private void showPayloads(List<String> payloads) {
        payloadListModel.clear();
        for (String p : payloads) payloadListModel.addElement(p);

        String ctx = currentFile != null
            ? currentCategory + " / " + currentFile
            : currentCategory;
        statusLabel.setText("  " + fmt(payloads.size()) + " payloads  —  " + ctx);
    }

    private void doSearch() {
        String q = searchField.getText().trim();
        if (q.isEmpty()) { clearSearch(); return; }

        List<PayloadStore.SearchResult> results = store.search(q);
        payloadListModel.clear();
        for (PayloadStore.SearchResult r : results) payloadListModel.addElement(r.payload);

        String cap = results.size() >= 500 ? " (capped)" : "";
        statusLabel.setText("  " + results.size() + " results for \"" + q + "\"" + cap);
    }

    private void clearSearch() {
        payloadListModel.clear();
        statusLabel.setText("  " + store.getCategoryCount() + " categories  |  "
            + fmt(store.getTotalPayloadCount()) + " total payloads");
    }

    // ── Actions ──────────────────────────────────────────────────────────────
    private void copySelected() {
        String sel = payloadList.getSelectedValue();
        if (sel == null) return;
        Toolkit.getDefaultToolkit().getSystemClipboard()
            .setContents(new StringSelection(sel), null);
        String preview = sel.length() > 60 ? sel.substring(0, 60) + "…" : sel;
        statusLabel.setText("  Copied: " + preview);
    }

    private void setForIntruder() {
        if (payloadListModel.isEmpty()) {
            statusLabel.setText("  Select a category or file first");
            return;
        }
        List<String> list = new ArrayList<>(payloadListModel.getSize());
        for (int i = 0; i < payloadListModel.getSize(); i++) {
            list.add(payloadListModel.getElementAt(i));
        }
        intruderPayloads = list;
        intruderDescription = currentFile != null
            ? currentCategory + " / " + currentFile
            : currentCategory + " (all)";

        intruderLabel.setForeground(new Color(0, 140, 0));
        intruderLabel.setText("  ✓ Intruder set: " + intruderDescription
            + "  (" + fmt(list.size()) + " payloads)");
        statusLabel.setText("  Intruder payload list locked — go to Intruder → Payloads → Extension-generated → PATT");
    }

    private void showPathSettings() {
        JFileChooser chooser = new JFileChooser(store.getBasePath());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setDialogTitle("Select PayloadsAllTheThings directory");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            String path = chooser.getSelectedFile().getAbsolutePath();
            store.setBasePath(path);
            store.load();
            populateTree();
            api.persistence().preferences().setString("patt_path", path);
        }
    }

    // ── README loading ───────────────────────────────────────────────────────
    private void loadReadme(String category) {
        File readme = new File(store.getBasePath(), category + File.separator + "README.md");
        if (!readme.exists()) {
            readmePane.setText("<html><body style='font-family:sans-serif;color:#888;padding:8px'>No README.md for this category</body></html>");
            return;
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(readme), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            readmePane.setText(mdToHtml(sb.toString()));
            readmePane.setCaretPosition(0);
        } catch (IOException e) {
            readmePane.setText("<html><body>Error reading README</body></html>");
        }
    }

    // Minimal markdown → HTML converter
    private String mdToHtml(String md) {
        StringBuilder html = new StringBuilder("<html><body style='font-family:sans-serif;font-size:12px;padding:8px;line-height:1.5'>");
        boolean inCode = false;
        for (String line : md.split("\n", -1)) {
            if (line.startsWith("```")) {
                if (!inCode) { html.append("<pre style='background:#f4f4f4;padding:4px;border-radius:3px'>"); inCode = true; }
                else         { html.append("</pre>"); inCode = false; }
                continue;
            }
            if (inCode) {
                html.append(esc(line)).append('\n');
                continue;
            }
            if (line.startsWith("### ")) {
                html.append("<h3 style='margin:4px 0'>").append(esc(line.substring(4))).append("</h3>");
            } else if (line.startsWith("## ")) {
                html.append("<h2 style='margin:6px 0'>").append(esc(line.substring(3))).append("</h2>");
            } else if (line.startsWith("# ")) {
                html.append("<h1 style='margin:6px 0'>").append(esc(line.substring(2))).append("</h1>");
            } else if (line.startsWith("- ") || line.startsWith("* ")) {
                html.append("<li>").append(inlineFormat(esc(line.substring(2)))).append("</li>");
            } else if (line.trim().isEmpty()) {
                html.append("<br>");
            } else {
                html.append("<p style='margin:2px 0'>").append(inlineFormat(esc(line))).append("</p>");
            }
        }
        html.append("</body></html>");
        return html.toString();
    }

    private String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String inlineFormat(String s) {
        // **bold**, `code`
        s = s.replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>");
        s = s.replaceAll("`(.+?)`", "<code style='background:#f0f0f0;padding:1px 3px'>$1</code>");
        return s;
    }

    // ── Helpers ──────────────────────────────────────────────────────────────
    private static String fmt(int n) {
        return NumberFormat.getInstance().format(n);
    }

    // ── Tree node model ───────────────────────────────────────────────────────
    static class PayloadNode {
        final String name;
        final int count;
        final boolean isFile;

        PayloadNode(String name, int count, boolean isFile) {
            this.name = name;
            this.count = count;
            this.isFile = isFile;
        }

        @Override
        public String toString() {
            return name + "  (" + NumberFormat.getInstance().format(count) + ")";
        }
    }

    // ── Custom tree renderer ─────────────────────────────────────────────────
    static class CountTreeCellRenderer extends DefaultTreeCellRenderer {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel,
                                                       boolean expanded, boolean leaf, int row, boolean hasFocus) {
            super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus);
            Object userObj = ((DefaultMutableTreeNode) value).getUserObject();
            if (userObj instanceof PayloadNode) {
                PayloadNode node = (PayloadNode) userObj;
                setText(node.toString());
                if (node.isFile) {
                    setFont(getFont().deriveFont(Font.PLAIN));
                    setForeground(sel ? Color.WHITE : Color.DARK_GRAY);
                } else {
                    setFont(getFont().deriveFont(Font.BOLD));
                }
            }
            return this;
        }
    }
}

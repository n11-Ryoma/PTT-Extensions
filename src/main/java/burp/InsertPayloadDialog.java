package burp;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.core.Range;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.ui.contextmenu.MessageEditorHttpRequestResponse;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.*;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Modal dialog for right-click "Insert Payload (PATT)…" in Repeater / Interceptor.
 *
 * The caller must capture editor.selectionOffsets() BEFORE opening this dialog
 * and pass it as savedSelection — the selection is lost once the dialog steals focus.
 */
public class InsertPayloadDialog extends JDialog {

    private final PayloadStore store;
    private final MessageEditorHttpRequestResponse editor;
    private final Optional<Range> savedSelection;  // captured before dialog opened
    private final MontoyaApi api;

    private JTextField searchField;
    private JTree categoryTree;
    private DefaultTreeModel treeModel;
    private JList<String> payloadList;
    private DefaultListModel<String> payloadListModel;
    private JLabel statusLabel;
    private JCheckBox urlEncodeCheck;

    public InsertPayloadDialog(Window owner, PayloadStore store,
                               MessageEditorHttpRequestResponse editor,
                               Optional<Range> savedSelection,
                               MontoyaApi api) {
        super(owner, "Insert Payload — PayloadsAllTheThings", ModalityType.APPLICATION_MODAL);
        this.store = store;
        this.editor = editor;
        this.savedSelection = savedSelection;
        this.api = api;
        buildUI();
        setSize(880, 560);
        setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(() -> searchField.requestFocusInWindow());
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout(4, 4));
        root.setBorder(new EmptyBorder(8, 8, 8, 8));
        setContentPane(root);

        // ── Search ─────────────────────────────────────────────────────
        JPanel topPanel = new JPanel(new BorderLayout(6, 0));
        searchField = new JTextField();
        JButton clearBtn = new JButton("✕");
        clearBtn.setPreferredSize(new Dimension(28, 24));
        clearBtn.addActionListener(e -> {
            searchField.setText("");
            payloadListModel.clear();
            statusLabel.setText(" ");
        });
        topPanel.add(new JLabel("  Search: "), BorderLayout.WEST);
        topPanel.add(searchField, BorderLayout.CENTER);
        topPanel.add(clearBtn, BorderLayout.EAST);
        root.add(topPanel, BorderLayout.NORTH);

        // ── Tree ───────────────────────────────────────────────────────
        DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode("root");
        treeModel = new DefaultTreeModel(rootNode);
        categoryTree = new JTree(treeModel);
        categoryTree.setRootVisible(false);
        categoryTree.setShowsRootHandles(true);
        categoryTree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        categoryTree.setCellRenderer(new PayloadPanel.CountTreeCellRenderer());
        populateTree();

        categoryTree.addTreeSelectionListener(e -> {
            TreePath path = categoryTree.getSelectionPath();
            if (path == null) return;
            Object obj = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (!(obj instanceof PayloadPanel.PayloadNode)) return;
            PayloadPanel.PayloadNode node = (PayloadPanel.PayloadNode) obj;
            DefaultMutableTreeNode treeNode = (DefaultMutableTreeNode) path.getLastPathComponent();
            DefaultMutableTreeNode parent = (DefaultMutableTreeNode) treeNode.getParent();

            if (node.isFile && parent != null) {
                Object parentObj = parent.getUserObject();
                if (parentObj instanceof PayloadPanel.PayloadNode) {
                    showPayloads(store.getPayloads(((PayloadPanel.PayloadNode) parentObj).name, node.name));
                }
            } else {
                List<String> all = new ArrayList<>();
                store.getFiles(node.name).values().forEach(all::addAll);
                showPayloads(all);
            }
        });

        JScrollPane treeScroll = new JScrollPane(categoryTree);
        treeScroll.setBorder(BorderFactory.createTitledBorder("Categories"));
        treeScroll.setPreferredSize(new Dimension(240, 0));

        // ── Payload list ───────────────────────────────────────────────
        payloadListModel = new DefaultListModel<>();
        payloadList = new JList<>(payloadListModel);
        payloadList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        payloadList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        payloadList.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) doInsert();
            }
        });

        JScrollPane payloadScroll = new JScrollPane(payloadList);
        payloadScroll.setBorder(BorderFactory.createTitledBorder("Payloads  (double-click to insert)"));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, treeScroll, payloadScroll);
        split.setDividerLocation(245);
        split.setResizeWeight(0.28);
        root.add(split, BorderLayout.CENTER);

        // ── Bottom ─────────────────────────────────────────────────────
        JPanel bottom = new JPanel(new BorderLayout(4, 4));

        // Insertion position indicator
        String posInfo = savedSelection
            .map(r -> "Insert at: " + r.startIndexInclusive()
                + (r.endIndexExclusive() > r.startIndexInclusive()
                   ? "–" + r.endIndexExclusive() + "  (replaces selection)"
                   : "  (cursor position)"))
            .orElse("Insert at: end of request  ⚠ no selection captured");
        JLabel posLabel = new JLabel("  " + posInfo);
        posLabel.setFont(posLabel.getFont().deriveFont(Font.ITALIC, 11f));
        posLabel.setForeground(savedSelection.isPresent() ? new Color(0, 120, 0) : Color.ORANGE.darker());

        // Options + buttons row
        JPanel optRow = new JPanel(new BorderLayout(8, 0));
        urlEncodeCheck = new JCheckBox("URL encode payload  (%XX)");
        urlEncodeCheck.setToolTipText("Percent-encode all non-unreserved characters before inserting");

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        statusLabel = new JLabel(" ");
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.ITALIC, 11f));
        JButton cancelBtn = new JButton("Cancel");
        cancelBtn.addActionListener(e -> dispose());
        JButton insertBtn = new JButton("Insert");
        insertBtn.addActionListener(e -> doInsert());
        getRootPane().setDefaultButton(insertBtn);
        btnRow.add(statusLabel);
        btnRow.add(cancelBtn);
        btnRow.add(insertBtn);

        optRow.add(urlEncodeCheck, BorderLayout.WEST);
        optRow.add(btnRow, BorderLayout.EAST);

        bottom.add(posLabel, BorderLayout.NORTH);
        bottom.add(optRow, BorderLayout.SOUTH);
        root.add(bottom, BorderLayout.SOUTH);

        // Escape to close
        KeyStroke esc = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(esc, "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { dispose(); }
        });

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { doSearch(); }
            @Override public void removeUpdate(DocumentEvent e) { doSearch(); }
            @Override public void changedUpdate(DocumentEvent e) { doSearch(); }
        });
    }

    private void populateTree() {
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) treeModel.getRoot();
        root.removeAllChildren();
        for (String category : store.getCategories()) {
            Map<String, List<String>> files = store.getFiles(category);
            int total = files.values().stream().mapToInt(List::size).sum();
            DefaultMutableTreeNode catNode = new DefaultMutableTreeNode(
                new PayloadPanel.PayloadNode(category, total, false));
            for (Map.Entry<String, List<String>> e : files.entrySet()) {
                catNode.add(new DefaultMutableTreeNode(
                    new PayloadPanel.PayloadNode(e.getKey(), e.getValue().size(), true)));
            }
            root.add(catNode);
        }
        treeModel.reload();
    }

    private void showPayloads(List<String> payloads) {
        payloadListModel.clear();
        payloads.forEach(payloadListModel::addElement);
        statusLabel.setText("  " + NumberFormat.getInstance().format(payloads.size()) + " payloads");
    }

    private void doSearch() {
        String q = searchField.getText().trim();
        if (q.isEmpty()) { payloadListModel.clear(); statusLabel.setText(" "); return; }
        List<PayloadStore.SearchResult> results = store.search(q);
        payloadListModel.clear();
        results.forEach(r -> payloadListModel.addElement(r.payload));
        statusLabel.setText("  " + results.size() + " results" + (results.size() >= 500 ? " (capped)" : ""));
    }

    private void doInsert() {
        String raw = payloadList.getSelectedValue();
        if (raw == null) { statusLabel.setText("  Select a payload first"); return; }

        String payload = urlEncodeCheck.isSelected() ? percentEncode(raw) : raw;

        try {
            HttpRequest request = editor.requestResponse().request();
            byte[] reqBytes  = request.toByteArray().getBytes();
            byte[] payBytes  = payload.getBytes(StandardCharsets.UTF_8);

            // Use the selection that was captured when the context menu was clicked
            int start = savedSelection.map(Range::startIndexInclusive).orElse(reqBytes.length);
            int end   = savedSelection.map(Range::endIndexExclusive).orElse(start);

            // Clamp to valid range
            start = Math.max(0, Math.min(start, reqBytes.length));
            end   = Math.max(start, Math.min(end, reqBytes.length));

            ByteArrayOutputStream baos = new ByteArrayOutputStream(reqBytes.length + payBytes.length);
            baos.write(reqBytes, 0, start);
            baos.write(payBytes);
            baos.write(reqBytes, end, reqBytes.length - end);

            editor.setRequest(HttpRequest.httpRequest(
                request.httpService(), ByteArray.byteArray(baos.toByteArray())
            ));
            dispose();

        } catch (Exception ex) {
            api.logging().logToError("Insert failed: " + ex.getMessage());
            statusLabel.setText("  Error: " + ex.getMessage());
        }
    }

    /**
     * Percent-encodes all bytes except RFC 3986 unreserved characters (A-Z a-z 0-9 - _ . ~).
     * Safe for query parameter values, path segments, header values, etc.
     */
    private static String percentEncode(String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(bytes.length * 3);
        for (byte b : bytes) {
            int v = b & 0xFF;
            if (isUnreserved(v)) {
                sb.append((char) v);
            } else {
                sb.append(String.format("%%%02X", v));
            }
        }
        return sb.toString();
    }

    private static boolean isUnreserved(int c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
            || (c >= '0' && c <= '9')
            || c == '-' || c == '_' || c == '.' || c == '~';
    }
}

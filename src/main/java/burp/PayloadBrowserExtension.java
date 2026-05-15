package burp;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import burp.api.montoya.ui.contextmenu.ContextMenuItemsProvider;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PayloadBrowserExtension implements BurpExtension {

    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("PATT Payload Browser");

        // Load saved path or default
        String saved = api.persistence().preferences().getString("patt_path");
        String pattPath = (saved != null && !saved.isBlank())
                ? saved
                : System.getProperty("user.home") + "/Desktop/+Acts/BurpExtensions/PayloadsAllTheThings";

        PayloadStore store = new PayloadStore(pattPath);
        store.load();

        PayloadPanel panel = new PayloadPanel(store, api);

        // Register suite tab
        api.userInterface().registerSuiteTab("PATT", panel);

        // Register context menu for Repeater / Interceptor editors
        api.userInterface().registerContextMenuItemsProvider(new ContextMenuItemsProvider() {
            @Override
            public List<Component> provideMenuItems(burp.api.montoya.ui.contextmenu.ContextMenuEvent event) {
                List<Component> items = new ArrayList<>();
                event.messageEditorRequestResponse().ifPresent(editor -> {
                    JMenuItem item = new JMenuItem("Insert Payload (PATT)…");
                    item.addActionListener(e -> {
                        // Capture selection NOW — before the dialog steals focus and clears it
                        Optional<burp.api.montoya.core.Range> savedSelection = editor.selectionOffsets();
                        SwingUtilities.invokeLater(() -> {
                            Window owner = SwingUtilities.getWindowAncestor(panel);
                            new InsertPayloadDialog(owner, store, editor, savedSelection, api).setVisible(true);
                        });
                    });
                    items.add(item);
                });
                return items;
            }
        });

        // Register Intruder payload generator provider
        api.intruder().registerPayloadGeneratorProvider(
                new PattPayloadGeneratorProvider(panel, api));

        api.logging().logToOutput("[PATT] Loaded " + store.getTotalPayloadCount()
                + " payloads from " + store.getCategoryCount() + " categories → " + pattPath);
    }
}

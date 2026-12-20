package de.litematiccatalog.gui;

import de.litematiccatalog.catalog.CatalogConfig;
import fi.dy.masa.malilib.gui.*;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;

public final class CatalogSettingsScreen extends GuiBase {
    private static final String[] SOURCES = {"TMC Catalogue", "TheySix", "MineMev",
            "Abfielder", "SchemStudio", "BuildSchematics"};
    private final CatalogConfig config;
    private boolean dirty;
    public CatalogSettingsScreen(CatalogConfig config) {
        this.config = config;
        title = "Litematic Catalog Settings";
    }
    @Override public void initGui() {
        super.initGui();
        int y = 33;
        for (String source : SOURCES) {
            addButton(new ButtonGeneric(12, y, 170, 20,
                    (config.enabled(source) ? "[ON] " : "[OFF] ") + source),
                    (b, m) -> { config.toggleSource(source); dirty = true; });
            y += 24;
        }
        var folder = new GuiTextFieldGeneric(12, y + 22, Math.max(100, getScreenWidth() - 24), 20, font);
        folder.setValue(config.downloadFolder());
        addTextField(folder, f -> {
            config.setDownloadFolder(f.getValue());
            return true;
        });
        addButton(new ButtonGeneric(getScreenWidth() - 60, getScreenHeight() - 26, 48, 20, "Back"),
                (b, m) -> onClose());
    }
    @Override protected void drawContents(GuiContext ctx, int mx, int my, float delta) {
        if (dirty) { dirty = false; initGui(); }
        drawString(ctx, "Download folder (empty = Litematica schematics)", 12, 176, COLOR_WHITE);
        drawString(ctx, "All current sources are public. No API key is needed.", 12, 226, 0xFFAAAAAA);
        drawString(ctx, "Changes to sources take effect after Refresh.", 12, 240, 0xFFAAAAAA);
    }
}

package de.litematiccatalog.gui;

import de.litematiccatalog.catalog.*;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.MouseButtonEvent;

import java.awt.Desktop;
import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;

public final class CatalogScreen extends GuiBase {
    private static final Path CACHE = FabricLoader.getInstance().getConfigDir().resolve("litematic-catalog");
    private static final CatalogService SERVICE = new CatalogService(CACHE.resolve("cache"));
    private static final PreviewService PREVIEWS = new PreviewService(CACHE.resolve("previews"));
    private static final String[] SOURCES = {"All", "TMC Catalogue", "TheySix", "MineMev",
            "Abfielder", "SchemStudio", "BuildSchematics"};
    private static final int TOP = 55, GAP = 7, TILE_HEIGHT = 122;
    private final CatalogTextures textures = new CatalogTextures(PREVIEWS);
    private List<CatalogEntry> entries = List.of(), filtered = List.of();
    private List<String> categories = List.of();
    private CatalogEntry selected;
    private CompletableFuture<CatalogService.Result> loading;
    private CompletableFuture<PreviewService.Info> detail;
    private CompletableFuture<Path> downloading;
    private String query = "", categoryQuery = "", category = "All categories";
    private String status = "Loading catalogues...";
    private int source, page, detailScroll;
    private boolean categoryMode, rebuild, dirty = true;

    public CatalogScreen() { title = "Litematic Catalog"; }

    @Override public void initGui() {
        super.initGui();
        rebuild = false;
        if (selected == null) {
            int width = Math.max(50, getScreenWidth() - 230);
            var search = new GuiTextFieldGeneric(12, 27, width, 20, font);
            search.setValue(categoryMode ? categoryQuery : query);
            addTextField(search, field -> {
                if (categoryMode) categoryQuery = field.getValue(); else query = field.getValue();
                page = 0; dirty = true;
                return true;
            });
        }
        dirty = true;
        if (entries.isEmpty() && loading == null) refresh();
        controls();
    }

    private void refresh() {
        if (loading != null) return;
        status = "Loading catalogues...";
        loading = SERVICE.load();
    }

    private int columns() { return Math.clamp((getScreenWidth() - 24) / 170, 1, 7); }
    private int rows() { return Math.max(1, (getScreenHeight() - TOP - 49 + GAP) / (TILE_HEIGHT + GAP)); }
    private int pageSize() { return columns() * rows(); }
    private int tileWidth() { return (getScreenWidth() - 24 - (columns() - 1) * GAP) / columns(); }
    private List<String> types(CatalogEntry e) {
        if (e.source().equals("TMC Catalogue") && e.subtitle() != null) {
            String names = e.subtitle().split(" · ", 2)[0];
            if (!names.isBlank()) return Arrays.asList(names.split(", "));
        }
        return List.of(e.category());
    }
    private int pages() {
        int size = categoryMode ? categories.size() : filtered.size();
        return Math.max(1, (size + pageSize() - 1) / pageSize());
    }
    private void controls() {
        dirty = false;
        clearButtons();
        if (selected != null) {
            int y = getScreenHeight() - 26;
            var download = new ButtonGeneric(12, y, 80, 20, "Download");
            download.setEnabled(downloading == null && !selected.source().equals("SchemStudio")
                    && !selected.source().equals("BuildSchematics"));
            addButton(download, (b, m) -> download());
            addButton(new ButtonGeneric(97, y, 72, 20, "Website"), (b, m) -> openWebsite());
            addButton(new ButtonGeneric(getScreenWidth() - 72, y, 60, 20, "Back"),
                    (b, m) -> { selected = null; detail = null; rebuild = true; });
            return;
        }
        int right = getScreenWidth() - 12;
        int sw = Math.max(78, getStringWidth(SOURCES[source]) + 12);
        addButton(new ButtonGeneric(right - sw, 27, sw, 20, SOURCES[source]), (b, m) -> {
            source = (source + 1) % SOURCES.length;
            category = "All categories"; page = 0; dirty = true;
        });
        String label = categoryMode ? "Cancel" : "Categories";
        int cw = 94;
        addButton(new ButtonGeneric(right - sw - cw - 4, 27, cw, 20, label), (b, m) -> {
            categoryMode = !categoryMode; categoryQuery = ""; page = 0; rebuild = true;
        });
        String cat = category.equals("All categories") ? "All categories" : category;
        if (!categoryMode) {
            addButton(new ButtonGeneric(12, getScreenHeight() - 26, 24, 20, "<"),
                    (b, m) -> turn(-1));
            addButton(new ButtonGeneric(40, getScreenHeight() - 26, 24, 20, ">"),
                    (b, m) -> turn(1));
            addButton(new ButtonGeneric(69, getScreenHeight() - 26, 62, 20, "Refresh"), (b, m) -> refresh());
        } else {
            addButton(new ButtonGeneric(12, getScreenHeight() - 26, 24, 20, "<"), (b, m) -> turn(-1));
            addButton(new ButtonGeneric(40, getScreenHeight() - 26, 24, 20, ">"), (b, m) -> turn(1));
        }
        addButton(new ButtonGeneric(getScreenWidth() - 60, getScreenHeight() - 26, 48, 20, "Back"),
                (b, m) -> { if (categoryMode) { categoryMode = false; page = 0; rebuild = true; } else onClose(); });
        filtered = entries.stream().filter(e -> (source == 0 || e.source().equals(SOURCES[source]))
                && (cat.equals("All categories") || types(e).contains(cat))
                && (query.isBlank() || e.searchText().contains(query.strip().toLowerCase(Locale.ROOT)))).toList();
        var counts = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
        for (var e : entries) if (source == 0 || e.source().equals(SOURCES[source]))
            for (String type : types(e)) counts.merge(type, 1, Integer::sum);
        categories = new ArrayList<>();
        if (categoryQuery.isBlank() || "all categories".contains(categoryQuery.toLowerCase(Locale.ROOT)))
            categories.add("All categories");
        counts.keySet().stream().filter(c -> c.toLowerCase(Locale.ROOT).contains(categoryQuery.strip().toLowerCase(Locale.ROOT)))
                .forEach(categories::add);
        page = Math.clamp(page, 0, pages() - 1);
    }

    private void turn(int direction) {
        page = Math.clamp(page + direction, 0, pages() - 1);
        dirty = true;
    }
    private int tileX(int n) { return 12 + n % columns() * (tileWidth() + GAP); }
    private int tileY(int n) { return TOP + n / columns() * (TILE_HEIGHT + GAP); }
    private int visibleCount() {
        return Math.max(0, Math.min(pageSize(), (categoryMode ? categories.size() : filtered.size()) - page * pageSize()));
    }

    @Override public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick) {
        if (super.onMouseClicked(click, doubleClick)) return true;
        if (selected != null || click.input() != 0) return false;
        for (int n = 0; n < visibleCount(); n++) {
            int x = tileX(n), y = tileY(n);
            if (click.x() >= x && click.x() < x + tileWidth() && click.y() >= y && click.y() < y + TILE_HEIGHT) {
                int index = page * pageSize() + n;
                if (categoryMode) {
                    category = categories.get(index); categoryMode = false; page = 0; rebuild = true;
                } else {
                    selected = filtered.get(index); detail = PREVIEWS.details(selected);
                    detailScroll = 0; status = ""; rebuild = true;
                }
                return true;
            }
        }
        return false;
    }

    @Override public boolean onMouseScrolled(double x, double y, double horizontal, double vertical) {
        if (super.onMouseScrolled(x, y, horizontal, vertical)) return true;
        if (selected != null) {
            detailScroll = Math.max(0, detailScroll + (vertical < 0 ? 3 : -3)); return true;
        }
        if (y >= TOP && y < getScreenHeight() - 49 && vertical != 0) {
            turn(vertical < 0 ? 1 : -1); return true;
        }
        return false;
    }

    private void download() {
        if (selected == null || downloading != null) return;
        status = "Downloading...";
        downloading = SERVICE.download(selected, DataManager.getSchematicsBaseDirectory());
        dirty = true;
    }
    private void openWebsite() {
        if (selected == null) return;
        String url = selected.source().equals("TheySix") ? selected.fileUrl()
                : detail != null && detail.isDone() && !detail.isCompletedExceptionally() ? detail.join().page() : selected.pageUrl();
        try { Desktop.getDesktop().browse(URI.create(url)); }
        catch (Exception e) { status = "Could not open website"; }
    }
    private String fit(String text, int width) {
        if (getStringWidth(text) <= width) return text;
        int end = text.length();
        while (end > 0 && getStringWidth(text.substring(0, end) + "...") > width) end--;
        return text.substring(0, end) + "...";
    }
    private List<String> wrap(String text, int width) {
        var lines = new ArrayList<String>();
        String line = "";
        for (String word : text.replace('\n', ' ').split("\\s+")) {
            if (!line.isEmpty() && getStringWidth(line + " " + word) > width) {
                lines.add(line); line = "";
            }
            line = line.isEmpty() ? word : line + " " + word;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    @Override protected void drawContents(GuiContext ctx, int mx, int my, float delta) {
        if (loading != null && loading.isDone()) {
            try {
                var result = loading.join(); entries = result.entries();
                status = result.warnings().isEmpty() ? "Catalogues updated" : String.join(" | ", result.warnings());
            } catch (Exception e) { status = "Load failed: " + CatalogService.shortError(e); }
            loading = null; dirty = true;
        }
        if (downloading != null && downloading.isDone()) {
            try { status = "Saved: " + downloading.join().getFileName(); }
            catch (Exception e) { status = "Download failed: " + CatalogService.shortError(e); }
            downloading = null; dirty = true;
        }
        if (rebuild) initGui();
        if (dirty) controls();
        if (selected != null) { drawDetail(ctx); return; }
        var g = ctx.getGuiGraphics();
        for (int n = 0; n < visibleCount(); n++) {
            int x = tileX(n), y = tileY(n), w = tileWidth(), index = page * pageSize() + n;
            boolean hover = mx >= x && mx < x + w && my >= y && my < y + TILE_HEIGHT;
            g.fill(x, y, x + w, y + TILE_HEIGHT, hover ? 0xFF91B5D2 : 0xFF555B61);
            g.fill(x + 1, y + 1, x + w - 1, y + TILE_HEIGHT - 1, hover ? 0xFF303C46 : 0xFF25292D);
            if (categoryMode) {
                String name = categories.get(index);
                CategoryIcons.draw(ctx, name, x + 8, y + 23);
                drawString(ctx, fit(name, w - 16), x + 8, y + 47, COLOR_WHITE);
                long count = entries.stream().filter(e -> (source == 0 || e.source().equals(SOURCES[source]))
                        && (name.equals("All categories") || types(e).contains(name))).count();
                drawString(ctx, count + " designs", x + 8, y + 63, 0xFFAAAAAA);
                continue;
            }
            CatalogEntry e = filtered.get(index);
            int imageHeight = 75;
            drawImage(ctx, e, x + 3, y + 3, w - 6, imageHeight);
            var info = textures.info(e);
            String title = info == null ? e.title() : info.title();
            var lines = wrap(title, w - 12);
            for (int j = 0; j < Math.min(2, lines.size()); j++)
                drawString(ctx, fit(lines.get(j), w - 12), x + 6, y + 81 + j * 10, COLOR_WHITE);
            CategoryIcons.draw(ctx, e.category(), x + 5, y + 104);
            drawString(ctx, fit(e.category() + "  |  " + e.source(), w - 31), x + 25, y + 110, 0xFFAAAAAA);
        }
        String count = (categoryMode ? categories.size() + " categories" : filtered.size() + " designs  |  " + category)
                + "  |  Page " + (page + 1) + "/" + pages();
        drawString(ctx, fit(count, getScreenWidth() - 24), 12, getScreenHeight() - 43, COLOR_WHITE);
        drawString(ctx, fit(status, Math.max(20, getScreenWidth() - 210)), 140, getScreenHeight() - 20, 0xFFAAAAAA);
    }

    private void drawImage(GuiContext ctx, CatalogEntry e, int x, int y, int w, int h) {
        var g = ctx.getGuiGraphics();
        g.fill(x, y, x + w, y + h, 0xFF161A1E);
        var id = textures.texture(e);
        if (id != null) {
            float scale = Math.min((float) w / id.width(), (float) h / id.height());
            int iw = Math.max(1, (int) (id.width() * scale)), ih = Math.max(1, (int) (id.height() * scale));
            int ix = x + (w - iw) / 2, iy = y + (h - ih) / 2;
            g.blit(id.id(), ix, iy, ix + iw, iy + ih, 0, 1, 0, 1);
        }
        else {
            String text = textures.finished(e) ? "No preview" : "Loading...";
            drawString(ctx, text, x + Math.max(3, (w - getStringWidth(text)) / 2), y + h / 2 - 4, 0xFF888888);
        }
    }

    private void drawDetail(GuiContext ctx) {
        int width = getScreenWidth(), height = getScreenHeight();
        var info = detail != null && detail.isDone() && !detail.isCompletedExceptionally() ? detail.join() : null;
        String title = info == null ? selected.title() : info.title();
        String desc = info == null ? selected.description() : info.description();
        int imageW = Math.max(80, Math.min(300, width / 3));
        int imageH = Math.min(160, Math.max(60, height - 108));
        drawImage(ctx, selected, 12, 32, imageW, imageH);
        int x = imageW + 24, available = Math.max(30, width - x - 12);
        int y = 33;
        for (String line : wrap(title, available)) {
            if (y > height - 75) break;
            drawString(ctx, fit(line, available), x, y, COLOR_WHITE); y += 11;
        }
        CategoryIcons.draw(ctx, selected.category(), x, y + 1);
        drawString(ctx, fit(selected.category() + "  |  " + selected.source(), available - 20), x + 20, y + 5, 0xFFAAAAAA);
        y += 24;
        if (desc == null || desc.isBlank()) desc = detail != null && !detail.isDone() ? "Loading description..." : "No description available.";
        var lines = new ArrayList<String>();
        addField(lines, "Version", selected.version(), available);
        addField(lines, "Rates / products", selected.rates(), available);
        addField(lines, "Difficulty", selected.difficulty(), available);
        addField(lines, "Tags", selected.tags(), available);
        lines.add("");
        lines.add("Description");
        lines.addAll(wrap(desc, available));
        if (info != null && info.details() != null && !info.details().isBlank()) {
            lines.add("");
            for (String section : info.details().split("\n")) lines.addAll(wrap(section, available));
        }
        int visible = Math.max(1, (height - 50 - y) / 11);
        detailScroll = Math.clamp(detailScroll, 0, Math.max(0, lines.size() - visible));
        for (int i = detailScroll; i < Math.min(lines.size(), detailScroll + visible); i++, y += 11)
            drawString(ctx, lines.get(i), x, y, COLOR_WHITE);
        drawString(ctx, fit(status, width - 190), 176, height - 20, 0xFFAAAAAA);
    }

    private void addField(List<String> lines, String label, String value, int width) {
        if (value != null && !value.isBlank()) lines.addAll(wrap(label + ": " + value, width));
    }

    @Override public void removed() {
        textures.close();
        super.removed();
    }
}

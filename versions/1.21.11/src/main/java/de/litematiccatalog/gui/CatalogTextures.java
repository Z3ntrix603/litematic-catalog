package de.litematiccatalog.gui;

import com.mojang.blaze3d.platform.NativeImage;
import de.litematiccatalog.catalog.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.concurrent.CompletableFuture;

final class CatalogTextures implements AutoCloseable {
    record Texture(Identifier id, int width, int height) {}
    private static long next;
    private static final class Slot {
        final CompletableFuture<PreviewService.Preview> future;
        PreviewService.Info info;
        Texture texture;
        boolean finished;
        Slot(CompletableFuture<PreviewService.Preview> future) { this.future = future; }
    }
    private final PreviewService service;
    private final Map<String, Slot> slots = new LinkedHashMap<>(32, .75f, true);

    CatalogTextures(PreviewService service) { this.service = service; }

    private Slot slot(CatalogEntry entry) {
        String key = entry.source() + ":" + entry.id();
        Slot slot = slots.get(key);
        if (slot == null) {
            if (slots.size() >= 96) {
                var it = slots.entrySet().iterator();
                release(it.next().getValue());
                it.remove();
            }
            slot = new Slot(service.preview(entry));
            slots.put(key, slot);
        }
        if (!slot.finished && slot.future.isDone()) {
            slot.finished = true;
            try {
                var preview = slot.future.join();
                slot.info = preview.info();
                if (preview.png().length > 0) {
                    NativeImage pixels = NativeImage.read(new ByteArrayInputStream(preview.png()));
                    var texture = new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Schematic preview", pixels);
                    var id = Identifier.fromNamespaceAndPath("litematic_catalog", "preview/" + (++next));
                    slot.texture = new Texture(id, pixels.getWidth(), pixels.getHeight());
                    Minecraft.getInstance().getTextureManager().register(id, texture);
                }
            } catch (Exception ignored) {}
        }
        return slot;
    }

    Texture texture(CatalogEntry entry) { return slot(entry).texture; }
    PreviewService.Info info(CatalogEntry entry) { return slot(entry).info; }
    boolean finished(CatalogEntry entry) { return slot(entry).finished; }

    private void release(Slot slot) {
        slot.future.cancel(false);
        if (slot.texture != null) Minecraft.getInstance().getTextureManager().release(slot.texture.id());
    }
    @Override public void close() {
        slots.values().forEach(this::release);
        slots.clear();
    }
}

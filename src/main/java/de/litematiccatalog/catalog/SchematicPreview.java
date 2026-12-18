package de.litematiccatalog.catalog;

import net.minecraft.nbt.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;

/** A lightweight top view of the actual blocks in a .litematic file. */
final class SchematicPreview {
    static byte[] render(byte[] compressed) throws IOException {
        CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(compressed), NbtAccounter.create(256L * 1024 * 1024));
        CompoundTag regions = root.getCompoundOrEmpty("Regions");
        if (regions.isEmpty()) throw new IOException("No schematic regions");
        CompoundTag region = regions.getCompoundOrEmpty(regions.keySet().iterator().next());
        CompoundTag size = region.getCompoundOrEmpty("Size");
        int sx = Math.abs(size.getIntOr("x", size.getIntOr("X", 0)));
        int sy = Math.abs(size.getIntOr("y", size.getIntOr("Y", 0)));
        int sz = Math.abs(size.getIntOr("z", size.getIntOr("Z", 0)));
        if (sx < 1 || sy < 1 || sz < 1 || (long) sx * sy * sz > 30_000_000L)
            throw new IOException("Unsupported schematic dimensions");
        ListTag palette = region.getListOrEmpty("BlockStatePalette");
        long[] states = region.getLongArray("BlockStates").orElseThrow(() -> new IOException("No block states"));
        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, palette.size() - 1)));
        long mask = (1L << bits) - 1;
        int resolution = 256;
        var image = new BufferedImage(resolution, resolution, BufferedImage.TYPE_INT_ARGB);
        for (int pz = 0; pz < resolution; pz++) {
            int z = (int) ((long) pz * sz / resolution);
            for (int px = 0; px < resolution; px++) {
                int x = (int) ((long) px * sx / resolution);
                int color = 0xFF202830;
                for (int y = sy - 1; y >= 0; y--) {
                    long index = ((long) y * sz + z) * sx + x;
                    long bit = index * bits;
                    int slot = (int) (bit >>> 6), shift = (int) (bit & 63);
                    if (slot >= states.length) break;
                    long value = states[slot] >>> shift;
                    if (shift + bits > 64 && slot + 1 < states.length)
                        value |= states[slot + 1] << (64 - shift);
                    int id = (int) (value & mask);
                    if (id >= palette.size()) continue;
                    String name = palette.getCompoundOrEmpty(id).getStringOr("Name", "");
                    if (name.endsWith(":air") || name.endsWith("_air") || name.isBlank()) continue;
                    color = color(name, y, sy);
                    break;
                }
                image.setRGB(px, pz, color);
            }
        }
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static int color(String name, int y, int height) {
        int hash = name.hashCode();
        float hue = (hash & 0xFFFF) / 65535f;
        float brightness = .56f + .30f * y / Math.max(1, height);
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, .45f, brightness) & 0xFFFFFF);
    }
}

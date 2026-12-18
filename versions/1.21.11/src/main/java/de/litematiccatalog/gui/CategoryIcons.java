package de.litematiccatalog.gui;

import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.world.item.*;
import java.util.Locale;

final class CategoryIcons {
    static void draw(GuiContext context, String category, int x, int y) {
        String s = category.toLowerCase(Locale.ROOT);
        Item item =
                s.contains("iron") ? Items.IRON_INGOT :
                s.contains("gold") ? Items.GOLD_INGOT :
                s.contains("tree") || s.contains("wood") ? Items.OAK_LOG :
                s.contains("stone") || s.contains("cobble") ? Items.COBBLESTONE :
                s.contains("redstone") || s.contains("tnt") ? Items.REDSTONE :
                s.contains("creeper") || s.contains("gunpowder") ? Items.GUNPOWDER :
                s.contains("slime") ? Items.SLIME_BALL :
                s.contains("honey") || s.contains("bee") ? Items.HONEY_BOTTLE :
                s.contains("crop") || s.contains("wheat") || s.contains("farm") ? Items.WHEAT :
                s.contains("shulker") ? Items.SHULKER_SHELL :
                s.contains("witch") ? Items.REDSTONE :
                s.contains("obsidian") ? Items.OBSIDIAN :
                s.contains("barter") || s.contains("piglin") ? Items.GOLD_INGOT :
                s.contains("raid") ? Items.TOTEM_OF_UNDYING :
                s.contains("bamboo") ? Items.BAMBOO :
                s.contains("sugar") ? Items.SUGAR_CANE :
                s.contains("melon") ? Items.MELON_SLICE :
                s.contains("pumpkin") ? Items.PUMPKIN :
                s.contains("mob") ? Items.ROTTEN_FLESH :
                Items.CRAFTING_TABLE;
        context.getGuiGraphics().renderItem(new ItemStack(item), x, y);
    }
}

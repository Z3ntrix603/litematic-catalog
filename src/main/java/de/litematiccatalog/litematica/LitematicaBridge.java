package de.litematiccatalog.litematica;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.data.SchematicHolder;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import net.minecraft.client.Minecraft;
import java.nio.file.*;

public final class LitematicaBridge {
    private LitematicaBridge() {}

    public static void loadAndPlace(Minecraft client, Path file) {
        if (client.player == null) throw new IllegalStateException("Join a world before placing a schematic");
        if (!Files.isRegularFile(file)) throw new IllegalStateException("Downloaded file is missing");
        var schematic = SchematicHolder.getInstance().getOrLoad(file);
        if (schematic == null) throw new IllegalStateException("Litematica could not read this schematic");
        var placement = SchematicPlacement.createFor(schematic, client.player.blockPosition(),
                file.getFileName().toString(), true, true);
        DataManager.getSchematicPlacementManager().addSchematicPlacement(placement, true);
    }
}

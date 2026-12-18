package de.litematiccatalog.mixin;

import de.litematiccatalog.gui.CatalogScreen;
import fi.dy.masa.litematica.gui.GuiMainMenu;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiMainMenu.class)
public abstract class MainMenuMixin {
    @Inject(method = "initGui", at = @At("TAIL"))
    private void catalog$addButton(CallbackInfo ci) {
        GuiBase menu = (GuiBase) (Object) this;
        String label = "Online Schematics";
        int width = menu.getStringWidth(label) + 16;
        menu.addButton(new ButtonGeneric(menu.getScreenWidth() - width - 10,
                menu.getScreenHeight() - 26, width, 20, label),
                (button, mouseButton) -> GuiBase.openGui(new CatalogScreen().setParent(menu)));
    }
}

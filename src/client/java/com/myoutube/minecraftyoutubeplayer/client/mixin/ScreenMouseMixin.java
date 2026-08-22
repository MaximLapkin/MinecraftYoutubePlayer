package com.myoutube.minecraftyoutubeplayer.client.mixin;

import com.myoutube.minecraftyoutubeplayer.client.gui.MiniPlayerOverlay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenMouseMixin {

    // Рисуем мини-плеер ПОВЕРХ любого экрана (инвентарь, чат)
    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            at = @At("RETURN"))
    private void ytRenderOverlay(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        MiniPlayerOverlay.render(graphics, mouseX, mouseY);
    }
}

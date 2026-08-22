package com.myoutube.minecraftyoutubeplayer.client.mixin;

import com.myoutube.minecraftyoutubeplayer.client.gui.MiniPlayerOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenMouseMixin {

    // Рисуем мини-плеер ПОВЕРХ любого экрана (инвентарь, чат)
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At("RETURN"))
    private void ytRenderOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        MiniPlayerOverlay.render(graphics, mouseX, mouseY);
    }
}
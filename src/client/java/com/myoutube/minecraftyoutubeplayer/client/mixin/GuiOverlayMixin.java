package com.myoutube.minecraftyoutubeplayer.client.mixin;

import com.myoutube.minecraftyoutubeplayer.client.gui.MiniPlayerOverlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class GuiOverlayMixin {

    // Рисуем мини-плеер поверх HUD во время игры
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("RETURN"))
    private void ytHudOverlay(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        MiniPlayerOverlay.render(graphics, -1, -1);
    }
}
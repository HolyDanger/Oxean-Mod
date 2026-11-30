package fun.oxean.client.mixin;

import fun.oxean.client.Smoothing;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Displays riding a player follow the body yaw client-side (see Smoothing). */
@Mixin(DisplayRenderer.class)
public abstract class DisplayRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display;Lnet/minecraft/client/renderer/entity/state/DisplayEntityRenderState;F)V",
            at = @At("TAIL"))
    private void oxean$followBodyYaw(Display display, DisplayEntityRenderState state, float partialTicks, CallbackInfo ci) {
        Smoothing.apply(display, state, partialTicks);
    }
}

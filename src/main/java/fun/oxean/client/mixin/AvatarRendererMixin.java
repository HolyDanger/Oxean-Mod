package fun.oxean.client.mixin;

import fun.oxean.client.HatLayer;
import fun.oxean.client.SelfEquip;
import fun.oxean.client.TailLayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the tail layer to every player renderer (wide + slim) and fills its render state. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void oxean$addTailLayer(EntityRendererProvider.Context context, boolean slim, CallbackInfo ci) {
        AvatarRenderer<?> self = (AvatarRenderer<?>) (Object) this;
        ((LivingEntityRendererAccess) self).oxean$addLayer(new TailLayer(self));
        ((LivingEntityRendererAccess) self).oxean$addLayer(new HatLayer(self));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void oxean$extractTail(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        TailLayer.extract(entity, state);
        HatLayer.extract(entity, state);
        SelfEquip.apply(entity, state);
    }
}

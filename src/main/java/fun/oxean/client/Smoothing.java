package fun.oxean.client;

import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Item/block displays riding a player (server-side cosmetics) are turned with the player's interpolated body yaw
 * every frame instead of waiting for the server's rotation packets.
 * Idea: «Smoother Server Cosmetics» (MIT). This is an independent implementation for 26.3.
 * <p>
 * Only displays whose server yaw already roughly follows the body (within 60 degrees) are touched, so displays
 * meant to face elsewhere stay untouched. Skipped on servers that bake the yaw into the display transformation
 * (Oxean announces this with a WELCOME flag; while the handshake is pending we assume it does).
 */
public final class Smoothing {
    private static final float MAX_DIFF = 60f;

    private Smoothing() {}

    public static void apply(Display display, DisplayEntityRenderState state, float partialTicks) {
        if (!Config.get().smoothDisplays || Protocol.serverBakesYaw()) return;
        if (!(display instanceof Display.ItemDisplay) && !(display instanceof Display.BlockDisplay)) return;
        Display.RenderState rs = state.renderState;
        if (rs == null || rs.billboardConstraints() != Display.BillboardConstraints.FIXED) return;
        Entity vehicle = display.getVehicle();
        if (!(vehicle instanceof Player) || !(vehicle instanceof LivingEntity living)) return;
        if (Math.abs(Mth.wrapDegrees(display.getYRot() - living.yBodyRot)) > MAX_DIFF) return;
        state.entityYRot = Mth.rotLerp(partialTicks, living.yBodyRotO, living.yBodyRot);
    }
}

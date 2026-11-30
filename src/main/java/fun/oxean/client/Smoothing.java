package fun.oxean.client;

import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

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

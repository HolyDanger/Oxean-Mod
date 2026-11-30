package fun.oxean.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the tail item model as a layer of the player model, parented to the body bone.
 * Body space (after root + body translateAndRotate): units = blocks, 1 skin pixel = 1/16, +y down, +z backwards,
 * origin at the neck. The tail root sits on the lower back (anchorY px down, anchorZ px back) and the item model
 * (+y up, tail growing towards +z) is turned upright with a 180 degree roll, so crouching, swimming, elytra and the
 * body yaw all move the tail on the very same frame as the body.
 */
public final class TailLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    static final RenderStateDataKey<TailState> KEY = RenderStateDataKey.create(() -> "oxean_client:tail");

    static final class TailState {
        boolean active;
        Protocol.@org.jspecify.annotations.Nullable Rig rig;
        float walkSpeed;
        final ItemStackRenderState item = new ItemStackRenderState();
        final ItemStackRenderState part = new ItemStackRenderState();
        final ItemStackRenderState tip = new ItemStackRenderState();
    }

    private static final Map<Identifier, ItemStack> STACKS = new HashMap<>();

    public TailLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    /** Called at the end of AvatarRenderer#extractRenderState (render thread). */
    public static void extract(Avatar entity, AvatarRenderState state) {
        FabricRenderState fs = (FabricRenderState) (Object) state;
        TailState t = fs.getData(KEY);
        if (t == null) {
            t = new TailState();
            fs.setData(KEY, t);
        }
        t.active = false;
        if (!Protocol.nativeTails() || state.isInvisible || state.isSpectator) return;
        Identifier model = Protocol.TAILS.get(entity.getUUID());
        if (model == null) return;
        ItemStack stack = STACKS.computeIfAbsent(model, id -> {
            ItemStack s = new ItemStack(Items.PAPER);
            s.set(DataComponents.ITEM_MODEL, id);
            return s;
        });
        var resolver = Minecraft.getInstance().getItemModelResolver();
        resolver.updateForTopItem(t.item, stack, ItemDisplayContext.NONE, entity.level(), null, entity.getId());
        t.rig = null;
        Protocol.Rig rig = Protocol.RIGS.get(model);          // motion described by the server
        if (rig != null) {
            resolver.updateForTopItem(t.part, STACKS.computeIfAbsent(rig.part(), TailLayer::paper), ItemDisplayContext.NONE, entity.level(), null, entity.getId());
            resolver.updateForTopItem(t.tip, STACKS.computeIfAbsent(rig.tip(), TailLayer::paper), ItemDisplayContext.NONE, entity.level(), null, entity.getId());
            if (!t.part.isEmpty() && !t.tip.isEmpty()) t.rig = rig;
        }
        t.walkSpeed = Math.min(1f, state.walkAnimationSpeed);
        t.active = !t.item.isEmpty();
    }

    private static ItemStack paper(Identifier id) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL, id);
        return s;
    }

    /** Draws a server-described rig. type 1: arms of linked parts with a travelling wave; type 2: left/right pair. */
    private void submitRig(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, TailState t, Protocol.Rig r) {
        float time = state.ageInTicks;
        float move = t.walkSpeed;
        pose.translate(0f, r.lift() / 16f, 0f);
        if (r.type() == 2) {
            float flap = Mth.sin(time * r.speed()) * (r.wave() + r.waveMove() * move);
            float base = r.arms().length > 0 ? r.arms()[0][0] : 0f;
            for (int side = -1; side <= 1; side += 2) {
                pose.pushPose();
                pose.rotateDegrees(Axis.YP, side * (base + flap));
                pose.rotateDegrees(Axis.ZP, side * Mth.sin(time * r.speed() * 1.6f + side) * r.swing());
                pose.scale(r.scale(), r.scale(), r.scale());
                (side < 0 ? t.part : t.tip).submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                pose.popPose();
            }
            return;
        }
        for (int k = 0; k < r.arms().length; k++) {
            pose.pushPose();
            float side = r.arms()[k][0] < 0 ? -1f : 1f;
            pose.rotateDegrees(Axis.YP, r.arms()[k][0]);
            pose.rotateDegrees(Axis.XP, r.arms()[k][1]);
            float s = r.scale();
            for (int i = 0; i < r.links(); i++) {
                float ph = time * r.speed() + k * 1.9f - i * r.phase();
                pose.rotateDegrees(Axis.XP, r.bend() + Mth.sin(ph) * (r.wave() + r.waveMove() * move));
                pose.rotateDegrees(Axis.YP, Mth.sin(ph * 0.8f + k) * (r.swing() + r.swingMove() * move) * side);
                pose.pushPose();
                pose.scale(s, s, s);
                (i == r.links() - 1 ? t.tip : t.part).submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                pose.popPose();
                pose.translate(0f, 0f, r.linkLength() / 16f * s);
                s *= r.decay();
            }
            pose.popPose();
        }
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        TailState t = ((FabricRenderState) (Object) state).getData(KEY);
        if (t == null || !t.active || state.isInvisible) return;
        PlayerModel model = getParentModel();
        pose.pushPose();
        model.root().translateAndRotate(pose);
        model.body.translateAndRotate(pose);
        pose.translate(0f, Protocol.anchorY / 16f, Protocol.anchorZ / 16f);
        pose.rotateDegrees(Axis.ZP, 180f);                          // body space (+y down) -> item space (+y up)
        if (t.rig != null) {
            submitRig(pose, collector, light, state, t, t.rig);
            pose.popPose();
            return;
        }
        if (Config.get().swayAnimation) {
            float idle = Mth.sin(state.ageInTicks * Mth.TWO_PI / Protocol.swayPeriod) * Protocol.swayDegrees;
            float walk = Mth.sin(state.walkAnimationPos * 0.6662f) * Math.min(1f, state.walkAnimationSpeed) * Protocol.walkSwayDegrees;
            pose.rotateDegrees(Axis.YP, idle + walk);
            pose.rotateDegrees(Axis.XP, -Math.min(1f, state.walkAnimationSpeed) * Protocol.walkSwayDegrees * 0.5f);
        }
        float s = Protocol.scale;
        pose.scale(s, s, s);
        pose.translate(0f, Protocol.rootY / 16f, Protocol.rootZ / 16f); // model root -> pivot
        t.item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }
}

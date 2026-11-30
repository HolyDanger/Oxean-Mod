package fun.oxean.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/**
 * Cosmetic hats of every player (incl. the local player in F5). The server never sends the fake helmet to mod
 * users (nor to the wearer); it tells the mod which hat each player wears (HAT_SET) and this layer draws it on the
 * head bone exactly like the vanilla CustomHeadLayer (same transforms, HEAD display context), also over a real
 * helmet, which mod users receive as normal equipment.
 */
public final class HatLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    static final RenderStateDataKey<HatState> KEY = RenderStateDataKey.create(() -> "oxean_client:hat");

    static final class HatState {
        boolean active;
        final ItemStackRenderState item = new ItemStackRenderState();
    }

    private static final Map<Identifier, ItemStack> STACKS = new HashMap<>();

    public HatLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    /** Called at the end of AvatarRenderer#extractRenderState (render thread). */
    public static void extract(Avatar entity, AvatarRenderState state) {
        FabricRenderState fs = (FabricRenderState) (Object) state;
        HatState h = fs.getData(KEY);
        if (h == null) {
            h = new HatState();
            fs.setData(KEY, h);
        }
        h.active = false;
        if (!Protocol.welcomed || state.isInvisible || state.isSpectator) return;    // drawn over a real helmet too
        Identifier model = Protocol.HATS.get(entity.getUUID());
        if (model == null) return;
        ItemStack stack = STACKS.computeIfAbsent(model, id -> {
            ItemStack s = new ItemStack(Items.PAPER);
            s.set(DataComponents.ITEM_MODEL, id);
            return s;
        });
        Minecraft.getInstance().getItemModelResolver()
                .updateForTopItem(h.item, stack, ItemDisplayContext.HEAD, entity.level(), null, entity.getId());
        h.active = !h.item.isEmpty();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        HatState h = ((FabricRenderState) (Object) state).getData(KEY);
        if (h == null || !h.active || state.isInvisible) return;
        PlayerModel model = getParentModel();
        pose.pushPose();
        model.root().translateAndRotate(pose);
        ((HeadedModel) model).translateToHead(pose);
        CustomHeadLayer.translateToHead(pose, CustomHeadLayer.Transforms.DEFAULT);
        h.item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }
}

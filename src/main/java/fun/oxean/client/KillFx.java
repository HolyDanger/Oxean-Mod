package fun.oxean.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class KillFx {
    public record Def(Identifier part, Identifier tip, int count, float radius, int links, float linkLength,
                      float scale, float decay, float rise, float hold, float retract, float lean, float wave,
                      float speed, float spin, float sink) {}

    private record Active(Def def, double x, double y, double z, float yaw, long start) {}

    public static final Map<String, Def> DEFS = new ConcurrentHashMap<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final int MAX_ACTIVE = 24;
    private static final ItemStackRenderState PART = new ItemStackRenderState();
    private static final ItemStackRenderState TIP = new ItemStackRenderState();
    private static final int FULL_BRIGHT = 0xF000F0;

    private KillFx() {}

    static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(KillFx::render);
    }

    static void clear() {
        DEFS.clear();
        synchronized (ACTIVE) {
            ACTIVE.clear();
        }
    }

    static void play(String id, double x, double y, double z, float yaw) {
        Def d = DEFS.get(id);
        Minecraft mc = Minecraft.getInstance();
        if (d == null || mc.level == null) return;
        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
            ACTIVE.add(new Active(d, x, y, z, yaw, mc.level.getGameTime()));
        }
    }

    private static ItemStack paper(Identifier id) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL, id);
        return s;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    private static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        List<Active> list;
        synchronized (ACTIVE) {
            if (ACTIVE.isEmpty()) return;
            long now = mc.level.getGameTime();
            for (Iterator<Active> it = ACTIVE.iterator(); it.hasNext(); ) {
                Active a = it.next();
                if (now - a.start() > a.def().rise() + a.def().hold() + a.def().retract() + 2) it.remove();
            }
            list = new ArrayList<>(ACTIVE);
        }
        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        float partial = ctx.levelState().worldPartialTicks;
        PoseStack pose = ctx.poseStack();
        var resolver = mc.getItemModelResolver();
        for (Active a : list) {
            Def d = a.def();
            float age = (mc.level.getGameTime() - a.start()) + partial;
            float grow = age < d.rise() ? ease(age / Math.max(1f, d.rise()))
                    : age < d.rise() + d.hold() ? 1f
                    : 1f - ease((age - d.rise() - d.hold()) / Math.max(1f, d.retract()));
            if (grow <= 0.01f) continue;
            resolver.updateForTopItem(PART, paper(d.part()), ItemDisplayContext.NONE, mc.level, null, 0);
            resolver.updateForTopItem(TIP, paper(d.tip()), ItemDisplayContext.NONE, mc.level, null, 0);
            int shown = Math.max(1, Math.round(d.links() * grow));
            for (int k = 0; k < d.count(); k++) {
                float around = a.yaw() + k * 360f / d.count() + age * d.spin();
                double rx = -Mth.sin(around * Mth.DEG_TO_RAD) * d.radius();
                double rz = Mth.cos(around * Mth.DEG_TO_RAD) * d.radius();
                pose.pushPose();
                pose.translate(a.x() + rx - cam.x, a.y() - d.sink() / 16f - cam.y, a.z() + rz - cam.z);
                pose.rotateDegrees(Axis.YP, 180f - around);
                pose.rotateDegrees(Axis.XP, -90f + d.lean());
                float s = d.scale();
                for (int i = 0; i < shown; i++) {
                    float ph = age * d.speed() + k * 1.7f - i * 0.6f;
                    pose.rotateDegrees(Axis.XP, Mth.sin(ph) * d.wave());
                    pose.rotateDegrees(Axis.YP, Mth.cos(ph * 0.9f) * d.wave() * 0.6f);
                    pose.pushPose();
                    pose.scale(s, s, s);
                    (i == shown - 1 ? TIP : PART).submit(pose, ctx.submitNodeCollector(), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                    pose.popPose();
                    pose.translate(0f, 0f, d.linkLength() / 16f * s);
                    s *= d.decay();
                }
                pose.popPose();
            }
        }
    }
}

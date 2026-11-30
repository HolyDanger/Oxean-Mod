package fun.oxean.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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

    private record Active(Def def, double x, double y, double z, float yaw, long start, int victim,
                          double vx, double vy, double vz, double[][] bases) {}

    public static final Map<String, Def> DEFS = new ConcurrentHashMap<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final int MAX_ACTIVE = 24;
    private static final ItemStackRenderState PART = new ItemStackRenderState();
    private static final ItemStackRenderState TIP = new ItemStackRenderState();
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float BURY = 2.4f;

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

    static void play(String id, double x, double y, double z, float yaw, int victim, double vx, double vy, double vz,
                     double[][] bases) {
        Def d = DEFS.get(id);
        Minecraft mc = Minecraft.getInstance();
        if (d == null || mc.level == null) return;
        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
            ACTIVE.add(new Active(d, x, y, z, yaw, mc.level.getGameTime(), victim, vx, vy, vz, bases));
        }
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    private static float age(Active a, float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0f : (mc.level.getGameTime() - a.start()) + partial;
    }

    private static float drag(Active a, float age) {
        Def d = a.def();
        float from = d.rise() + d.hold();
        if (age < from) return 0f;
        return ease((age - from) / Math.max(1f, d.retract()));
    }

    public static void sink(Entity entity, EntityRenderState state, float partial) {
        synchronized (ACTIVE) {
            if (ACTIVE.isEmpty()) return;
            for (Active a : ACTIVE) {
                if (a.victim() != entity.getId() || a.victim() < 0) continue;
                float age = age(a, partial);
                double depth = Math.max(0, state.y - a.y()) + BURY;
                state.y -= depth * drag(a, age);
                if (drag(a, age) >= 0.999f) state.isInvisible = true;
                return;
            }
        }
    }

    private static ItemStack paper(Identifier id) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL, id);
        return s;
    }

    private static Vec3 target(Minecraft mc, Active a, float partial) {
        if (a.victim() >= 0 && mc.level != null) {
            Entity e = mc.level.getEntity(a.victim());
            if (e != null) return e.getPosition(partial).add(0, 1.2, 0);
        }
        return new Vec3(a.vx(), a.vy() + 1.2, a.vz());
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
                if (now - a.start() <= a.def().rise() + a.def().hold() + a.def().retract() + 2) continue;
                Entity v = a.victim() >= 0 ? mc.level.getEntity(a.victim()) : null;
                boolean stillDead = v instanceof net.minecraft.world.entity.LivingEntity le && le.isDeadOrDying()
                        && now - a.start() < 1200;
                if (!stillDead) it.remove();
            }
            list = new ArrayList<>(ACTIVE);
        }
        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        float partial = ctx.levelState().worldPartialTicks;
        PoseStack pose = ctx.poseStack();
        var resolver = mc.getItemModelResolver();
        for (Active a : list) {
            Def d = a.def();
            float age = age(a, partial);
            float total = d.rise() + d.hold() + d.retract();
            if (age > total) continue;
            float emerge = age < d.rise() ? ease(age / Math.max(1f, d.rise())) : 1f;
            float pull = drag(a, age);
            emerge *= 1f - 0.92f * pull;
            resolver.updateForTopItem(PART, paper(d.part()), ItemDisplayContext.NONE, mc.level, null, 0);
            resolver.updateForTopItem(TIP, paper(d.tip()), ItemDisplayContext.NONE, mc.level, null, 0);
            Vec3 t = target(mc, a, partial);
            double depth = Math.max(0, t.y - 1.2 - a.y()) + BURY;
            double ty = t.y - depth * pull;
            float chain = 0f, s0 = 1f;
            for (int i = 0; i < d.links(); i++) {
                chain += d.linkLength() / 16f * s0;
                s0 *= d.decay();
            }
            chain *= d.scale();
            for (int k = 0; k < d.count(); k++) {
                double bx, by, bz;
                if (a.bases() != null && k < a.bases().length) {
                    bx = a.bases()[k][0];
                    by = a.bases()[k][1];
                    bz = a.bases()[k][2];
                } else {
                    float around = a.yaw() + k * 360f / d.count();
                    bx = a.x() - Mth.sin(around * Mth.DEG_TO_RAD) * d.radius();
                    bz = a.z() + Mth.cos(around * Mth.DEG_TO_RAD) * d.radius();
                    by = a.y();
                }
                by -= d.sink() / 16f;
                double dx = t.x - bx, dy = ty - by, dz = t.z - bz;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                int n = d.links() <= 1 ? 1 : Mth.clamp(Math.round((float) (d.links() * dist * 1.1 / chain)), 3, 40);
                float decay = (float) Math.pow(d.decay(), (double) d.links() / n);
                float len = 0f, sl = d.scale();
                for (int i = 0; i < n; i++) {
                    len += d.linkLength() / 16f * sl;
                    sl *= decay;
                }
                float yawDeg = (float) Math.toDegrees(Math.atan2(dx, dz));
                float elev = (float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                pose.pushPose();
                pose.translate(bx - cam.x, by - cam.y, bz - cam.z);
                pose.rotateDegrees(Axis.YP, yawDeg);
                pose.rotateDegrees(Axis.XP, -elev);
                pose.translate(0f, 0f, -(1f - emerge) * len);
                float s = d.scale();
                for (int i = 0; i < n; i++) {
                    float calm = 1f - (float) i / n;
                    float ph = age * d.speed() + k * 1.7f - i * 0.6f;
                    pose.rotateDegrees(Axis.XP, Mth.sin(ph) * d.wave() * calm * 0.5f);
                    pose.rotateDegrees(Axis.YP, Mth.cos(ph * 0.9f) * d.wave() * calm * 0.3f);
                    pose.pushPose();
                    pose.scale(s, s, s);
                    (i == n - 1 ? TIP : PART).submit(pose, ctx.submitNodeCollector(), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                    pose.popPose();
                    pose.translate(0f, 0f, d.linkLength() / 16f * s);
                    s *= decay;
                }
                pose.popPose();
            }
        }
    }
}

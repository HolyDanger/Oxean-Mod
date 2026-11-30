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
                          double vx, double vy, double vz, double[][] bases, boolean[] burst) {}

    public static final Map<String, Def> DEFS = new ConcurrentHashMap<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final int MAX_ACTIVE = 24;
    private static final ItemStackRenderState PART = new ItemStackRenderState();
    private static final ItemStackRenderState TIP = new ItemStackRenderState();
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float BURY = 2.4f;
    public static volatile Float fixedAge;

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
            ACTIVE.add(new Active(d, x, y, z, yaw, mc.level.getGameTime(), victim, vx, vy, vz, bases, new boolean[d.count() + 1]));
        }
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    private static float age(Active a, float partial) {
        if (fixedAge != null) return fixedAge;
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0f : (mc.level.getGameTime() - a.start()) + partial;
    }

    private static float drag(Active a, float age) {
        Def d = a.def();
        float from = d.rise() + d.hold();
        if (age < from) return 0f;
        float t = Mth.clamp((age - from) / Math.max(1f, d.retract()), 0f, 1f);
        return t * t * (3f - 2f * t) * 0.35f + t * t * t * 0.65f;
    }

    private static float backOut(float t) {
        t = Mth.clamp(t, 0f, 1f);
        float c1 = 1.9f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static double lift(Active a, float age) {
        Def d = a.def();
        float p = Mth.clamp((age - d.rise() * 0.6f) / Math.max(1f, d.hold()), 0f, 1f);
        return 0.45 * Math.sin(p * Math.PI * 0.5);
    }

    public static void sink(Entity entity, EntityRenderState state, float partial) {
        synchronized (ACTIVE) {
            if (ACTIVE.isEmpty()) return;
            for (Active a : ACTIVE) {
                if (a.victim() != entity.getId() || a.victim() < 0) continue;
                float age = age(a, partial);
                float pull = drag(a, age);
                double depth = Math.max(0, state.y - a.y()) + BURY;
                state.y += lift(a, age) * (1 - pull) - depth * pull;
                if (age > a.def().rise() * 0.6f && pull < 0.999f) {
                    double shake = 0.05 * (1 - pull * 0.5);
                    state.x += shake * Math.sin(age * 9.7);
                    state.z += shake * Math.cos(age * 7.9);
                }
                if (pull >= 0.999f) state.isInvisible = true;
                return;
            }
        }
    }

    private static void burst(Minecraft mc, double x, double y, double z, int n) {
        if (mc.level == null) return;
        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(x, y - 0.05, z);
        var bs = mc.level.getBlockState(pos);
        if (bs.isAir()) return;
        var opt = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, bs);
        for (int i = 0; i < n; i++) {
            double vx = (Math.random() - 0.5) * 0.3, vz = (Math.random() - 0.5) * 0.3, vy = 0.15 + Math.random() * 0.25;
            mc.level.addParticle(opt, x + (Math.random() - 0.5) * 0.4, y + 0.05, z + (Math.random() - 0.5) * 0.4, vx, vy, vz);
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
                if (fixedAge != null || now - a.start() <= a.def().rise() + a.def().hold() + a.def().retract() + 2) continue;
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
            float pull = drag(a, age);
            resolver.updateForTopItem(PART, paper(d.part()), ItemDisplayContext.NONE, mc.level, null, 0);
            resolver.updateForTopItem(TIP, paper(d.tip()), ItemDisplayContext.NONE, mc.level, null, 0);
            Vec3 body = target(mc, a, partial).subtract(0, 1.2, 0).add(0, lift(a, age) * (1 - pull), 0);
            double depth = Math.max(0, body.y - a.y()) + BURY;
            double sinkBody = depth * pull;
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
                float ak = age - k * 1.3f;
                if (ak < 0) continue;
                if (!a.burst()[k] && fixedAge == null) {
                    a.burst()[k] = true;
                    burst(mc, bx, by, bz, 14);
                }
                float emerge = backOut(ak / Math.max(1f, d.rise())) * (1f - 0.97f * pull);
                if (emerge <= 0.01f) continue;
                by -= d.sink() / 16f;
                double ox = bx - body.x, oz = bz - body.z;
                double ol = Math.sqrt(ox * ox + oz * oz);
                if (ol < 1e-3) {
                    double an = Math.toRadians(a.yaw() + k * 360.0 / d.count());
                    ox = -Math.sin(an);
                    oz = Math.cos(an);
                    ol = 1;
                }
                ox /= ol;
                oz /= ol;
                double grip = 0.45 + 1.05 * ((k * 0.618034) % 1.0);
                double squeeze = 0.1 + 0.08 * Math.sin(age * 0.7 + k * 2.1);
                Vec3 p3 = new Vec3(body.x + ox * squeeze, body.y + grip - sinkBody, body.z + oz * squeeze);
                Vec3 p0 = new Vec3(bx, by, bz);
                double rise = Math.max(0.9, (p3.y - p0.y) * 0.85);
                Vec3 p1 = p0.add(0, rise, 0);
                Vec3 p2 = p3.add(ox * 0.75, 0.12, oz * 0.75);
                drawTentacle(ctx, pose, cam, d, p0, p1, p2, p3, emerge, age, k, pull);
            }
        }
    }

    private static Vec3 bez(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double u = 1 - t;
        return p0.scale(u * u * u).add(p1.scale(3 * u * u * t)).add(p2.scale(3 * u * t * t)).add(p3.scale(t * t * t));
    }

    private static void drawTentacle(LevelRenderContext ctx, PoseStack pose, Vec3 cam, Def d, Vec3 p0, Vec3 p1, Vec3 p2,
                                     Vec3 p3, float emerge, float age, int k, float pull) {
        int samples = 96;
        Vec3[] pts = new Vec3[samples + 1];
        double[] arc = new double[samples + 1];
        for (int i = 0; i <= samples; i++) {
            pts[i] = bez(p0, p1, p2, p3, (double) i / samples);
            arc[i] = i == 0 ? 0 : arc[i - 1] + pts[i].distanceTo(pts[i - 1]);
        }
        double total = arc[samples];
        double tipAt = total * emerge;
        double base = d.scale();
        double s = 0;
        int guard = 0;
        int j = 0;
        while (s < tipAt && guard++ < 80) {
            double remain = tipAt - s;
            double taper = Math.min(1.0, 0.35 + 0.65 * Math.min(1.0, remain / (total * 0.55)));
            double scale = base * taper;
            double step = d.linkLength() / 16.0 * scale * 0.82;
            boolean last = remain <= step * 1.4;
            while (j < samples - 1 && arc[j + 1] < s) j++;
            double f = arc[j + 1] - arc[j] < 1e-6 ? 0 : (s - arc[j]) / (arc[j + 1] - arc[j]);
            Vec3 dir = pts[Math.min(samples, j + 1)].subtract(pts[j]).normalize();
            Vec3 p = s > total ? pts[samples].add(pts[samples].subtract(pts[samples - 1]).normalize().scale(s - total))
                    : pts[j].lerp(pts[j + 1], Mth.clamp(f, 0, 1));
            double u = Mth.clamp(s / Math.max(0.05, tipAt), 0, 1);
            double amp = d.wave() / 100.0 * Math.sin(Math.PI * u) * (1 - 0.6 * pull);
            double ph = age * d.speed() * 2.2 + k * 1.7 - s * 4.5;
            double hx = -dir.z, hz = dir.x, hl = Math.max(1e-4, Math.sqrt(hx * hx + hz * hz));
            hx /= hl;
            hz /= hl;
            Vec3 up = new Vec3(dir.y * hz * -1 + 0, dir.z * hx - dir.x * hz, dir.y * hx).normalize();
            p = p.add(hx * amp * Math.sin(ph), 0, hz * amp * Math.sin(ph)).add(up.scale(amp * 0.6 * Math.cos(ph * 1.3)));
            scale *= 1.0 + 0.09 * Math.sin(age * 0.55 - s * 6 + k);
            float yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
            float pitch = (float) Math.toDegrees(Math.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z)));
            pose.pushPose();
            pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            pose.rotateDegrees(Axis.YP, yaw);
            pose.rotateDegrees(Axis.XP, -pitch);
            float sc = (float) scale;
            pose.scale(sc, sc, sc);
            (last ? TIP : PART).submit(pose, ctx.submitNodeCollector(), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
            if (last) break;
            s += step;
        }
    }
}

package fun.oxean.client.test;

import fun.oxean.client.KillFx;
import fun.oxean.client.Protocol;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class KillFxRenderTest implements FabricClientGameTest {
    private static Identifier id(String p) {
        return Identifier.fromNamespaceAndPath("oxean", p);
    }

    private static double[][] ring(double x, double y, double z, int n, double r) {
        double[][] b = new double[n][];
        for (int k = 0; k < n; k++) {
            double a = Math.toRadians(k * 360.0 / n);
            b[k] = new double[]{x - Math.sin(a) * r, y, z + Math.cos(a) * r};
        }
        return b;
    }

    private static double[][] sides(double x, double top, double z, int n) {
        double[][] b = new double[n][];
        double bx = Math.floor(x) + 0.5, bz = Math.floor(z) + 0.5;
        for (int k = 0; k < n; k++) {
            double a = Math.toRadians(k * 360.0 / n);
            double ox = -Math.sin(a), oz = Math.cos(a), m = Math.max(Math.abs(ox), Math.abs(oz));
            b[k] = new double[]{bx + ox / m * 0.55, top - 0.6 + 1.0, bz + oz / m * 0.55};
        }
        return b;
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            sp.getConnection().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("tp @a 0.5 ~ 0.5 0 10");
            ctx.waitTicks(10);
            String m = "execute at @p run summon minecraft:mannequin ";
            String nbt = ",immovable:1b,hide_description:1b}";
            sp.getServer().runCommand("execute at @p run fill ~-4 ~ ~7 ~-4 ~3 ~7 minecraft:stone");
            sp.getServer().runCommand(m + "~4 ~ ~7 {Rotation:[180f,0f],pose:\"standing\"" + nbt);
            sp.getServer().runCommand(m + "~0 ~3 ~7 {NoGravity:1b,Rotation:[180f,0f],pose:\"standing\"" + nbt);
            sp.getServer().runCommand(m + "~-4 ~4 ~7 {Rotation:[180f,0f],pose:\"standing\"" + nbt);
            ctx.waitTicks(20);
            sp.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                Protocol.welcomed = true;
                Protocol.serverAnnounced = true;
                KillFx.DEFS.put("k_kagune", new KillFx.Def(id("cosm_icon/kagune_seg"), id("cosm_icon/kagune_tip"), 6, 1.0f, 14,
                        2.7f, 1.2f, 0.93f, 10f, 34f, 22f, 50f, 10f, 0.35f, 0f, 16f));
                KillFx.DEFS.put("k_abyss", new KillFx.Def(id("cosm_fx/abyss_seg"), id("cosm_fx/abyss_tip"), 5, 1.1f, 14,
                        2.7f, 1.4f, 0.93f, 10f, 34f, 22f, 44f, 12f, 0.3f, 0f, 16f));
                List<Entity> ms = new ArrayList<>();
                for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Mannequin) ms.add(e);
                ms.sort(Comparator.comparingDouble((Entity e) -> -e.getX()));
                double gy = Math.floor(mc.player.getY());
                try {
                    Method play = KillFx.class.getDeclaredMethod("play", String.class, double.class, double.class, double.class,
                            float.class, int.class, double.class, double.class, double.class, double[][].class);
                    play.setAccessible(true);
                    Entity a = ms.get(0), b = ms.get(1), c = ms.get(2);
                    play.invoke(null, "k_kagune", a.getX(), gy, a.getZ(), 0f, a.getId(), a.getX(), a.getY(), a.getZ(),
                            ring(a.getX(), gy, a.getZ(), 6, 1.0));
                    play.invoke(null, "k_abyss", b.getX(), gy, b.getZ(), 0f, b.getId(), b.getX(), b.getY(), b.getZ(),
                            ring(b.getX(), gy, b.getZ(), 5, 1.1));
                    double top = gy + 4;
                    play.invoke(null, "k_kagune", c.getX(), top, c.getZ(), 0f, c.getId(), c.getX(), c.getY(), c.getZ(),
                            sides(c.getX(), top, c.getZ(), 6));
                } catch (ReflectiveOperationException ex) {
                    throw new RuntimeException(ex);
                }
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            ctx.getInput().lookAt(0f, -2f);
            for (int f = 0; f < 74; f++) {
                final float t = f;
                ctx.runOnClient(mc -> KillFx.fixedAge = t);
                ctx.waitTicks(1);
                ctx.takeScreenshot(String.format("killfx-%02d", f));
            }
            ctx.runOnClient(mc -> KillFx.fixedAge = null);
        }
    }
}

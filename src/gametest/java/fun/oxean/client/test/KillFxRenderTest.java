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

public class KillFxRenderTest implements FabricClientGameTest {
    private static Identifier id(String p) {
        return Identifier.fromNamespaceAndPath("oxean", p);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            sp.getConnection().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("tp @a 0.5 ~ 0.5 0 15");
            ctx.waitTicks(10);
            String m = "execute at @p run summon minecraft:mannequin ";
            String nbt = ",immovable:1b,hide_description:1b}";
            sp.getServer().runCommand(m + "~3.5 ~ ~6 {Rotation:[180f,0f],pose:\"standing\"" + nbt);
            sp.getServer().runCommand(m + "~0 ~3 ~6 {NoGravity:1b,Rotation:[180f,0f],pose:\"standing\"" + nbt);
            sp.getServer().runCommand(m + "~-3.5 ~ ~6 {Rotation:[180f,0f],pose:\"standing\"" + nbt);
            ctx.waitTicks(20);
            sp.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                Protocol.welcomed = true;
                Protocol.serverAnnounced = true;
                KillFx.DEFS.put("k_kagune", new KillFx.Def(id("cosm_icon/kagune_seg"), id("cosm_icon/kagune_tip"), 6, 1.0f, 14,
                        2.7f, 1.2f, 0.93f, 6f, 8f, 16f, 50f, 4f, 0.25f, 0f, 2f));
                KillFx.DEFS.put("k_abyss", new KillFx.Def(id("cosm_fx/abyss_seg"), id("cosm_fx/abyss_tip"), 5, 1.1f, 14,
                        2.7f, 1.4f, 0.93f, 8f, 8f, 16f, 44f, 8f, 0.18f, 0.6f, 2f));
                KillFx.DEFS.put("k_ice_spikes", new KillFx.Def(id("cosm_fx/ice_spike"), id("cosm_fx/ice_spike"), 8, 1.0f, 1,
                        11f, 2.2f, 1f, 4f, 10f, 16f, 18f, 0f, 0f, 0f, 3f));
                String[] fx = {"k_kagune", "k_abyss", "k_ice_spikes"};
                int i = 0;
                java.util.List<Entity> ms = new java.util.ArrayList<>();
                for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Mannequin) ms.add(e);
                ms.sort(java.util.Comparator.comparingDouble((Entity e) -> -e.getX()));
                for (Entity e : ms) {
                    try {
                        java.lang.reflect.Method play = KillFx.class.getDeclaredMethod("play", String.class, double.class, double.class, double.class, float.class, int.class, double.class, double.class, double.class);
                        play.setAccessible(true);
                        double gy = Math.floor(mc.player.getY());
                        play.invoke(null, fx[i++ % 3], e.getX(), gy, e.getZ(), 0f, e.getId(), e.getX(), e.getY(), e.getZ());
                    } catch (ReflectiveOperationException ex) {
                        throw new RuntimeException(ex);
                    }
                }
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
                                    ctx.waitTicks(2);
            ctx.getInput().lookAt(0f, 8f);
            int[] at = {4, 10, 18, 24, 31};
            int prev = 0;
            for (int f : at) {
                ctx.waitTicks(f - prev);
                prev = f;
                ctx.takeScreenshot("killfx-" + f);
            }
        }
    }
}

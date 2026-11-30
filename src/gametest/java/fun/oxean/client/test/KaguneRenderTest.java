package fun.oxean.client.test;

import fun.oxean.client.Protocol;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;

/** Real-client check of the animated kagune: mannequins from the back, side and 3/4, several frames apart, plus own F5. */
public class KaguneRenderTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            sp.getConnection().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("tp @a 0.5 ~ 0.5 0 0");
            ctx.waitTicks(10);
            String m = "execute at @p run summon minecraft:mannequin ";
            String nbt = ",immovable:1b,hide_description:1b}";
            sp.getServer().runCommand(m + "~2.2 ~ ~4.5 {Rotation:[0f,0f],pose:\"standing\"" + nbt);      // back
            sp.getServer().runCommand(m + "~0 ~ ~4.5 {Rotation:[35f,0f],pose:\"standing\"" + nbt);      // back 3/4
            sp.getServer().runCommand(m + "~-2.2 ~ ~4.5 {Rotation:[90f,0f],pose:\"standing\"" + nbt);   // side
            ctx.waitTicks(20);
            sp.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                Protocol.welcomed = true;
                Protocol.serverAnnounced = true;
                Identifier k = Identifier.fromNamespaceAndPath("oxean", "cosm_icon/kagune");
                Protocol.RIGS.put(k, new Protocol.Rig(1, Identifier.fromNamespaceAndPath("oxean", "cosm_icon/kagune_seg"),
                        Identifier.fromNamespaceAndPath("oxean", "cosm_icon/kagune_tip"), 14, 1.55f, 0.94f, 2.7f, -4f, 6f, 4f,
                        0.11f, 0.55f, 5f, 3f, 0f, new float[][]{{-28f, -30f}, {28f, -30f}, {-62f, -6f}, {62f, -6f}}));
                for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Mannequin) Protocol.TAILS.put(e.getUUID(), k);
                Protocol.TAILS.put(mc.player.getUUID(), k);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            ctx.getInput().lookAt(0f, 5f);
            for (int f = 0; f < 4; f++) {
                ctx.waitTicks(7);
                ctx.takeScreenshot("kagune-mannequins-" + f);
            }
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.getInput().lookAt(180f, 15f);
            for (int f = 0; f < 3; f++) {
                ctx.waitTicks(9);
                ctx.takeScreenshot("kagune-self-back-" + f);
            }
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(10);
            ctx.takeScreenshot("kagune-self-front");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        }
    }
}

package fun.oxean.client.test;

import fun.oxean.client.Protocol;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Headless render check of the tail layer (run with xvfb: ./gradlew runClientGameTest).
 * Pretends an Oxean server sent WELCOME + TAIL_SET, puts tails on four mannequins (standing side/back, crouching
 * side/three-quarter) and on the local player, and takes screenshots: mannequin row, own tail in F5 (standing,
 * turned, sneaking), first person (no tail) and invisible (no tail).
 */
public class TailRenderTest implements FabricClientGameTest {
    private static final String[] TAILS = {"tail_ginger", "tail_white", "tail_leviafan", "tail_black"};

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
            sp.getServer().runCommand(m + "~-3 ~ ~4 {Rotation:[90f,0f],pose:\"standing\"" + nbt);   // side view
            sp.getServer().runCommand(m + "~-1 ~ ~4 {Rotation:[0f,0f],pose:\"standing\"" + nbt);    // back view
            sp.getServer().runCommand(m + "~1 ~ ~4 {Rotation:[90f,0f],pose:\"crouching\"" + nbt);   // crouch side
            sp.getServer().runCommand(m + "~3 ~ ~4 {Rotation:[-35f,0f],pose:\"crouching\"" + nbt);  // crouch 3/4
            ctx.waitTicks(20);
            sp.getConnection().waitForChunksRender();

            ctx.runOnClient(mc -> {
                Protocol.welcomed = true;
                Protocol.serverAnnounced = true;
                List<Entity> mannequins = new ArrayList<>();
                for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Mannequin) mannequins.add(e);
                mannequins.sort(Comparator.comparingDouble(Entity::getX));
                for (int i = 0; i < mannequins.size(); i++)
                    Protocol.TAILS.put(mannequins.get(i).getUUID(), Identifier.fromNamespaceAndPath("oxean", "cosm_icon/" + TAILS[i % TAILS.length]));
                Protocol.TAILS.put(mc.player.getUUID(), Identifier.fromNamespaceAndPath("oxean", "cosm_icon/tail_grey"));
                System.out.println("[oxean-test] mannequins with tails: " + mannequins.size());
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("oxean-1-mannequins");

            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.getInput().lookAt(180f, 20f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("oxean-2-self-f5-back");

            ctx.getInput().lookAt(90f, 20f);        // quick 90 degree turn: body follows, tail with it
            ctx.waitTicks(2);
            ctx.takeScreenshot("oxean-3-self-f5-turning");
            ctx.waitTicks(30);
            ctx.takeScreenshot("oxean-4-self-f5-turned");

            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(10);
            ctx.takeScreenshot("oxean-5-self-f5-sneak");
            ctx.getInput().releaseKey(o -> o.keyShift);

            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(10);
            ctx.takeScreenshot("oxean-6-self-f5-front");

            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            ctx.getInput().lookAt(180f, 60f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("oxean-7-first-person");

            sp.getServer().runCommand("effect give @a minecraft:invisibility 60 0 true");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.getInput().lookAt(180f, 20f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("oxean-8-invisible");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        }
    }
}

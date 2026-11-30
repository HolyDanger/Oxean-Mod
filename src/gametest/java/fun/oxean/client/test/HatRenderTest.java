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
 * Real-client render check of every head cosmetic and tail (1.6 voxel models). Four mannequins stand in a row in
 * front of the camera; for every group of four cosmetics we take a 3/4 shot and a front shot (mod path: HatLayer),
 * a back shot for the ears, then a vanilla-path shot (the cosmetic as a helmet item with item_model, i.e. what
 * players without the mod see), and finally the tails from the side and the back.
 */
public class HatRenderTest implements FabricClientGameTest {
    static final String[] HATS = System.getProperty("oxean.hats",
            "ears_grey,ears_white,ears_black,ears_white_band,ears_black_band,ears_ginger,ears_choco,captain_cap,"
            + "ears_blue,ears_pink,ears_blue_band,ears_pink_band,ears_bow,ears_band,ears_bell,tide_crown,ears_leviafan,"
            + "ears_leviafan_band,beanie,party_hat,sunglasses,chef_hat,graduation_cap,mushroom_cap,headphones_black,"
            + "glasses_3d,cowboy_hat,flower_crown,top_hat,headphones_cyan,miner_helmet,pirate_tricorne,jellyfish_pink,"
            + "viking_helmet,headphones_pink,jellyfish_cyan,shark_hat,wizard_hat,demon_horns,diving_helmet,octopus_hat,"
            + "samurai_kabuto,knight_helmet,royal_crown,halo,fishbowl_helmet,axolotl_cap").split(",");
    static final String[] TAILS = {"tail_grey", "tail_white", "tail_black", "tail_ginger", "tail_choco", "tail_leviafan"};

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            sp.getConnection().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule doDaylightCycle false");
            sp.getServer().runCommand("tp @a 0.5 ~ 0.5 0 0");
            ctx.waitTicks(10);
            String m = "execute at @p run summon minecraft:mannequin ";
            String nbt = ",immovable:1b,hide_description:1b}";
            for (int i = 0; i < 4; i++)
                sp.getServer().runCommand(m + "~" + (1.5 - i) + " ~ ~2.6 {Tags:[\"oxm" + i + "\"],Rotation:[180f,0f],pose:\"standing\"" + nbt);
            ctx.waitTicks(20);
            sp.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                Protocol.welcomed = true;
                Protocol.serverAnnounced = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            ctx.getInput().lookAt(0f, 8f);
            ctx.waitTicks(5);

            for (int g = 0; g * 4 < HATS.length; g++) {
                final int base = g * 4;
                ctx.runOnClient(mc -> {
                    List<Entity> ms = mannequins(mc);
                    Protocol.HATS.clear();
                    for (int i = 0; i < ms.size() && base + i < HATS.length; i++)
                        Protocol.HATS.put(ms.get(i).getUUID(), Identifier.fromNamespaceAndPath("oxean", "cosm_icon/" + HATS[base + i]));
                });
                rotate(sp, 145f);
                ctx.waitTicks(6);
                ctx.takeScreenshot(String.format("hat-%02d-34", g));
                rotate(sp, 180f);
                ctx.waitTicks(6);
                ctx.takeScreenshot(String.format("hat-%02d-front", g));
                rotate(sp, 0f);
                ctx.waitTicks(6);
                ctx.takeScreenshot(String.format("hat-%02d-back", g));
            }

            // vanilla path (players without the mod): the cosmetic as a helmet item with an item_model
            ctx.runOnClient(mc -> Protocol.HATS.clear());
            String[] van = {"ears_pink", "top_hat", "royal_crown", "headphones_black"};
            for (int i = 0; i < 4; i++)
                sp.getServer().runCommand("item replace entity @e[type=minecraft:mannequin,tag=oxm" + i + ",limit=1] armor.head with minecraft:paper[minecraft:item_model=\"oxean:cosm_icon/" + van[i] + "\"]");
            rotate(sp, 145f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("hat-vanilla-34");
            sp.getServer().runCommand("execute as @e[type=minecraft:mannequin] run item replace entity @s armor.head with minecraft:air");

            // tails: side and back
            ctx.runOnClient(mc -> {
                List<Entity> ms = mannequins(mc);
                Protocol.HATS.clear();
                for (int i = 0; i < ms.size(); i++)
                    Protocol.TAILS.put(ms.get(i).getUUID(), Identifier.fromNamespaceAndPath("oxean", "cosm_icon/" + TAILS[i]));
            });
            rotate(sp, 90f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("tail-a-side");
            rotate(sp, 20f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("tail-a-back");
            ctx.runOnClient(mc -> {
                List<Entity> ms = mannequins(mc);
                Protocol.TAILS.clear();
                for (int i = 0; i < ms.size() && i + 4 < TAILS.length; i++)
                    Protocol.TAILS.put(ms.get(i).getUUID(), Identifier.fromNamespaceAndPath("oxean", "cosm_icon/" + TAILS[i + 4]));
            });
            rotate(sp, 90f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("tail-b-side");
        }
    }

    private static void rotate(TestSingleplayerContext sp, float yaw) {
        sp.getServer().runCommand("execute as @e[type=minecraft:mannequin] at @s run tp @s ~ ~ ~ " + yaw + " 0");
    }

    private static List<Entity> mannequins(net.minecraft.client.Minecraft mc) {
        List<Entity> ms = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Mannequin) ms.add(e);
        ms.sort(Comparator.comparingDouble((Entity e) -> -e.getX()));     // left to right on screen (camera looks +z)
        return ms;
    }
}

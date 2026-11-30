package fun.oxean.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/oxean-client.json (also editable in game with /oxeanclient). */
public final class Config {
    public enum TailMode {
        /** tails are drawn by the mod on the player model (server hides its display entity from you) */
        NATIVE,
        /** like without the mod: the server's display-entity tail */
        VANILLA,
        /** no tails at all (the server hides its display entities from you too) */
        OFF
    }

    public TailMode tails = TailMode.NATIVE;
    /** gentle idle sway + a little swing while walking (native tails only) */
    public boolean swayAnimation = true;
    /** item/block displays riding a player follow the body yaw client-side (servers that do not bake yaw) */
    public boolean smoothDisplays = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance = new Config();

    public static Config get() {
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("oxean-client.json");
    }

    static void load() {
        Path f = file();
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                Config c = GSON.fromJson(r, Config.class);
                if (c != null) {
                    if (c.tails == null) c.tails = TailMode.NATIVE;
                    instance = c;
                }
            } catch (Exception e) {
                OxeanClient.LOG.warn("could not read {}: {} (using defaults)", f, e.toString());
            }
        }
        save();
    }

    static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            OxeanClient.LOG.warn("could not save {}: {}", f, e.toString());
        }
    }
}

package fun.oxean.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** /oxeanclient — status and settings (client-side command, never sent to the server). */
final class Commands {
    private static final int SKY = 0x7FD8FF, TEXT = 0xE6EEF8, MUTED = 0x8A9BB8, OK = 0x6EE7A8;

    private Commands() {}

    static void register(CommandDispatcher<FabricClientCommandSource> d) {
        LiteralArgumentBuilder<FabricClientCommandSource> root = literal("oxeanclient").executes(c -> status(c.getSource()));
        LiteralArgumentBuilder<FabricClientCommandSource> tails = literal("tails");
        for (Config.TailMode m : Config.TailMode.values()) {
            tails.then(literal(m.name().toLowerCase(java.util.Locale.ROOT)).executes(c -> {
                Config.get().tails = m;
                Config.save();
                Protocol.sendMode();
                c.getSource().sendFeedback(line("хвостики: ", modeName(m)));
                return 1;
            }));
        }
        root.then(tails);
        root.then(literal("sway")
                .then(literal("on").executes(c -> setSway(c.getSource(), true)))
                .then(literal("off").executes(c -> setSway(c.getSource(), false))));
        root.then(literal("smooth")
                .then(literal("on").executes(c -> setSmooth(c.getSource(), true)))
                .then(literal("off").executes(c -> setSmooth(c.getSource(), false))));
        d.register(root);
    }

    private static int setSway(FabricClientCommandSource s, boolean on) {
        Config.get().swayAnimation = on;
        Config.save();
        s.sendFeedback(line("покачивание хвостика: ", on ? "вкл" : "выкл"));
        return 1;
    }

    private static int setSmooth(FabricClientCommandSource s, boolean on) {
        Config.get().smoothDisplays = on;
        Config.save();
        s.sendFeedback(line("сглаживание косметики на дисплеях: ", on ? "вкл" : "выкл"));
        return 1;
    }

    private static int status(FabricClientCommandSource s) {
        Config c = Config.get();
        s.sendFeedback(Component.literal("✧ oxean client " + OxeanClient.version).withStyle(st -> st.withColor(TextColor.fromRgb(SKY))));
        s.sendFeedback(line("сервер: ", Protocol.welcomed ? "oxean, связь есть" : Protocol.serverAnnounced ? "oxean, ждём ответа" : "не oxean (мод спит)"));
        s.sendFeedback(line("хвостики: ", modeName(c.tails) + " · /oxeanclient tails native|vanilla|off"));
        s.sendFeedback(line("покачивание: ", (c.swayAnimation ? "вкл" : "выкл") + " · /oxeanclient sway on|off"));
        s.sendFeedback(line("сглаживание дисплеев: ", (c.smoothDisplays ? "вкл" : "выкл") + " · /oxeanclient smooth on|off"));
        s.sendFeedback(Component.literal("косметика без преимуществ в игре").withStyle(st -> st.withColor(TextColor.fromRgb(MUTED))));
        return 1;
    }

    private static String modeName(Config.TailMode m) {
        return switch (m) {
            case NATIVE -> "на модели (мод)";
            case VANILLA -> "как без мода";
            case OFF -> "скрыты";
        };
    }

    private static Component line(String key, String value) {
        return Component.literal("› " + key).withStyle(st -> st.withColor(TextColor.fromRgb(MUTED)))
                .append(Component.literal(value).withStyle(st -> st.withColor(TextColor.fromRgb(value.startsWith("вкл") ? OK : TEXT))));
    }
}

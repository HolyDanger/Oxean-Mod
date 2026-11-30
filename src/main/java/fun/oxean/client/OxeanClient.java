package fun.oxean.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OxeanClient implements ClientModInitializer {
    public static final String MOD_ID = "oxean_client";
    public static final Logger LOG = LoggerFactory.getLogger("oxean-client");
    public static String version = "?";

    @Override
    public void onInitializeClient() {
        version = FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        Config.load();
        KillFx.init();

        PayloadTypeRegistry.serverboundPlay().register(OxeanPayload.TYPE, OxeanPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OxeanPayload.TYPE, OxeanPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(OxeanPayload.TYPE, (payload, ctx) -> Protocol.receive(payload.data()));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> Protocol.onJoin());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Protocol.reset());
        ServerboundPlayChannelEvents.REGISTER.register((handler, sender, client, channels) -> {
            if (channels.contains(OxeanPayload.TYPE.id())) Protocol.onServerChannel();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> Commands.register(dispatcher));
        LOG.info("Oxean Client {} ready (tails: {}, smoothing: {})", version, Config.get().tails, Config.get().smoothDisplays);
    }
}

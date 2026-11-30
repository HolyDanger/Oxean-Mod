package fun.oxean.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code oxean:client} protocol v1 (big-endian, java.io.DataOutput encoding, first byte = message type).
 *
 * <pre>
 * client -> server
 *   0x01 HELLO  u16 protocol, UTF modVersion, u8 tailMode (0 native, 1 vanilla, 2 off)
 *   0x02 MODE   u8 tailMode
 * server -> client
 *   0x00 HELLO_REQUEST                      (server saw the channel registration, asks for HELLO)
 *   0x01 WELCOME u16 protocol, u8 flags (bit0: server bakes body yaw into its display tails),
 *                f32 anchorY, f32 anchorZ (skin px in body space), f32 scale, f32 swayDegrees,
 *                f32 swayPeriodTicks, f32 walkSwayDegrees, f32 rootY, f32 rootZ (item px, model root vs centre)
 *   0x02 TAIL_SET    i64 msb, i64 lsb, UTF itemModelId
 *   0x03 TAIL_REMOVE i64 msb, i64 lsb
 *   0x04 TAIL_CLEAR
 *   0x05 HAT_SET     i64 msb, i64 lsb, UTF itemModelId   (any player, incl. the receiver himself)
 *   0x06 HAT_REMOVE  i64 msb, i64 lsb
 *   0x07 SELF_EQUIP  u8 n, n x (u8 slot, UTF equipmentAsset, UTF trimPattern, UTF trimMaterial)   (own pieces only)
 * </pre>
 * Unknown message types are ignored (forward compatible).
 */
public final class Protocol {
    public static final int VERSION = 1;
    public static final int FLAG_BAKED_YAW = 1;

    /** Every field is read on the render thread and written on the client thread (payload handlers run there). */
    public static volatile boolean serverAnnounced, helloSent, welcomed;
    public static volatile int flags;
    public static volatile float anchorY = 10f, anchorZ = 1.8f, scale = 1f;
    public static volatile float swayDegrees = 8f, swayPeriod = 44f, walkSwayDegrees = 12f;
    public static volatile float rootY = 0.36f, rootZ = 0.32f;
    public static final Map<UUID, Identifier> TAILS = new ConcurrentHashMap<>();
    /** cosmetic hats of every player (the server never sends them as fake equipment to mod users) */
    public static final Map<UUID, Identifier> HATS = new ConcurrentHashMap<>();
    /** Animated back cosmetics: the server describes every rig (models + motion); the mod only draws them. */
    public static final Map<Identifier, Rig> RIGS = new ConcurrentHashMap<>();
    private static final int MAX_ENTRIES = 1024, MAX_RIGS = 64;

    /** type 1 = chain fan (arms of linked parts, travelling wave), type 2 = pair (left/right part, flap). */
    public record Rig(int type, Identifier part, Identifier tip, int links, float scale, float decay, float linkLength,
                      float bend, float wave, float waveMove, float speed, float phase, float swing, float swingMove,
                      float lift, float[][] arms) {}

    private Protocol() {}

    static void onJoin() {
        TAILS.clear();
        HATS.clear();
        RIGS.clear();
        SelfEquip.clear();
        welcomed = false;
        helloSent = false;
        serverAnnounced = ClientPlayNetworking.canSend(OxeanPayload.TYPE);
        if (serverAnnounced) sendHello();
    }

    static void onServerChannel() {
        serverAnnounced = true;
        if (!helloSent) sendHello();
    }

    static void reset() {
        TAILS.clear();
        HATS.clear();
        RIGS.clear();
        SelfEquip.clear();
        welcomed = false;
        helloSent = false;
        serverAnnounced = false;
        flags = 0;
    }

    /** True while connected to a server that speaks oxean:client and has not (yet) said otherwise. */
    public static boolean serverBakesYaw() {
        return serverAnnounced && (!welcomed || (flags & FLAG_BAKED_YAW) != 0);
    }

    public static boolean nativeTails() {
        return welcomed && Config.get().tails != Config.TailMode.OFF;   // 1.0.1: the server sends no display tails any more
    }

    static void sendHello() {
        send(out -> {
            out.writeByte(0x01);
            out.writeShort(VERSION);
            out.writeUTF(OxeanClient.version);
            out.writeByte(Config.get().tails.ordinal());
        });
        helloSent = true;
    }

    static void sendMode() {
        if (!serverAnnounced) return;
        send(out -> {
            out.writeByte(0x02);
            out.writeByte(Config.get().tails.ordinal());
        });
    }

    private interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    private static void send(Writer w) {
        if (!ClientPlayNetworking.canSend(OxeanPayload.TYPE)) return;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
            DataOutputStream out = new DataOutputStream(bytes);
            w.write(out);
            ClientPlayNetworking.send(new OxeanPayload(bytes.toByteArray()));
        } catch (IOException | RuntimeException e) {
            OxeanClient.LOG.warn("oxean:client send failed: {}", e.toString());
        }
    }

    static void receive(byte[] data) {
        if (data.length == 0) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int type = in.readUnsignedByte();
            switch (type) {
                case 0x00 -> sendHello();
                case 0x01 -> {
                    int proto = in.readUnsignedShort();
                    flags = in.readUnsignedByte();
                    anchorY = finite(in.readFloat(), 10f);
                    anchorZ = finite(in.readFloat(), 1.8f);
                    scale = clamp(in.readFloat(), 0.1f, 4f);
                    swayDegrees = clamp(in.readFloat(), 0f, 45f);
                    swayPeriod = clamp(in.readFloat(), 10f, 400f);
                    walkSwayDegrees = clamp(in.readFloat(), 0f, 45f);
                    if (in.available() >= 8) {
                        rootY = finite(in.readFloat(), 0.36f);
                        rootZ = finite(in.readFloat(), 0.32f);
                    }
                    serverAnnounced = true;
                    welcomed = true;
                    OxeanClient.LOG.info("oxean:client welcome (server protocol {}, flags {})", proto, flags);
                }
                case 0x02 -> {
                    UUID u = new UUID(in.readLong(), in.readLong());
                    Identifier id = Identifier.tryParse(in.readUTF());
                    if (id != null && (TAILS.size() < MAX_ENTRIES || TAILS.containsKey(u))) TAILS.put(u, id);
                    else TAILS.remove(u);
                }
                case 0x03 -> TAILS.remove(new UUID(in.readLong(), in.readLong()));
                case 0x04 -> TAILS.clear();
                case 0x05 -> {
                    UUID u = new UUID(in.readLong(), in.readLong());
                    Identifier id = Identifier.tryParse(in.readUTF());
                    if (id != null && (HATS.size() < MAX_ENTRIES || HATS.containsKey(u))) HATS.put(u, id);
                    else HATS.remove(u);
                }
                case 0x06 -> HATS.remove(new UUID(in.readLong(), in.readLong()));
                case 0x07 -> {
                    int n = Math.min(4, in.readUnsignedByte());
                    SelfEquip.Spec[] s = new SelfEquip.Spec[4];
                    for (int i = 0; i < n; i++) {
                        int slot = in.readUnsignedByte();
                        SelfEquip.Spec sp = new SelfEquip.Spec(in.readUTF(), in.readUTF(), in.readUTF());
                        if (slot < 4 && (!sp.asset().isEmpty() || !sp.trimPattern().isEmpty())) s[slot] = sp;
                    }
                    SelfEquip.set(s);
                }
                case 0x08 -> {
                    RIGS.clear();
                    int n = Math.min(MAX_RIGS, in.readUnsignedByte());
                    for (int i = 0; i < n; i++) {
                        Identifier model = Identifier.tryParse(in.readUTF());
                        int rigType = in.readUnsignedByte();
                        Identifier part = Identifier.tryParse(in.readUTF());
                        Identifier tip = Identifier.tryParse(in.readUTF());
                        int links = Math.min(32, in.readUnsignedByte());
                        float[] f = new float[11];
                        for (int k = 0; k < f.length; k++) f[k] = clamp(in.readFloat(), -360f, 360f);
                        int na = Math.min(8, in.readUnsignedByte());
                        float[][] arms = new float[na][2];
                        for (int k = 0; k < na; k++) {
                            arms[k][0] = clamp(in.readFloat(), -180f, 180f);
                            arms[k][1] = clamp(in.readFloat(), -180f, 180f);
                        }
                        if (model == null || part == null || tip == null) continue;
                        RIGS.put(model, new Rig(rigType, part, tip, links, Math.max(0.05f, Math.min(4f, f[0])),
                                Math.max(0.5f, Math.min(1f, f[1])), Math.min(16f, Math.abs(f[2])), f[3], f[4], f[5], f[6], f[7],
                                f[8], f[9], Math.max(-32f, Math.min(32f, f[10])), arms));
                    }
                }
                default -> { }
            }
        } catch (IOException | RuntimeException e) {
            OxeanClient.LOG.warn("bad oxean:client message: {}", e.toString());
        }
    }

    private static float finite(float v, float def) {
        return Float.isFinite(v) && Math.abs(v) < 64 ? v : def;
    }

    private static float clamp(float v, float lo, float hi) {
        return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : lo;
    }
}

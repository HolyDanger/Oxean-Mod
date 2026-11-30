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

public final class Protocol {
    public static final int VERSION = 1;
    public static final int FLAG_BAKED_YAW = 1;

    public static volatile boolean serverAnnounced, helloSent, welcomed;
    public static volatile int flags;
    public static volatile float anchorY = 10f, anchorZ = 1.8f, scale = 1f;
    public static volatile float swayDegrees = 8f, swayPeriod = 44f, walkSwayDegrees = 12f;
    public static volatile float rootY = 0.36f, rootZ = 0.32f;
    public static final Map<UUID, Identifier> TAILS = new ConcurrentHashMap<>();

    public static final Map<UUID, Identifier> HATS = new ConcurrentHashMap<>();

    public static final Map<Identifier, Rig> RIGS = new ConcurrentHashMap<>();
    private static final int MAX_ENTRIES = 1024, MAX_RIGS = 64;

    public record Rig(int type, Identifier part, Identifier tip, int links, float scale, float decay, float linkLength,
                      float bend, float wave, float waveMove, float speed, float phase, float swing, float swingMove,
                      float lift, float[][] arms) {}

    private Protocol() {}

    static void onJoin() {
        TAILS.clear();
        HATS.clear();
        RIGS.clear();
        KillFx.clear();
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
        KillFx.clear();
        SelfEquip.clear();
        welcomed = false;
        helloSent = false;
        serverAnnounced = false;
        flags = 0;
    }

    public static boolean serverBakesYaw() {
        return serverAnnounced && (!welcomed || (flags & FLAG_BAKED_YAW) != 0);
    }

    public static boolean nativeTails() {
        return welcomed && Config.get().tails != Config.TailMode.OFF;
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
                case 0x09 -> {
                    KillFx.DEFS.clear();
                    int n = Math.min(MAX_RIGS, in.readUnsignedByte());
                    for (int i = 0; i < n; i++) {
                        String id = in.readUTF();
                        Identifier part = Identifier.tryParse(in.readUTF());
                        Identifier tip = Identifier.tryParse(in.readUTF());
                        int count = Math.min(16, in.readUnsignedByte());
                        int links = Math.min(32, in.readUnsignedByte());
                        float[] f = new float[12];
                        for (int k = 0; k < f.length; k++) f[k] = clamp(in.readFloat(), -360f, 360f);
                        if (part == null || tip == null || id.length() > 64) continue;
                        KillFx.DEFS.put(id, new KillFx.Def(part, tip, count, Math.min(8f, Math.abs(f[0])), links,
                                Math.min(16f, Math.abs(f[1])), Math.max(0.05f, Math.min(4f, f[2])), Math.max(0.5f, Math.min(1f, f[3])),
                                Math.min(200f, Math.abs(f[4])), Math.min(200f, Math.abs(f[5])), Math.min(200f, Math.abs(f[6])),
                                f[7], f[8], f[9], f[10], Math.min(32f, Math.abs(f[11]))));
                    }
                }
                case 0x0A -> {
                    String id = in.readUTF();
                    double x = in.readDouble(), y = in.readDouble(), z = in.readDouble();
                    float yaw = clamp(in.readFloat(), -360f, 360f);
                    int victim = -1;
                    double vx = x, vy = y, vz = z;
                    if (in.available() >= 28) {
                        victim = in.readInt();
                        vx = in.readDouble();
                        vy = in.readDouble();
                        vz = in.readDouble();
                    }
                    double[][] bases = null;
                    if (in.available() >= 1) {
                        int nb = Math.min(16, in.readUnsignedByte());
                        bases = new double[nb][3];
                        for (int b = 0; b < nb; b++) {
                            for (int c = 0; c < 3; c++) bases[b][c] = in.readDouble();
                            if (!Double.isFinite(bases[b][0]) || !Double.isFinite(bases[b][1]) || !Double.isFinite(bases[b][2])
                                    || Math.abs(bases[b][0] - x) > 8 || Math.abs(bases[b][1] - y) > 8 || Math.abs(bases[b][2] - z) > 8)
                                bases[b] = new double[]{x, y, z};
                        }
                    }
                    if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) && Double.isFinite(vx)
                            && Double.isFinite(vy) && Double.isFinite(vz) && Math.abs(vy - y) < 64)
                        KillFx.play(id, x, y, z, yaw, victim, vx, vy, vz, bases);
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

package fun.oxean.client;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Raw bytes on the {@code oxean:client} plugin channel; the format is documented in {@link Protocol}. */
public record OxeanPayload(byte[] data) implements CustomPacketPayload {
    public static final int MAX_SIZE = 32 * 1024;
    public static final Type<OxeanPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("oxean", "client"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OxeanPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeBytes(p.data),
            buf -> {
                int n = buf.readableBytes();
                if (n > MAX_SIZE) throw new IllegalArgumentException("oxean:client payload too large: " + n);
                byte[] b = new byte[n];
                buf.readBytes(b);
                return new OxeanPayload(b);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

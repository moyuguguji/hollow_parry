package com.hollowparry.network;

import com.hollowparry.HollowParryMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent from server to nearby clients when a mob's StrikeAfterSwing attack enters its
 * active parryable clash window (white glint telegraph).
 */
public record ParryTelegraphPayload(
        int mobId,
        double x,
        double y,
        double z
) implements CustomPacketPayload {
    public static final Type<ParryTelegraphPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(HollowParryMod.MOD_ID, "parry_telegraph")
    );

    public static final StreamCodec<ByteBuf, ParryTelegraphPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                ByteBufCodecs.VAR_INT.encode(buf, payload.mobId);
                ByteBufCodecs.DOUBLE.encode(buf, payload.x);
                ByteBufCodecs.DOUBLE.encode(buf, payload.y);
                ByteBufCodecs.DOUBLE.encode(buf, payload.z);
            },
            buf -> new ParryTelegraphPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf)
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

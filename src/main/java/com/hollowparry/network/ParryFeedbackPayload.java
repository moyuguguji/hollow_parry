package com.hollowparry.network;

import com.hollowparry.HollowParryMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent from server to clients upon a successful Hollow Knight parry for hitstop freeze,
 * metallic clang audio, spark burst, and 3D white cross-slash VFX.
 */
public record ParryFeedbackPayload(
        int parryingPlayerId,
        int mobId,
        double clashX,
        double clashY,
        double clashZ,
        int hitstopMs,
        int parryStreak,
        boolean isPogo,
        boolean isDirectHit
) implements CustomPacketPayload {
    public static final Type<ParryFeedbackPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(HollowParryMod.MOD_ID, "parry_feedback")
    );

    public static final StreamCodec<ByteBuf, ParryFeedbackPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                ByteBufCodecs.VAR_INT.encode(buf, payload.parryingPlayerId);
                ByteBufCodecs.VAR_INT.encode(buf, payload.mobId);
                ByteBufCodecs.DOUBLE.encode(buf, payload.clashX);
                ByteBufCodecs.DOUBLE.encode(buf, payload.clashY);
                ByteBufCodecs.DOUBLE.encode(buf, payload.clashZ);
                ByteBufCodecs.VAR_INT.encode(buf, payload.hitstopMs);
                ByteBufCodecs.VAR_INT.encode(buf, payload.parryStreak);
                ByteBufCodecs.BOOL.encode(buf, payload.isPogo);
                ByteBufCodecs.BOOL.encode(buf, payload.isDirectHit);
            },
            buf -> new ParryFeedbackPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf)
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

package com.hollowparry.network;

import com.hollowparry.client.ClientParryHandler;
import com.hollowparry.combat.ParryManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class HollowParryNetworking {
    private static final double FEEDBACK_BROADCAST_RADIUS = 32.0;
    private static final double TELEGRAPH_BROADCAST_RADIUS = 24.0;

    private HollowParryNetworking() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");

        registrar.playToServer(
                SwingClashPayload.TYPE,
                SwingClashPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        ParryManager.tryParryAirSwing(serverPlayer, payload.clientAttackStrength());
                    }
                })
        );

        registrar.playToClient(
                ParryFeedbackPayload.TYPE,
                ParryFeedbackPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientParryHandler.handleParryFeedback(payload))
        );

        registrar.playToClient(
                ParryTelegraphPayload.TYPE,
                ParryTelegraphPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientParryHandler.handleParryTelegraph(payload))
        );
    }

    public static void sendParryFeedback(
            ServerPlayer player,
            Mob mob,
            Vec3 clashPos,
            int hitstopMs,
            int parryStreak,
            boolean isPogo,
            boolean isDirectHit
    ) {
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ParryFeedbackPayload payload = new ParryFeedbackPayload(
                player.getId(),
                mob.getId(),
                clashPos.x,
                clashPos.y,
                clashPos.z,
                hitstopMs,
                parryStreak,
                isPogo,
                isDirectHit
        );
        PacketDistributor.sendToPlayersNear(
                serverLevel,
                null,
                clashPos.x,
                clashPos.y,
                clashPos.z,
                FEEDBACK_BROADCAST_RADIUS,
                payload
        );
    }

    public static void sendParryTelegraph(Mob mob) {
        if (!(mob.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 forward = mob.getLookAngle().normalize();
        Vec3 glintPos = mob.getEyePosition().add(forward.scale(0.65)).add(0.0, -0.15, 0.0);
        ParryTelegraphPayload payload = new ParryTelegraphPayload(
                mob.getId(),
                glintPos.x,
                glintPos.y,
                glintPos.z
        );
        PacketDistributor.sendToPlayersNear(
                serverLevel,
                null,
                glintPos.x,
                glintPos.y,
                glintPos.z,
                TELEGRAPH_BROADCAST_RADIUS,
                payload
        );
    }
}

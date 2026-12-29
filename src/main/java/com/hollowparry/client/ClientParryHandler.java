package com.hollowparry.client;

import com.hollowparry.HollowParryMod;
import com.hollowparry.combat.ParryManager;
import com.hollowparry.combat.ParryWindowMath;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.network.ParryFeedbackPayload;
import com.hollowparry.network.ParryTelegraphPayload;
import com.hollowparry.network.SwingClashPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = HollowParryMod.MOD_ID, value = Dist.CLIENT)
public final class ClientParryHandler {
    private ClientParryHandler() {
    }

    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide() || player.isSpectator()) {
            return;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (!ParryManager.isValidParryWeapon(mainHand)) {
            return;
        }
        if (!mainHand.isEmpty() && player.getCooldowns().isOnCooldown(mainHand.getItem())) {
            return;
        }
        float clientStrength = player.getAttackStrengthScale(0.0F);
        double minStrength = HollowParryConfig.SERVER_SPEC.isLoaded()
                ? HollowParryConfig.SERVER.minAttackStrength.get()
                : 1.0;
        if (!ParryWindowMath.meetsAttackStrengthRequirement(clientStrength, clientStrength, minStrength)) {
            return;
        }
        PacketDistributor.sendToServer(new SwingClashPayload(clientStrength));
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float[] shake = ClientHitstopState.getCameraShakeAngles();
        if (shake != null) {
            event.setYaw(event.getYaw() + shake[0]);
            event.setPitch(event.getPitch() + shake[1]);
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientHitstopState.reset();
        ParryClashRenderer.clear();
    }

    public static void handleParryFeedback(ParryFeedbackPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        double x = payload.clashX();
        double y = payload.clashY();
        double z = payload.clashZ();
        float pitch = ParryWindowMath.computeClashPitch(payload.parryStreak());
        float volumeScale = HollowParryConfig.CLIENT.clashSoundVolume.get().floatValue();

        // Crisp Hollow Knight-style layered metallic blade clash sound
        if (volumeScale > 0.0F) {
            level.playLocalSound(x, y, z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.90F * volumeScale, pitch * 1.48F, false);
            level.playLocalSound(x, y, z, SoundEvents.IRON_GOLEM_REPAIR, SoundSource.PLAYERS, 0.70F * volumeScale, pitch * 1.65F, false);
            level.playLocalSound(x, y, z, SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.36F * volumeScale, pitch * 1.92F, false);
        }

        // Sharp metallic spark burst at the clash point
        if (HollowParryConfig.CLIENT.enableClashParticles.get()) {
            spawnClashParticles(level, x, y, z, payload.isPogo());
        }

        // 3D Hollow Knight white cross-slash & ring VFX
        if (HollowParryConfig.CLIENT.enableSlashVfx.get()) {
            ParryClashRenderer.spawnClashEffect(new Vec3(x, y, z), payload.hitstopMs(), payload.isPogo());
        }

        // Trigger visual hitstop freeze, white screen flash, and camera punch for the parrying player
        if (mc.player != null && mc.player.getId() == payload.parryingPlayerId()) {
            ClientHitstopState.triggerParryFeedback(payload.hitstopMs(), payload.parryStreak(), payload.isPogo());
        }
    }

    public static void handleParryTelegraph(ParryTelegraphPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !HollowParryConfig.CLIENT.enableTelegraphVfx.get()) {
            return;
        }

        Vec3 pos = new Vec3(payload.x(), payload.y(), payload.z());
        ParryClashRenderer.spawnTelegraphGlint(pos);

        if (HollowParryConfig.CLIENT.enableClashParticles.get()) {
            RandomSource rand = level.random;
            for (int i = 0; i < 4; i++) {
                double vx = (rand.nextDouble() - 0.5) * 0.14;
                double vy = (rand.nextDouble() - 0.5) * 0.14;
                double vz = (rand.nextDouble() - 0.5) * 0.14;
                level.addParticle(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, vx, vy, vz);
            }
        }
    }

    private static void spawnClashParticles(ClientLevel level, double x, double y, double z, boolean isPogo) {
        RandomSource rand = level.random;
        level.addParticle(ParticleTypes.FLASH, x, y, z, 0.0, 0.0, 0.0);

        for (int i = 0; i < 16; i++) {
            double theta = rand.nextDouble() * Math.PI * 2.0;
            double phi = (rand.nextDouble() - 0.5) * Math.PI;
            double speed = 0.25 + rand.nextDouble() * 0.45;
            double vx = Math.cos(theta) * Math.cos(phi) * speed;
            double vy = Math.sin(phi) * speed + (isPogo ? 0.12 : 0.05);
            double vz = Math.sin(theta) * Math.cos(phi) * speed;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, vx, vy, vz);
        }

        for (int i = 0; i < 8; i++) {
            double vx = (rand.nextDouble() - 0.5) * 0.45;
            double vy = (rand.nextDouble() - 0.35) * 0.40;
            double vz = (rand.nextDouble() - 0.5) * 0.45;
            level.addParticle(ParticleTypes.END_ROD, x, y, z, vx, vy, vz);
        }

        for (int i = 0; i < 6; i++) {
            double vx = (rand.nextDouble() - 0.5) * 0.35;
            double vy = (rand.nextDouble() - 0.5) * 0.35;
            double vz = (rand.nextDouble() - 0.5) * 0.35;
            level.addParticle(ParticleTypes.CRIT, x, y, z, vx, vy, vz);
        }
    }
}

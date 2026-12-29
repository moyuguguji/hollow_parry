package com.hollowparry.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.List;

public final class HollowParryConfig {
    public static final Server SERVER;
    public static final ModConfigSpec SERVER_SPEC;

    public static final Client CLIENT;
    public static final ModConfigSpec CLIENT_SPEC;

    static {
        Pair<Server, ModConfigSpec> serverPair = new ModConfigSpec.Builder().configure(Server::new);
        SERVER = serverPair.getLeft();
        SERVER_SPEC = serverPair.getRight();

        Pair<Client, ModConfigSpec> clientPair = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT = clientPair.getLeft();
        CLIENT_SPEC = clientPair.getRight();
    }

    private HollowParryConfig() {
    }

    public static final class Server {
        public final ModConfigSpec.BooleanValue enabled;
        public final ModConfigSpec.DoubleValue parryWindowRatio;
        public final ModConfigSpec.IntValue minParryWindowTicks;
        public final ModConfigSpec.IntValue maxParryWindowTicks;

        public final ModConfigSpec.IntValue hitstopTicks;
        public final ModConfigSpec.IntValue postFreezeInvulnTicks;
        public final ModConfigSpec.IntValue clientHitstopDurationMs;

        public final ModConfigSpec.BooleanValue dealDamageOnDirectParry;
        public final ModConfigSpec.BooleanValue advanceAttackCooldownDuringHitstop;
        public final ModConfigSpec.BooleanValue enableAirSwingClash;
        public final ModConfigSpec.BooleanValue allowMultiMobParry;
        public final ModConfigSpec.BooleanValue allowParryingAttacksOnOthers;
        public final ModConfigSpec.DoubleValue minAttackStrength;

        public final ModConfigSpec.DoubleValue clashReachBonus;
        public final ModConfigSpec.DoubleValue clashHitboxExpansion;
        public final ModConfigSpec.DoubleValue clashArcMinDot;

        public final ModConfigSpec.DoubleValue horizontalRecoil;
        public final ModConfigSpec.DoubleValue mobParryKnockback;
        public final ModConfigSpec.BooleanValue enableDownSlashPogo;
        public final ModConfigSpec.DoubleValue pogoMinPitchDegrees;
        public final ModConfigSpec.DoubleValue pogoBounceVelocity;

        public final ModConfigSpec.IntValue parryStreakWindowTicks;
        public final ModConfigSpec.BooleanValue allowBareHandParry;
        public final ModConfigSpec.BooleanValue onlyWeaponHoldingMobs;
        public final ModConfigSpec.BooleanValue showParryTelegraph;
        public final ModConfigSpec.ConfigValue<List<? extends String>> unparryableMobBlacklist;

        private Server(ModConfigSpec.Builder builder) {
            builder.push("general");
            enabled = builder
                    .comment("Enable Hollow Knight parry (nail clash) mechanics.")
                    .define("enabled", true);
            allowBareHandParry = builder
                    .comment("Allow parrying mob melee swings with an empty hand.")
                    .define("allowBareHandParry", false);
            onlyWeaponHoldingMobs = builder
                    .comment("If true, only mobs holding an item in their main hand can be parried.")
                    .define("onlyWeaponHoldingMobs", false);
            unparryableMobBlacklist = builder
                    .comment("Entity registry IDs that can never be parried (e.g. 'minecraft:creeper').")
                    .defineListAllowEmpty(
                            "unparryableMobBlacklist",
                            List.of("minecraft:creeper"),
                            () -> "",
                            obj -> obj instanceof String s && !s.isBlank()
                    );
            builder.pop();

            builder.push("timing");
            parryWindowRatio = builder
                    .comment("Fraction of a mob's StrikeAfterSwing windup duration (measured backwards from impact) that counts as the active parry window.")
                    .defineInRange("parryWindowRatio", 0.70, 0.10, 1.0);
            minParryWindowTicks = builder
                    .comment("Minimum active parry window length in server ticks (20 ticks = 1s). Default 4 ticks (0.20s).")
                    .defineInRange("minParryWindowTicks", 4, 1, 40);
            maxParryWindowTicks = builder
                    .comment("Maximum active parry window length in server ticks for very slow mob windups.")
                    .defineInRange("maxParryWindowTicks", 8, 1, 60);
            hitstopTicks = builder
                    .comment("Server-side mob freeze duration in ticks on parry. Combined with postFreezeInvulnTicks to form Hollow Knight's 0.25s (5 tick) parry i-frames.")
                    .defineInRange("hitstopTicks", 3, 0, 20);
            postFreezeInvulnTicks = builder
                    .comment("Extra free-movement invulnerability ticks granted AFTER the hitstop freeze ends (matching Hollow Knight's ~2 post-freeze frames).")
                    .defineInRange("postFreezeInvulnTicks", 2, 0, 20);
            clientHitstopDurationMs = builder
                    .comment("Client visual frame-freeze duration in milliseconds upon a successful parry.")
                    .defineInRange("clientHitstopDurationMs", 180, 0, 500);
            parryStreakWindowTicks = builder
                    .comment("Ticks within which consecutive parries increment the clash streak pitch escalation.")
                    .defineInRange("parryStreakWindowTicks", 50, 5, 200);
            builder.pop();

            builder.push("combat");
            dealDamageOnDirectParry = builder
                    .comment("Hollow Knight faithful: when parrying via a direct hit on the mob's body, your normal melee damage still lands. Set false to cancel damage on parry.")
                    .define("dealDamageOnDirectParry", true);
            advanceAttackCooldownDuringHitstop = builder
                    .comment("Hollow Knight faithful: advance the player's attack cooldown timer during hitstop so rapid follow-up slashes can chain-parry.")
                    .define("advanceAttackCooldownDuringHitstop", true);
            enableAirSwingClash = builder
                    .comment("Allow left-clicking empty air toward an attacking mob's blade hitbox to perform a safe-distance clash parry (deals no body damage).")
                    .define("enableAirSwingClash", true);
            allowMultiMobParry = builder
                    .comment("Allow a single air-swing clash to parry multiple mobs swinging simultaneously inside your slash arc.")
                    .define("allowMultiMobParry", true);
            allowParryingAttacksOnOthers = builder
                    .comment("Allow parrying a mob's attack even if its target is another entity (such as a teammate or villager).")
                    .define("allowParryingAttacksOnOthers", true);
            minAttackStrength = builder
                    .comment("Minimum vanilla attack charge scale (0.0 - 1.0) required to trigger a parry. Default 1.0 prevents parrying while a weapon is still on cooldown.")
                    .defineInRange("minAttackStrength", 1.0, 0.0, 1.0);
            clashReachBonus = builder
                    .comment("Extra reach (blocks) added to entity_interaction_range for safe-distance air-swing blade clashes.")
                    .defineInRange("clashReachBonus", 0.65, 0.0, 4.0);
            clashHitboxExpansion = builder
                    .comment("Block expansion applied around a mob's attack bounding box for air-swing blade clash detection.")
                    .defineInRange("clashHitboxExpansion", 0.35, 0.0, 2.0);
            clashArcMinDot = builder
                    .comment("Minimum dot product between player look vector and direction to mob's clash box (-1.0 to 1.0). Default 0.35 (~70 deg half-cone).")
                    .defineInRange("clashArcMinDot", 0.35, -1.0, 0.99);
            showParryTelegraph = builder
                    .comment("Broadcast a brief white glint telegraph when a mob's attack enters the active parry window. Default false.")
                    .define("showParryTelegraph", false);
            builder.pop();

            builder.push("kinematics");
            horizontalRecoil = builder
                    .comment("Horizontal backward recoil impulse applied to the player on ground/horizontal parry. Set to 0.0 for 'Steady Body' behavior.")
                    .defineInRange("horizontalRecoil", 0.26, 0.0, 2.0);
            mobParryKnockback = builder
                    .comment("Subtle knockback impulse applied to the parried mob during a pure blade clash (when vanilla attack knockback does not run).")
                    .defineInRange("mobParryKnockback", 0.32, 0.0, 2.0);
            enableDownSlashPogo = builder
                    .comment("Enable Hollow Knight airborne downward-slash pogo bounce when parrying while airborne and looking down.")
                    .define("enableDownSlashPogo", true);
            pogoMinPitchDegrees = builder
                    .comment("Minimum downward look pitch (degrees, 0 = horizon, 90 = straight down) to trigger airborne pogo parry.")
                    .defineInRange("pogoMinPitchDegrees", 40.0, 10.0, 89.0);
            pogoBounceVelocity = builder
                    .comment("Upward vertical velocity applied on airborne down-slash pogo parry.")
                    .defineInRange("pogoBounceVelocity", 0.56, 0.1, 1.5);
            builder.pop();
        }
    }

    public static final class Client {
        public final ModConfigSpec.BooleanValue enableClientHitstop;
        public final ModConfigSpec.DoubleValue hitstopDurationScale;
        public final ModConfigSpec.BooleanValue enableScreenFlash;
        public final ModConfigSpec.DoubleValue cameraShakeIntensity;
        public final ModConfigSpec.BooleanValue enableSlashVfx;
        public final ModConfigSpec.BooleanValue enableTelegraphVfx;
        public final ModConfigSpec.BooleanValue enableClashParticles;
        public final ModConfigSpec.DoubleValue clashSoundVolume;

        private Client(ModConfigSpec.Builder builder) {
            builder.push("feedback");
            enableClientHitstop = builder
                    .comment("Enable crisp Hollow Knight-style visual frame freeze during parry hitstop.")
                    .define("enableClientHitstop", true);
            hitstopDurationScale = builder
                    .comment("Multiplier applied to the server's clientHitstopDurationMs.")
                    .defineInRange("hitstopDurationScale", 1.0, 0.0, 2.0);
            enableScreenFlash = builder
                    .comment("Render a subtle white impact edge flash upon successful parry.")
                    .define("enableScreenFlash", true);
            cameraShakeIntensity = builder
                    .comment("Camera micro-shake intensity in degrees upon successful parry. Set 0.0 to disable.")
                    .defineInRange("cameraShakeIntensity", 1.35, 0.0, 5.0);
            enableSlashVfx = builder
                    .comment("Render 3D Hollow Knight white cross-slash and ring effects at the clash midpoint.")
                    .define("enableSlashVfx", true);
            enableTelegraphVfx = builder
                    .comment("Render a brief white glint star and END_ROD particles when a mob's swing enters its parryable window. Default false.")
                    .define("enableTelegraphVfx", false);
            enableClashParticles = builder
                    .comment("Spawn metallic spark burst particles at the blade clash point.")
                    .define("enableClashParticles", true);
            clashSoundVolume = builder
                    .comment("Master volume multiplier for metallic parry clash sound effects.")
                    .defineInRange("clashSoundVolume", 1.0, 0.0, 2.0);
            builder.pop();
        }
    }
}

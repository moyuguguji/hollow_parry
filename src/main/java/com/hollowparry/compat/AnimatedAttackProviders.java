package com.hollowparry.compat;

import com.hollowparry.HollowParryMod;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-hard-dependency reflective adapters that inspect active animation/state-machine attacks
 * for Cataclysm and Mowzie's Mobs (and any compatible animated boss mod).
 *
 * <p>Supported provider IDs:</p>
 * <ul>
 *   <li>{@code cataclysm_animation} - Lionfish API {@code IAnimatedEntity} (e.g. Ignis, Ender Guardian, Deepling Brute)</li>
 *   <li>{@code cataclysm_state} - Cataclysm {@code Internal_Animation_Monster} ({@code getAttackState()} + {@code attackTicks})</li>
 *   <li>{@code mowzies_llibrary} - Mowzie's Mobs {@code MowzieLLibraryEntity} (e.g. Ferrous Wroughtnaut, Frostmaw)</li>
 *   <li>{@code mowzies_ability} - Mowzie's Mobs {@code MowzieGeckoEntity} ({@code getActiveAbility()} + {@code getTicksInUse()})</li>
 *   <li>{@code auto} - Auto-detects the appropriate provider per entity class and caches the result.</li>
 * </ul>
 */
public final class AnimatedAttackProviders {
    public static final String PROVIDER_AUTO = "auto";
    public static final String PROVIDER_CATACLYSM_ANIMATION = "cataclysm_animation";
    public static final String PROVIDER_CATACLYSM_STATE = "cataclysm_state";
    public static final String PROVIDER_MOWZIES_LLIBRARY = "mowzies_llibrary";
    public static final String PROVIDER_MOWZIES_ABILITY = "mowzies_ability";

    private static final Map<String, Provider> PROVIDERS = new LinkedHashMap<>();
    private static final Map<Class<?>, Provider> AUTO_CLASS_CACHE = new ConcurrentHashMap<>();
    private static final Provider NONE = mob -> null;

    static {
        PROVIDERS.put(PROVIDER_CATACLYSM_ANIMATION, new StaticFieldAnimationProvider(
                PROVIDER_CATACLYSM_ANIMATION,
                "com.github.L_Ender.lionfishapi.server.animation.IAnimatedEntity",
                "com.github.L_Ender.lionfishapi.server.animation.Animation"
        ));
        PROVIDERS.put(PROVIDER_CATACLYSM_STATE, new CataclysmInternalStateProvider());
        PROVIDERS.put(PROVIDER_MOWZIES_LLIBRARY, new StaticFieldAnimationProvider(
                PROVIDER_MOWZIES_LLIBRARY,
                "com.ilexiconn.llibrary.server.animation.IAnimatedEntity",
                "com.ilexiconn.llibrary.server.animation.Animation"
        ));
        PROVIDERS.put(PROVIDER_MOWZIES_ABILITY, new MowzieGeckoAbilityProvider());
    }

    private AnimatedAttackProviders() {
    }

    @Nullable
    public static ActiveAttackState inspect(Mob mob, String providerId) {
        if (mob == null) {
            return null;
        }
        if (providerId == null || providerId.isEmpty() || PROVIDER_AUTO.equals(providerId)) {
            Provider resolved = AUTO_CLASS_CACHE.computeIfAbsent(mob.getClass(), AnimatedAttackProviders::resolveAutoProvider);
            return resolved == NONE ? null : resolved.inspect(mob);
        }
        Provider provider = PROVIDERS.get(providerId);
        return provider == null ? null : provider.inspect(mob);
    }

    private static Provider resolveAutoProvider(Class<?> clazz) {
        for (Provider candidate : PROVIDERS.values()) {
            if (candidate.supportsClass(clazz)) {
                return candidate;
            }
        }
        return NONE;
    }

    public record ActiveAttackState(String providerId, String attackId, int currentTick) {
    }

    @FunctionalInterface
    public interface Provider {
        @Nullable
        ActiveAttackState inspect(Mob mob);

        default boolean supportsClass(Class<?> clazz) {
            return false;
        }
    }

    /**
     * Generic adapter for LLibrary / LionfishAPI {@code IAnimatedEntity} entities.
     * Maps static {@code Animation} constants on the entity class to their Java field names
     * (e.g. {@code SWING_ATTACK}, {@code SHIELD_SMASH_ATTACK}, {@code VERTICAL_ATTACK_ANIMATION})
     * via a one-time O(1) {@link IdentityHashMap} cache per entity class.
     */
    private static final class StaticFieldAnimationProvider implements Provider {
        private final String providerId;
        private final String animatedInterfaceName;
        private final String animationClassName;

        private volatile boolean initialized;
        @Nullable
        private Class<?> animatedInterface;
        @Nullable
        private Class<?> animationClass;
        @Nullable
        private Object noAnimationSentinel;
        @Nullable
        private Method getAnimationMethod;
        @Nullable
        private Method getAnimationTickMethod;

        private final Map<Class<?>, IdentityHashMap<Object, String>> fieldNameCache = new ConcurrentHashMap<>();

        private StaticFieldAnimationProvider(String providerId, String animatedInterfaceName, String animationClassName) {
            this.providerId = providerId;
            this.animatedInterfaceName = animatedInterfaceName;
            this.animationClassName = animationClassName;
        }

        private void ensureInitialized() {
            if (initialized) {
                return;
            }
            synchronized (this) {
                if (initialized) {
                    return;
                }
                try {
                    Class<?> iface = Class.forName(animatedInterfaceName);
                    Class<?> animCls = Class.forName(animationClassName);
                    Method getAnim = iface.getMethod("getAnimation");
                    Method getTick = iface.getMethod("getAnimationTick");
                    Object sentinel = null;
                    try {
                        Field noAnim = iface.getField("NO_ANIMATION");
                        sentinel = noAnim.get(null);
                    } catch (ReflectiveOperationException ignored) {
                    }
                    this.animatedInterface = iface;
                    this.animationClass = animCls;
                    this.getAnimationMethod = getAnim;
                    this.getAnimationTickMethod = getTick;
                    this.noAnimationSentinel = sentinel;
                } catch (ClassNotFoundException ignored) {
                    // Optional mod not installed
                } catch (ReflectiveOperationException ex) {
                    HollowParryMod.LOGGER.warn("Failed to initialize {} provider: {}", providerId, ex.getMessage());
                } finally {
                    initialized = true;
                }
            }
        }

        @Override
        public boolean supportsClass(Class<?> clazz) {
            ensureInitialized();
            return animatedInterface != null && animatedInterface.isAssignableFrom(clazz);
        }

        @Override
        @Nullable
        public ActiveAttackState inspect(Mob mob) {
            ensureInitialized();
            if (animatedInterface == null || !animatedInterface.isInstance(mob) || getAnimationMethod == null || getAnimationTickMethod == null) {
                return null;
            }
            try {
                Object anim = getAnimationMethod.invoke(mob);
                if (anim == null || anim == noAnimationSentinel) {
                    return null;
                }
                IdentityHashMap<Object, String> map = fieldNameCache.computeIfAbsent(mob.getClass(), this::scanStaticAnimationFields);
                String name = map.get(anim);
                if (name == null || "NO_ANIMATION".equals(name)) {
                    return null;
                }
                int tick = (Integer) getAnimationTickMethod.invoke(mob);
                return new ActiveAttackState(providerId, name, tick);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }

        private IdentityHashMap<Object, String> scanStaticAnimationFields(Class<?> entityClass) {
            IdentityHashMap<Object, String> map = new IdentityHashMap<>();
            Class<?> cursor = entityClass;
            while (cursor != null && cursor != Object.class) {
                for (Field field : cursor.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (animationClass != null && animationClass.isAssignableFrom(field.getType())) {
                        try {
                            field.setAccessible(true);
                            Object value = field.get(null);
                            if (value != null && !map.containsKey(value)) {
                                map.put(value, field.getName());
                            }
                        } catch (ReflectiveOperationException ignored) {
                        }
                    }
                }
                cursor = cursor.getSuperclass();
            }
            return map;
        }
    }

    /**
     * Adapter for Cataclysm {@code Internal_Animation_Monster} ({@code getAttackState()} + {@code attackTicks}).
     */
    private static final class CataclysmInternalStateProvider implements Provider {
        private static final String CLASS_NAME =
                "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.Internal_Animation_Monster";

        private volatile boolean initialized;
        @Nullable
        private Class<?> baseClass;
        @Nullable
        private Method getAttackStateMethod;
        @Nullable
        private Field attackTicksField;

        private void ensureInitialized() {
            if (initialized) {
                return;
            }
            synchronized (this) {
                if (initialized) {
                    return;
                }
                try {
                    Class<?> cls = Class.forName(CLASS_NAME);
                    Method getState = cls.getMethod("getAttackState");
                    Field ticksField = cls.getField("attackTicks");
                    this.baseClass = cls;
                    this.getAttackStateMethod = getState;
                    this.attackTicksField = ticksField;
                } catch (ClassNotFoundException ignored) {
                    // Cataclysm not installed
                } catch (ReflectiveOperationException ex) {
                    HollowParryMod.LOGGER.warn("Failed to initialize {} provider: {}", PROVIDER_CATACLYSM_STATE, ex.getMessage());
                } finally {
                    initialized = true;
                }
            }
        }

        @Override
        public boolean supportsClass(Class<?> clazz) {
            ensureInitialized();
            return baseClass != null && baseClass.isAssignableFrom(clazz);
        }

        @Override
        @Nullable
        public ActiveAttackState inspect(Mob mob) {
            ensureInitialized();
            if (baseClass == null || !baseClass.isInstance(mob) || getAttackStateMethod == null || attackTicksField == null) {
                return null;
            }
            try {
                int state = (Integer) getAttackStateMethod.invoke(mob);
                if (state <= 0) {
                    return null;
                }
                int tick = attackTicksField.getInt(mob);
                return new ActiveAttackState(PROVIDER_CATACLYSM_STATE, Integer.toString(state), tick);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }
    }

    /**
     * Adapter for Mowzie's Mobs {@code MowzieGeckoEntity} ({@code getActiveAbility()} ->
     * {@code getAbilityType().getName()} + {@code getTicksInUse()}).
     */
    private static final class MowzieGeckoAbilityProvider implements Provider {
        private static final String ENTITY_CLASS = "com.bobmowzie.mowziesmobs.server.entity.MowzieGeckoEntity";
        private static final String ABILITY_CLASS = "com.bobmowzie.mowziesmobs.server.ability.Ability";
        private static final String ABILITY_TYPE_CLASS = "com.bobmowzie.mowziesmobs.server.ability.AbilityType";

        private volatile boolean initialized;
        @Nullable
        private Class<?> baseClass;
        @Nullable
        private Method getActiveAbilityMethod;
        @Nullable
        private Method getAbilityTypeMethod;
        @Nullable
        private Method getTicksInUseMethod;
        @Nullable
        private Method getNameMethod;

        private void ensureInitialized() {
            if (initialized) {
                return;
            }
            synchronized (this) {
                if (initialized) {
                    return;
                }
                try {
                    Class<?> entityCls = Class.forName(ENTITY_CLASS);
                    Class<?> abilityCls = Class.forName(ABILITY_CLASS);
                    Class<?> abilityTypeCls = Class.forName(ABILITY_TYPE_CLASS);
                    this.baseClass = entityCls;
                    this.getActiveAbilityMethod = entityCls.getMethod("getActiveAbility");
                    this.getAbilityTypeMethod = abilityCls.getMethod("getAbilityType");
                    this.getTicksInUseMethod = abilityCls.getMethod("getTicksInUse");
                    this.getNameMethod = abilityTypeCls.getMethod("getName");
                } catch (ClassNotFoundException ignored) {
                    // Mowzie's Mobs not installed
                } catch (ReflectiveOperationException ex) {
                    HollowParryMod.LOGGER.warn("Failed to initialize {} provider: {}", PROVIDER_MOWZIES_ABILITY, ex.getMessage());
                } finally {
                    initialized = true;
                }
            }
        }

        @Override
        public boolean supportsClass(Class<?> clazz) {
            ensureInitialized();
            return baseClass != null && baseClass.isAssignableFrom(clazz);
        }

        @Override
        @Nullable
        public ActiveAttackState inspect(Mob mob) {
            ensureInitialized();
            if (baseClass == null || !baseClass.isInstance(mob) || getActiveAbilityMethod == null) {
                return null;
            }
            try {
                Object ability = getActiveAbilityMethod.invoke(mob);
                if (ability == null) {
                    return null;
                }
                Object abilityType = getAbilityTypeMethod.invoke(ability);
                if (abilityType == null) {
                    return null;
                }
                Object rawName = getNameMethod.invoke(abilityType);
                if (!(rawName instanceof String name) || name.isEmpty()) {
                    return null;
                }
                int tick = (Integer) getTicksInUseMethod.invoke(ability);
                return new ActiveAttackState(PROVIDER_MOWZIES_ABILITY, name, tick);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }
    }
}

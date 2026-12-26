package com.hollowparry.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hollowparry.HollowParryMod;
import com.hollowparry.data.AttackParryRule.AttackMoveRule;
import com.hollowparry.data.AttackParryRule.EntityAttackRuleSet;
import com.hollowparry.data.AttackParryRule.ParryTickWindow;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads data-driven animated boss / mob attack parry rules from
 * {@code data/<namespace>/hollow_parry/attack_rules/*.json} (supports {@code /reload}).
 */
public final class AttackRuleManager extends SimpleJsonResourceReloadListener {
    public static final String FOLDER = "hollow_parry/attack_rules";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<String, EntityAttackRuleSet> RULES_BY_ENTITY_ID = new ConcurrentHashMap<>();
    private static final Map<EntityType<?>, EntityAttackRuleSet> RESOLVED_CACHE = new ConcurrentHashMap<>();

    public AttackRuleManager() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<String, EntityAttackRuleSet> loaded = new LinkedHashMap<>();

        // Process in deterministic key order so datapack overrides apply predictably.
        List<Map.Entry<ResourceLocation, JsonElement>> sorted = new ArrayList<>(entries.entrySet());
        sorted.sort(Map.Entry.comparingByKey());

        for (Map.Entry<ResourceLocation, JsonElement> entry : sorted) {
            ResourceLocation fileId = entry.getKey();
            JsonElement raw = entry.getValue();
            if (!raw.isJsonObject()) {
                HollowParryMod.LOGGER.warn("Ignoring hollow_parry attack rule {}: root must be a JSON object", fileId);
                continue;
            }
            try {
                ParsedRuleFile parsed = parseRuleFile(raw.getAsJsonObject(), fileId.toString());
                for (EntityAttackRuleSet ruleSet : parsed.ruleSets()) {
                    EntityAttackRuleSet existing = loaded.get(ruleSet.entityId());
                    if (existing == null) {
                        loaded.put(ruleSet.entityId(), ruleSet);
                    } else {
                        loaded.put(ruleSet.entityId(), existing.mergeWith(ruleSet, parsed.replace()));
                    }
                }
            } catch (RuntimeException ex) {
                HollowParryMod.LOGGER.error("Failed to parse hollow_parry attack rule {}: {}", fileId, ex.getMessage());
            }
        }

        RULES_BY_ENTITY_ID.clear();
        RULES_BY_ENTITY_ID.putAll(loaded);
        RESOLVED_CACHE.clear();

        HollowParryMod.LOGGER.info("Loaded {} hollow_parry data-driven entity attack rule set(s)", loaded.size());
    }

    /**
     * Parses a JSON rule document into one or more entity rule sets (supports both {@code "entity"}
     * and {@code "entities"} array). Public for unit testing.
     */
    public static ParsedRuleFile parseRuleFile(JsonObject root, String sourceName) {
        List<String> entityIds = new ArrayList<>();
        if (root.has("entity") && root.get("entity").isJsonPrimitive()) {
            String single = root.get("entity").getAsString().trim();
            if (!single.isEmpty()) {
                entityIds.add(single);
            }
        }
        if (root.has("entities") && root.get("entities").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("entities")) {
                if (el.isJsonPrimitive()) {
                    String id = el.getAsString().trim();
                    if (!id.isEmpty()) {
                        entityIds.add(id);
                    }
                }
            }
        }
        if (entityIds.isEmpty()) {
            throw new IllegalArgumentException("Missing 'entity' or 'entities' field in " + sourceName);
        }

        String provider = root.has("provider") && root.get("provider").isJsonPrimitive()
                ? root.get("provider").getAsString().trim()
                : "auto";
        boolean replace = root.has("replace") && root.get("replace").getAsBoolean();
        boolean freezeMobOnParry = root.has("freeze_mob_on_parry") && root.get("freeze_mob_on_parry").getAsBoolean();
        double reachBonus = root.has("reach_bonus") ? Math.max(0.0, root.get("reach_bonus").getAsDouble()) : 1.5;
        int graceTicks = root.has("damage_immune_grace_ticks")
                ? Math.max(0, root.get("damage_immune_grace_ticks").getAsInt())
                : 2;

        Map<String, AttackMoveRule> attacks = new LinkedHashMap<>();
        if (root.has("attacks") && root.get("attacks").isJsonArray()) {
            JsonArray arr = root.getAsJsonArray("attacks");
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    continue;
                }
                AttackMoveRule move = parseMoveRule(el.getAsJsonObject());
                attacks.put(move.id(), move);
            }
        }

        Map<String, AttackMoveRule> immutableAttacks = Collections.unmodifiableMap(attacks);
        List<EntityAttackRuleSet> result = new ArrayList<>(entityIds.size());
        for (String entityId : entityIds) {
            result.add(new EntityAttackRuleSet(
                    entityId,
                    provider,
                    freezeMobOnParry,
                    reachBonus,
                    graceTicks,
                    immutableAttacks
            ));
        }
        return new ParsedRuleFile(replace, result);
    }

    private static AttackMoveRule parseMoveRule(JsonObject obj) {
        if (!obj.has("id")) {
            throw new IllegalArgumentException("Attack entry missing required 'id' field");
        }
        String id = obj.get("id").getAsString().trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Attack entry 'id' must not be empty");
        }
        String label = obj.has("label") && obj.get("label").isJsonPrimitive() ? obj.get("label").getAsString() : null;
        boolean parryable = !obj.has("parryable") || obj.get("parryable").getAsBoolean();
        Boolean freezeOverride = obj.has("freeze_mob_on_parry") ? obj.get("freeze_mob_on_parry").getAsBoolean() : null;
        Double reachOverride = obj.has("reach_bonus") ? Math.max(0.0, obj.get("reach_bonus").getAsDouble()) : null;

        List<ParryTickWindow> windows = new ArrayList<>();
        if (parryable && obj.has("windows") && obj.get("windows").isJsonArray()) {
            JsonArray winArr = obj.getAsJsonArray("windows");
            int idx = 0;
            for (JsonElement wEl : winArr) {
                if (!wEl.isJsonObject()) {
                    continue;
                }
                JsonObject wObj = wEl.getAsJsonObject();
                int startTick = wObj.get("start_tick").getAsInt();
                int hitTick = wObj.get("hit_tick").getAsInt();
                if (hitTick < startTick) {
                    throw new IllegalArgumentException("Invalid window in attack '" + id + "': hit_tick < start_tick");
                }
                String wLabel = wObj.has("label") && wObj.get("label").isJsonPrimitive()
                        ? wObj.get("label").getAsString()
                        : null;
                windows.add(new ParryTickWindow(startTick, hitTick, idx++, wLabel));
            }
        }
        return new AttackMoveRule(id, label, parryable, Collections.unmodifiableList(windows), freezeOverride, reachOverride);
    }

    @Nullable
    public static EntityAttackRuleSet getRulesFor(Mob mob) {
        if (mob == null) {
            return null;
        }
        return getRulesFor(mob.getType());
    }

    @Nullable
    public static EntityAttackRuleSet getRulesFor(EntityType<?> type) {
        if (type == null || RULES_BY_ENTITY_ID.isEmpty()) {
            return null;
        }
        EntityAttackRuleSet cached = RESOLVED_CACHE.get(type);
        if (cached != null) {
            return cached;
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (key == null) {
            return null;
        }
        EntityAttackRuleSet rule = RULES_BY_ENTITY_ID.get(key.toString());
        if (rule != null) {
            RESOLVED_CACHE.put(type, rule);
        }
        return rule;
    }

    public static boolean hasRulesFor(EntityType<?> type) {
        return getRulesFor(type) != null;
    }

    public static Map<String, EntityAttackRuleSet> getAllRules() {
        return Collections.unmodifiableMap(RULES_BY_ENTITY_ID);
    }

    public static void clear() {
        RULES_BY_ENTITY_ID.clear();
        RESOLVED_CACHE.clear();
    }

    public record ParsedRuleFile(boolean replace, List<EntityAttackRuleSet> ruleSets) {
    }
}

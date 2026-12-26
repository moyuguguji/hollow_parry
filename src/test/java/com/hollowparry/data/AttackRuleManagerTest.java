package com.hollowparry.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hollowparry.data.AttackParryRule.AttackMoveRule;
import com.hollowparry.data.AttackParryRule.EntityAttackRuleSet;
import com.hollowparry.data.AttackParryRule.ParryTickWindow;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttackRuleManagerTest {

    private static final List<String> BUILTIN_RULE_FILES = List.of(
            "cataclysm_ignis.json",
            "cataclysm_maledictus.json",
            "cataclysm_scylla.json",
            "cataclysm_ignited_berserker.json",
            "cataclysm_kobolediator.json",
            "cataclysm_wadjet.json",
            "cataclysm_aptrgangr.json",
            "cataclysm_deepling_brute.json",
            "mowzies_ferrous_wroughtnaut.json",
            "mowzies_frostmaw.json",
            "mowzies_umvuthana.json",
            "mowzies_elokosa.json"
    );

    private JsonObject loadResourceJson(String fileName) throws IOException {
        String path = "data/hollow_parry/hollow_parry/attack_rules/" + fileName;
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(is, "Missing built-in rule resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void allBuiltinRuleFilesParseCleanly() throws IOException {
        for (String file : BUILTIN_RULE_FILES) {
            JsonObject json = loadResourceJson(file);
            AttackRuleManager.ParsedRuleFile parsed = AttackRuleManager.parseRuleFile(json, file);
            assertFalse(parsed.ruleSets().isEmpty(), file + " must declare at least one entity");
            for (EntityAttackRuleSet ruleSet : parsed.ruleSets()) {
                assertFalse(ruleSet.attacks().isEmpty(), file + " must declare at least one attack rule");
            }
        }
    }

    @Test
    void ignisRulesDistinguishSwordSlashesFromShieldSmashAndBodyCheck() throws IOException {
        AttackRuleManager.ParsedRuleFile parsed =
                AttackRuleManager.parseRuleFile(loadResourceJson("cataclysm_ignis.json"), "cataclysm_ignis.json");
        EntityAttackRuleSet ignis = parsed.ruleSets().get(0);
        assertEquals("cataclysm:ignis", ignis.entityId());
        assertEquals("cataclysm_animation", ignis.provider());

        // Sword vertical slash (hit at tick 24)
        AttackMoveRule swing = ignis.getMoveRule("SWING_ATTACK");
        assertNotNull(swing);
        assertTrue(swing.parryable());
        assertNull(swing.findActiveWindow(10));
        assertNotNull(swing.findActiveWindow(20));
        assertNotNull(swing.findActiveWindow(24));
        assertNull(swing.findActiveWindow(25));

        // Shield smash MUST NOT be parryable at any tick
        AttackMoveRule shieldSmash = ignis.getMoveRule("SHIELD_SMASH_ATTACK");
        assertNotNull(shieldSmash);
        assertFalse(shieldSmash.parryable());
        assertNull(shieldSmash.findActiveWindow(34));

        // Body check shield rush MUST NOT be parryable
        AttackMoveRule bodyCheck = ignis.getMoveRule("BODY_CHECK_ATTACK1");
        assertNotNull(bodyCheck);
        assertFalse(bodyCheck.parryable());
        assertNull(bodyCheck.findActiveWindow(25));

        // COMBO2: tick 32 body check is excluded, while ticks 59, 74, 108 sword slashes are parryable!
        AttackMoveRule combo2 = ignis.getMoveRule("COMBO2");
        assertNotNull(combo2);
        assertTrue(combo2.parryable());
        assertNull(combo2.findActiveWindow(32), "Tick 32 body check inside COMBO2 must not be parryable");
        ParryTickWindow w1 = combo2.findActiveWindow(59);
        ParryTickWindow w2 = combo2.findActiveWindow(74);
        ParryTickWindow w3 = combo2.findActiveWindow(108);
        assertNotNull(w1);
        assertNotNull(w2);
        assertNotNull(w3);
        assertEquals(0, w1.windowIndex());
        assertEquals(1, w2.windowIndex());
        assertEquals(2, w3.windowIndex());
    }

    @Test
    void wroughtnautRulesAllowAxeSwingsAndBlockStomp() throws IOException {
        AttackRuleManager.ParsedRuleFile parsed = AttackRuleManager.parseRuleFile(
                loadResourceJson("mowzies_ferrous_wroughtnaut.json"), "mowzies_ferrous_wroughtnaut.json");
        EntityAttackRuleSet wrought = parsed.ruleSets().get(0);
        assertEquals("mowziesmobs:ferrous_wroughtnaut", wrought.entityId());
        assertEquals("mowzies_llibrary", wrought.provider());

        assertNotNull(wrought.getMoveRule("ATTACK_ANIMATION").findActiveWindow(27));
        assertNotNull(wrought.getMoveRule("ATTACK_TWICE_ANIMATION").findActiveWindow(12));
        assertNotNull(wrought.getMoveRule("ATTACK_THRICE_ANIMATION").findActiveWindow(24));
        assertNotNull(wrought.getMoveRule("VERTICAL_ATTACK_ANIMATION").findActiveWindow(27));
        assertFalse(wrought.getMoveRule("STOMP_ATTACK_ANIMATION").parryable());
        assertNull(wrought.getMoveRule("STOMP_ATTACK_ANIMATION").findActiveWindow(12));
    }

    @Test
    void datapackMergeAndReplaceSemanticsWorkCorrectly() {
        String baseJson = """
                {
                  "entity": "example:boss",
                  "provider": "cataclysm_animation",
                  "attacks": [
                    { "id": "SLASH", "parryable": true, "windows": [ { "start_tick": 10, "hit_tick": 15 } ] },
                    { "id": "SHIELD", "parryable": false }
                  ]
                }
                """;
        String mergeJson = """
                {
                  "entity": "example:boss",
                  "replace": false,
                  "attacks": [
                    { "id": "SHIELD", "parryable": true, "windows": [ { "start_tick": 20, "hit_tick": 25 } ] }
                  ]
                }
                """;
        String replaceJson = """
                {
                  "entity": "example:boss",
                  "replace": true,
                  "attacks": [
                    { "id": "ONLY_MOVE", "parryable": true, "windows": [ { "start_tick": 5, "hit_tick": 10 } ] }
                  ]
                }
                """;

        EntityAttackRuleSet base = AttackRuleManager.parseRuleFile(JsonParser.parseString(baseJson).getAsJsonObject(), "base").ruleSets().get(0);
        AttackRuleManager.ParsedRuleFile mergeParsed = AttackRuleManager.parseRuleFile(JsonParser.parseString(mergeJson).getAsJsonObject(), "merge");
        EntityAttackRuleSet merged = base.mergeWith(mergeParsed.ruleSets().get(0), mergeParsed.replace());

        assertTrue(merged.getMoveRule("SLASH").parryable());
        assertTrue(merged.getMoveRule("SHIELD").parryable());
        assertNotNull(merged.getMoveRule("SHIELD").findActiveWindow(24));

        AttackRuleManager.ParsedRuleFile replaceParsed = AttackRuleManager.parseRuleFile(JsonParser.parseString(replaceJson).getAsJsonObject(), "replace");
        EntityAttackRuleSet replaced = merged.mergeWith(replaceParsed.ruleSets().get(0), replaceParsed.replace());
        assertNull(replaced.getMoveRule("SLASH"));
        assertNotNull(replaced.getMoveRule("ONLY_MOVE"));
    }
}

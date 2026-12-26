package com.restor.magicka;

import com.mojang.authlib.GameProfile;

import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

import java.util.*;

@GameTestHolder(Magicka.ID)
@PrefixGameTestTemplate(false)
public final class SettingsGameTests {
    static FakePlayer operator(GameTestHelper h) {
        return new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "SettingsTester")) {
            @Override
            public boolean hasPermissions(int level) {
                return level <= 2;
            }
        };
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void categoriesCoverAllSettings(GameTestHelper h) {
        var values = ConfigCommand.values();
        h.assertTrue(
                values.keySet().stream().allMatch(k -> SettingsData.category(k) != null),
                "Every setting is categorized");
        h.assertTrue(
                BalanceConfig.MODE.getDefault() == BalanceConfig.Mode.MANA,
                "Mana is the default balance mode");
        h.assertTrue(
                values.keySet().stream().filter(k -> k.startsWith("balance.")).count() == 40,
                "All balance settings included");
        h.assertTrue(
                SettingsData.category("balance.manaCapacity") == SettingsData.Category.MANA
                        && SettingsData.category("balance.healthToManaCost")
                                == SettingsData.Category.MANA
                        && SettingsData.category("balance.spellOverrides")
                                == SettingsData.Category.LIMITS
                        && SettingsData.category("mageLevels") == SettingsData.Category.PROGRESSION,
                "Categories follow meaning");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void validatesNumbersEnumsAndLists(GameTestHelper h) {
        h.assertTrue(
                SettingsData.parse("balance.mode", "MANA") == BalanceConfig.Mode.MANA,
                "Enum recognized");
        h.assertTrue(
                SettingsData.parse("balance.manaCapacity", "-1") == null
                        && SettingsData.parse("balance.manaCapacity", "NaN") == null,
                "Invalid numbers refused");
        h.assertTrue(
                SettingsData.valid(
                        "balance.groupCooldownTicks", List.of("burst=40", "custom_group=0")),
                "Custom groups supported");
        h.assertFalse(
                SettingsData.valid("balance.groupCooldownTicks", List.of("burst=-1")),
                "Negative cooldown rejected");
        h.assertFalse(
                SettingsData.valid("balance.groupCooldownTicks", List.of("burst=NaN")),
                "Nonfinite cooldown rejected");
        h.assertTrue(
                SettingsData.valid("balance.elementCooldownTicks", List.of("magma=30", "fire=10")),
                "Element names recognized");
        h.assertFalse(
                SettingsData.valid("balance.elementCooldownTicks", List.of("fier=30")),
                "Unknown element names rejected instead of ignored");
        h.assertTrue(
                SettingsData.valid(
                        "balance.spellOverrides",
                        List.of("magicka:firebomb|group=custom|cooldown=40|mana=10")),
                "Valid override supported");
        h.assertFalse(
                SettingsData.valid("balance.spellOverrides", List.of("magicka:firebomb|typo=10")),
                "Unknown override fields rejected");
        h.assertFalse(
                SettingsData.valid(
                        "balance.spellOverrides", List.of("magicka:firebomb|mana=1|mana=2")),
                "Duplicate fields rejected");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void commandExamplesRoundTrip(GameTestHelper h) {
        ConfigCommand.values()
                .forEach(
                        (key, value) -> {
                            String prefix = "/spellweaver config " + key + " ",
                                    command = SettingsData.command(key, value.getDefault());
                            h.assertTrue(
                                    command.startsWith(prefix), "Command targets the exact key");
                            Object parsed =
                                    SettingsData.parse(key, command.substring(prefix.length()));
                            h.assertTrue(
                                    Objects.equals(parsed, value.getDefault()),
                                    "Command retains the typed value for " + key);
                        });
        var rows = List.of("magicka:firebomb|group=firebomb|cooldown=60|mana=20");
        String command = SettingsData.command("balance.spellOverrides", rows);
        h.assertTrue(
                command.contains("cooldown=60") && !command.contains("u003d"),
                "Readable list commands preserve equals and pipes");
        h.assertTrue(
                SettingsData.parse(
                                "balance.spellOverrides",
                                command.substring(
                                        "/spellweaver config balance.spellOverrides ".length()))
                        .equals(rows),
                "List command parses without losing data");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void nonOperatorsCannotChangeSettings(GameTestHelper h) {
        var p = RecipeGameTests.caster(h);
        var before = BalanceConfig.MODE.get();
        h.assertFalse(
                SettingsData.authorized(p), "Fake survival player has no operator permission");
        SettingsData.apply(p, new MagicNetwork.SettingsUpdate(1, "{\"balance.mode\":\"OFF\"}"));
        h.assertTrue(BalanceConfig.MODE.get() == before, "Unauthorized payload has no effect");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void invalidBatchIsAtomic(GameTestHelper h) {
        var p = operator(h);
        var mode = BalanceConfig.MODE.get();
        double mana = BalanceConfig.MANA_MAX.get();
        SettingsData.apply(
                p,
                new MagicNetwork.SettingsUpdate(
                        1, "{\"balance.mode\":\"MANA\",\"balance.manaCapacity\":-1}"));
        h.assertTrue(
                BalanceConfig.MODE.get() == mode && BalanceConfig.MANA_MAX.get() == mana,
                "One invalid field refuses the whole batch");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void operatorBatchSavesAndRateLimits(GameTestHelper h) {
        var p = operator(h);
        var mode = BalanceConfig.MODE.get();
        double mana = BalanceConfig.MANA_MAX.get();
        try {
            SettingsData.apply(
                    p,
                    new MagicNetwork.SettingsUpdate(
                            1, "{\"balance.mode\":\"MANA\",\"balance.manaCapacity\":175}"));
            h.assertTrue(
                    BalanceConfig.MODE.get() == BalanceConfig.Mode.MANA
                            && BalanceConfig.MANA_MAX.get() == 175,
                    "Operator changes saved together");
            SettingsData.apply(
                    p, new MagicNetwork.SettingsUpdate(2, "{\"balance.manaCapacity\":200}"));
            h.assertTrue(BalanceConfig.MANA_MAX.get() == 175, "Repeated immediate writes refused");
        } finally {
            BalanceConfig.MODE.set(mode);
            BalanceConfig.MANA_MAX.set(mana);
            BalanceConfig.MODE.save();
            SettingsData.forget(p.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "settings_audit")
    public static void consoleCommandsApplyAndRejectInvalidLists(GameTestHelper h) {
        try (var f = new SettingsApplicationGameTests.Fixture(h)) {
            var commands = h.getLevel().getServer().getCommands();
            var source = h.getLevel().getServer().createCommandSourceStack();
            commands.performPrefixedCommand(source, "spellweaver config balance.manaBaseCost 17");
            h.assertTrue(
                    BalanceConfig.MANA_BASE.get() == 17, "Console command applies resource cost");
            var before = List.copyOf(BalanceConfig.ELEMENT_TICKS.get());
            commands.performPrefixedCommand(
                    source, "spellweaver config balance.elementCooldownTicks [\"fier=30\"]");
            h.assertTrue(
                    BalanceConfig.ELEMENT_TICKS.get().equals(before),
                    "Command rejects unknown elements without changing config");
            commands.performPrefixedCommand(
                    source, "spellweaver config balance.manaBaseCost default");
            h.assertTrue(
                    BalanceConfig.MANA_BASE.get().equals(BalanceConfig.MANA_BASE.getDefault()),
                    "Command reset applies default");
            var state = new SpellBalance.State(100);
            state.recovery = 200;
            f.update(
                    Map.of(
                            "balance.mode",
                            BalanceConfig.Mode.DEFAULT,
                            "balance.cooldownMultiplier",
                            0.0));
            h.assertTrue(
                    SpellBalance.waitTicks(state, null, 100) == 0,
                    "Idle HUD hides disabled cooldown timers");
            f.update(
                    Map.of(
                            "balance.mode",
                            BalanceConfig.Mode.MANA,
                            "balance.cooldownMultiplier",
                            1.0));
            h.assertTrue(
                    SpellBalance.waitTicks(state, null, 100) == 0,
                    "Mana-only mode does not show old recovery in idle HUD");
        }
        h.succeed();
    }
}

package com.restor.magicka;

import net.minecraftforge.event.TickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder(Magicka.ID)
@PrefixGameTestTemplate(false)
public final class MagicGameTests {
    @GameTest(template = "empty")
    public static void formulas(GameTestHelper helper) {
        Formula f = new Formula();
        for (int i = 0; i < Formula.MAX; i++) Check.assertTrue(helper,f.add(Element.EARTH), "Element accepted within capacity");
        Check.assertFalse(helper,f.add(Element.FIRE), "Sixth element must be rejected");
        Check.assertTrue(helper,f.budget() == 28 && f.count(Element.EARTH) == 5, "Earth x5 budget");
        // All 37,448 possible non-empty input sequences survive the network encoding.
        for (int length = 1; length <= Formula.MAX; length++) {
            int count = (int) Math.pow(8, length);
            for (int sequence = 0; sequence < count; sequence++) {
                Formula input = new Formula(); int value = sequence;
                for (int slot = 0; slot < length; slot++) { input.add(Element.values()[value % 8]); value /= 8; }
                Check.assertTrue(helper,input.elements().equals(Formula.unpack(input.packed()).elements()), "Formula round trip");
                Formula reverse = new Formula(); var reversed=new java.util.ArrayList<>(input.elements());java.util.Collections.reverse(reversed);reversed.forEach(reverse::add);
                Check.assertTrue(helper,input.key().equals(reverse.key()) && input.key().hashCode()==reverse.key().hashCode(), "Order independent keys");
                Check.assertTrue(helper,RecipeRegistry.resolve(input.key())==RecipeRegistry.resolve(reverse.key()), "Order independent recipe resolution");
            }
        }
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void beamStylesCoverElements(GameTestHelper helper) {
        BeamStyle fire=BeamStyle.of(new SpellFormula(3,0,0,0,0,0,0,0));
        BeamStyle bolt=BeamStyle.of(new SpellFormula(0,0,0,3,0,0,0,0));
        BeamStyle steam=BeamStyle.of(new SpellFormula(0,0,0,0,0,0,0,0,2,0,0,0));
        Check.assertTrue(helper,fire.has(BeamStyle.FLAME) && !fire.has(BeamStyle.LIGHTNING), "Fire beam carries flame effects only");
        Check.assertTrue(helper,bolt.has(BeamStyle.LIGHTNING) && bolt.turbulence()>fire.turbulence(), "Lightning beam is jagged");
        Check.assertTrue(helper,steam.has(BeamStyle.STEAM) && steam.width()>fire.width(), "Steam beams are wider and misty");
        Check.assertTrue(helper,fire.body()!=bolt.body() && fire.core()!=bolt.core(), "Elements tint beam palettes");
        Check.assertTrue(helper,BeamStyle.of(new SpellFormula(0,0,0,0,0,0,3,0)).has(BeamStyle.ARCANE_FLOW), "Arcane beams keep their flow");
        helper.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void expiryAndPersistence(GameTestHelper helper) {
        BlockPos p = new BlockPos(1, 2, 1);
        helper.setBlock(p, MagicBlocks.ICE.get());
        helper.setBlock(p.east(), MagicBlocks.EARTH.get());
        MagicBlocks.MagicBlockEntity earth = (MagicBlocks.MagicBlockEntity) helper.getBlockEntity(p.east());
        earth.initialize(UUID.randomUUID(), UUID.randomUUID(), helper.absolutePos(p.east()), helper.getLevel().getGameTime() + 8, true);
        MagicBlocks.MagicBlockEntity data = (MagicBlocks.MagicBlockEntity) helper.getBlockEntity(p);
        UUID owner = UUID.randomUUID(), construction = UUID.randomUUID();
        long expire = helper.getLevel().getGameTime() + 8;
        data.initialize(owner, construction, helper.absolutePos(p), expire, false);
        var tag = data.saveWithFullMetadata();
        var restored = new MagicBlocks.MagicBlockEntity(helper.absolutePos(p), data.getBlockState());
        restored.load(tag);
        Check.assertTrue(helper,restored.owner.equals(owner) && restored.construction.equals(construction)
                && restored.expires == expire && restored.root.equals(data.root), "Persistent ownership, root and lifetime");
        helper.runAfterDelay(12, () -> { helper.assertBlockPresent(Blocks.AIR, p); helper.assertBlockPresent(MagicBlocks.EARTH.get(), p.east()); helper.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void rootCollapse(GameTestHelper helper) {
        BlockPos root = new BlockPos(1, 2, 1), child = root.east();
        helper.setBlock(root, MagicBlocks.EARTH.get()); helper.setBlock(child, MagicBlocks.EARTH.get());
        UUID id = UUID.randomUUID();
        ((MagicBlocks.MagicBlockEntity) helper.getBlockEntity(root)).initialize(id, id, helper.absolutePos(root), Long.MAX_VALUE, false);
        ((MagicBlocks.MagicBlockEntity) helper.getBlockEntity(child)).initialize(id, id, helper.absolutePos(root), Long.MAX_VALUE, false);
        helper.setBlock(root, Blocks.AIR);
        helper.runAfterDelay(15, () -> { helper.assertBlockPresent(Blocks.AIR, child); helper.succeed(); });
    }
    @GameTest(template = "empty")
    public static void canceledPlacementRestoresWorld(GameTestHelper helper) {
        BlockPos local = new BlockPos(1, 2, 1), pos = helper.absolutePos(local);
        helper.setBlock(local.below(), Blocks.STONE);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        Consumer<BlockEvent.EntityPlaceEvent> deny = event -> { if (event.getPos().equals(pos)) event.setCanceled(true); };
        MinecraftForge.EVENT_BUS.addListener(deny);
        try {
            Check.assertFalse(helper,WorldPlacement.placeBlock(player, pos, MagicBlocks.EARTH.get().defaultBlockState(),
                    UUID.randomUUID(), pos, false, false, null), "Canceled event must reject placement");
            helper.assertBlockPresent(Blocks.AIR, local);
        } finally { MinecraftForge.EVENT_BUS.unregister(deny); }
        Check.assertTrue(helper,WorldPlacement.placeBlock(player, pos, MagicBlocks.EARTH.get().defaultBlockState(),
                UUID.randomUUID(), pos, false, false, null), "Placement allowed after listener removed");
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void collisionAndTerrainPreserved(GameTestHelper helper) {
        BlockPos local = new BlockPos(1, 2, 1), pos = helper.absolutePos(local);
        helper.setBlock(local.below(), Blocks.STONE);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, local);
        Check.assertFalse(helper,WorldPlacement.placeBlock(player, pos, MagicBlocks.EARTH.get().defaultBlockState(), UUID.randomUUID(), pos, false, false, null), "No suffocation placement");
        pig.discard(); helper.setBlock(local, Blocks.CHEST);
        Check.assertFalse(helper,WorldPlacement.placeBlock(player, pos, MagicBlocks.EARTH.get().defaultBlockState(), UUID.randomUUID(), pos, false, false, null), "Do not replace terrain or containers");
        helper.assertBlockPresent(Blocks.CHEST, local);
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void crossingBeamsExplode(GameTestHelper helper) {
        var v = new net.minecraft.world.phys.Vec3(0, 0, 0);
        Check.assertTrue(helper,BeamClash.crossing(v, new net.minecraft.world.phys.Vec3(10, 0, 0), new net.minecraft.world.phys.Vec3(5, -5, .3), new net.minecraft.world.phys.Vec3(5, 5, .3)) != null, "Crossing beams meet");
        Check.assertTrue(helper,BeamClash.crossing(v, new net.minecraft.world.phys.Vec3(10, 0, 0), new net.minecraft.world.phys.Vec3(0, 3, 0), new net.minecraft.world.phys.Vec3(10, 3, 0)) == null, "Parallel beams pass by");
        var a = FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "BeamA"));
        var b = FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "BeamB"));
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new net.minecraft.core.BlockPos(2, 2, 2));
        float hp = pig.getHealth();
        var at = pig.position().add(1, .5, 0);
        BeamClash.beam(a, at.add(-6, 0, 0), at.add(6, 0, 0));
        BeamClash.beam(b, at.add(0, 0, -6), at.add(0, 0, 6));
        Check.assertTrue(helper,pig.getHealth() < hp, "The clash blast hurts what stands nearby");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamElementRules(GameTestHelper helper) {
        SpellFormula fire = new SpellFormula(2,0,0,0,0,0,0,0);
        SpellFormula cold = new SpellFormula(0,0,2,0,0,0,0,0);
        SpellFormula water = new SpellFormula(0,2,0,0,0,0,0,0);
        SpellFormula life = new SpellFormula(0,0,0,0,0,2,0,0);
        SpellFormula death = new SpellFormula(0,0,0,0,0,0,0,2);
        Check.assertTrue(helper,BeamClash.opposed(fire, cold), "Fire and cold beams oppose each other");
        Check.assertTrue(helper,BeamClash.opposed(life, death), "Life and death beams oppose each other");
        Check.assertFalse(helper,BeamClash.opposed(fire, water), "Fire and water beams can merge");
        Check.assertTrue(helper,BeamClash.opposed(new SpellFormula(0,0,0,0,0,0,0,0,2,0,0,0), cold), "Steam and cold beams oppose");
        SpellFormula merged = BeamClash.merge(new SpellFormula(3,0,0,0,0,0,0,0), new SpellFormula(0,0,0,0,2,0,1,0));
        Check.assertTrue(helper,merged.size() == 5 && merged.fire() > 0 && merged.earth() > 0 && merged.arcane() > 0, "Merge keeps both flavors within five elements");
        Check.assertTrue(helper,BeamClash.pvpHeadOn(new Vec3(0,0,0), new Vec3(5,0,0), new Vec3(5,0,0), new Vec3(0,0,0)), "Opposing directions are head-on");
        Check.assertFalse(helper,BeamClash.pvpHeadOn(new Vec3(0,0,0), new Vec3(5,0,0), new Vec3(0,5,0), new Vec3(5,5,0)), "Right-angle beams are not head-on");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void alliedBeamsMerge(GameTestHelper helper) {
        var level = helper.getLevel();
        var a = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MergeA"));
        var b = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MergeB"));
        var team = level.getScoreboard().addPlayerTeam("magicka_beam_" + a.getUUID().toString().substring(0, 8));
        level.getScoreboard().addPlayerToTeam(a.getScoreboardName(), team);
        level.getScoreboard().addPlayerToTeam(b.getScoreboardName(), team);
        try {
            var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new BlockPos(2, 2, 2));
            Vec3 at = pig.position().add(0, 1.5, 0);
            float hp = pig.getHealth();
            BeamClash.beam(a, at.add(-6, 0, 0), at.add(6, 0, 0), new SpellFormula(2,0,0,0,0,0,0,0));
            BeamClash.beam(b, at.add(0, 0, -6), at.add(0, 0, 6), new SpellFormula(0,0,0,0,0,0,2,0));
            Check.assertTrue(helper,BeamClash.allied(a, b), "Team players count as allies");
            Check.assertTrue(helper,BeamClash.mergedFormula(a) != null && BeamClash.mergedFormula(b) != null, "Allied beams merge when they cross");
            Check.assertTrue(helper,pig.getHealth() == hp, "Merged beams do not explode");
        } finally {
            level.getScoreboard().removePlayerTeam(team);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void shieldReflectsBeam(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "WardOwner"));
        var caster = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "WardCaster"));
        owner.setPos(helper.absoluteVec(new Vec3(4, 3, 4)));
        SpellFormula shield = new SpellFormula(0,0,0,0,1,0,1,0,0,0,1);
        CastModes.dome(owner, shield);
        Vec3 center = owner.position();
        double radius = CastModes.domeRadius(shield);
        Vec3 hit = CastModes.reflectBeam(caster, level, center.add(-8, 1, 0), center.add(8, 1, 0));
        Check.assertTrue(helper,hit != null && Math.abs(hit.x - (center.x - Math.sqrt(Math.max(0, radius*radius - 1)))) < .8, "A dome reflects an incoming beam at its shell");
        Check.assertTrue(helper,CastModes.reflectBeam(owner, level, center.add(-8, 1, 0), center.add(8, 1, 0)) == null, "A caster's own dome lets their beam through");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void reflectedBeamHurtsCaster(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var owner = FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MirrorOwner"));
        owner.setPos(helper.absoluteVec(new Vec3(1.5, 2, 9.5)));
        CastModes.dome(owner, new SpellFormula(0,0,0,0,1,0,1,0,0,0,1));
        var nearby = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new BlockPos(3, 2, 1));
        float before = nearby.getHealth();
        SpellRuntime.pulse(caster, RecipeGameTests.spell("Arcane Beam"));
        Check.assertTrue(helper,nearby.getHealth() < before, "A reflected beam explodes back at its caster");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamKillBurstsWithItsElement(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var victim = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 2, 4));
        var bystander = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new BlockPos(3, 2, 4));
        caster.setPos(caster.getX(), victim.getBoundingBox().getCenter().y - caster.getEyeHeight(), caster.getZ());
        victim.setHealth(1);
        float before = bystander.getHealth();
        SpellRuntime.pulse(caster, RecipeGameTests.spell("Arcane Beam"));
        Check.assertTrue(helper,!victim.isAlive(), "The beam kills a weakened target");
        Check.assertTrue(helper,bystander.getHealth() < before, "A target killed by a beam bursts with that spell's element");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void countermageWardReflectsBeam(GameTestHelper helper) {
        var level = helper.getLevel();
        var caster = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "CounterCaster"));
        var mage = helper.spawnWithNoFreeWill(com.restor.magicka.enemy.MagicEnemies.COUNTERMAGE.get(), new BlockPos(2, 2, 2));
        mage.raiseWard(Element.FIRE);
        Vec3 center = mage.getBoundingBox().getCenter();
        Vec3 hit = CastModes.reflectBeam(caster, level, center.add(-6, 0, 0), center.add(6, 0, 0));
        Check.assertTrue(helper,hit != null && hit.distanceTo(center) <= 2.2, "A countermage ward turns an incoming beam aside");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void wadingSoaksAndStaysWet(GameTestHelper helper) {
        helper.setBlock(new net.minecraft.core.BlockPos(2, 1, 2), net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(new net.minecraft.core.BlockPos(2, 2, 2), net.minecraft.world.level.block.Blocks.WATER);
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new net.minecraft.core.BlockPos(2, 2, 2));
        helper.runAfterDelay(25, () -> {
            Check.assertTrue(helper,pig.isInWaterOrRain(), "Pig wades in water");
            Check.assertTrue(helper,MagicStatuses.has(pig, MagicStatuses.Status.WET) && pig.getPersistentData().getCompound("magicka:statuses").contains("WET"), "Wading soaks the pig");
            pig.setNoGravity(true);
            pig.teleportTo(pig.getX(), pig.getY() + 12, pig.getZ());
            helper.runAfterDelay(30, () -> {
                Check.assertTrue(helper,!pig.isInWaterOrRain(), "Pig left the water");
                Check.assertTrue(helper,MagicStatuses.has(pig, MagicStatuses.Status.WET), "A mob stays wet after leaving water");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty")
    public static void wetCasterIsShockedByOwnLightning(GameTestHelper helper) {
        var player = new net.minecraft.server.level.ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "WetTester"), null);
        player.connection = FakePlayerFactory.getMinecraft(helper.getLevel()).connection;
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        player.setXRot(-90);
        for (int i = 0; i < 61; i++) player.tick();
        player.setHealth(20); player.invulnerableTime = 0; player.getAbilities().invulnerable = false;
        Formula bolt = new Formula(); bolt.add(Element.LIGHTNING);
        var spell = RecipeRegistry.resolve(bolt.key());
        SpellRuntime.cast(player, spell, false);
        Check.assertTrue(helper,player.getHealth() == 20, "A dry caster is not shocked by own lightning");
        MagicStatuses.apply(player, MagicStatuses.Status.WET, 100, 1);
        SpellRuntime.cast(player, spell, false);
        Check.assertTrue(helper,player.getHealth() < 20, "A wet caster is shocked by own lightning");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void literalSelfAndElementReactions(GameTestHelper helper) {
        // A real ServerPlayer is needed: NeoForge FakePlayer rejects every damage source.
        var player = new net.minecraft.server.level.ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "SpellTester"), null);
        player.connection = FakePlayerFactory.getMinecraft(helper.getLevel()).connection;
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        for (int i = 0; i < 61; i++) player.tick(); // Let vanilla spawn invulnerability expire.
        player.setHealth(20); player.invulnerableTime = 0; player.getAbilities().invulnerable = false;
        Formula water = new Formula(); water.add(Element.WATER);
        SpellRuntime.cast(player, RecipeRegistry.resolve(water.key()), true);
        Check.assertTrue(helper,MagicStatuses.has(player,MagicStatuses.Status.WET), "Self water wets caster");
        Formula cold = new Formula(); cold.add(Element.COLD);
        SpellRuntime.cast(player, RecipeRegistry.resolve(cold.key()), true);
        Check.assertTrue(helper,player.getTicksFrozen() > 0, "Wet + cold freezes caster");
        Check.assertTrue(helper,MagicStatuses.has(player,MagicStatuses.Status.BRITTLE), "Frozen targets become brittle");
        player.invulnerableTime = 0;
        Formula earth = new Formula(); earth.add(Element.EARTH);
        float before = player.getHealth();
        SpellRuntime.cast(player, RecipeRegistry.resolve(earth.key()), true);
        Check.assertTrue(helper,player.getHealth() == before && MagicStatuses.has(player,MagicStatuses.Status.STONE_SHELL), "Self earth gives stone shell and mass per new spec");
        var fire=new Formula();fire.add(Element.FIRE);
        SpellRuntime.cast(player,RecipeRegistry.resolve(fire.key()),true);
        Check.assertTrue(helper,player.getHealth()<before,"Bad Self still harms caster");
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void committedCastRejectsAllEdits(GameTestHelper helper) {
        var player = FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "CommitTester"));
        CastingServer.input(player, 7); CastingServer.input(player, 0); CastingServer.input(player, 10);
        var before = CastingServer.snapshot(player);
        Check.assertTrue(helper,before.remaining() > 0 && before.intent() == 1, "Self cast starts");
        for (int action : new int[]{8, 4, 9, 11, 7, -1, 1000}) CastingServer.input(player, action);
        Check.assertTrue(helper,before.equals(CastingServer.snapshot(player)), "Commit must reject edits, mode changes and other intents");
        var server = new CastingServer();
        for (int i = 0; i < before.total(); i++) server.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,player));
        Check.assertTrue(helper,CastingServer.snapshot(player).remaining() == 0 && CastingServer.snapshot(player).formula() == 0, "Committed cast completes and consumes formula");
        helper.succeed();
    }
}

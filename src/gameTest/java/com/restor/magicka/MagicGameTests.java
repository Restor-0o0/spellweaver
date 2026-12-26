package com.restor.magicka;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder(Magicka.ID)
@PrefixGameTestTemplate(false)
public final class MagicGameTests {
    @GameTest(template = "empty")
    public static void formulas(GameTestHelper helper) {
        Formula f = new Formula();
        for (int i = 0; i < Formula.MAX; i++)
            helper.assertTrue(f.add(Element.EARTH), "Element accepted within capacity");
        helper.assertFalse(f.add(Element.FIRE), "Sixth element must be rejected");
        helper.assertTrue(f.budget() == 28 && f.count(Element.EARTH) == 5, "Earth x5 budget");
        // All 37,448 possible non-empty input sequences survive the network encoding.
        for (int length = 1; length <= Formula.MAX; length++) {
            int count = (int) Math.pow(8, length);
            for (int sequence = 0; sequence < count; sequence++) {
                Formula input = new Formula();
                int value = sequence;
                for (int slot = 0; slot < length; slot++) {
                    input.add(Element.values()[value % 8]);
                    value /= 8;
                }
                helper.assertTrue(
                        input.elements().equals(Formula.unpack(input.packed()).elements()),
                        "Formula round trip");
                Formula reverse = new Formula();
                input.elements().reversed().forEach(reverse::add);
                helper.assertTrue(
                        input.key().equals(reverse.key())
                                && input.key().hashCode() == reverse.key().hashCode(),
                        "Order independent keys");
                helper.assertTrue(
                        RecipeRegistry.resolve(input.key())
                                == RecipeRegistry.resolve(reverse.key()),
                        "Order independent recipe resolution");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamStylesCoverElements(GameTestHelper helper) {
        BeamStyle fire = BeamStyle.of(new SpellFormula(3, 0, 0, 0, 0, 0, 0, 0));
        BeamStyle bolt = BeamStyle.of(new SpellFormula(0, 0, 0, 3, 0, 0, 0, 0));
        BeamStyle steam = BeamStyle.of(new SpellFormula(0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0));
        helper.assertTrue(
                fire.has(BeamStyle.FLAME) && !fire.has(BeamStyle.LIGHTNING),
                "Fire beam carries flame effects only");
        helper.assertTrue(
                bolt.has(BeamStyle.LIGHTNING) && bolt.turbulence() > fire.turbulence(),
                "Lightning beam is jagged");
        helper.assertTrue(
                steam.has(BeamStyle.STEAM) && steam.width() > fire.width(),
                "Steam beams are wider and misty");
        helper.assertTrue(
                BeamStyle.of(new SpellFormula(0, 3, 0, 0, 0, 0, 0, 0)).width() < fire.width(),
                "Water beams are narrower");
        helper.assertTrue(
                BeamStyle.of(new SpellFormula(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3)).width()
                        > steam.width(),
                "Magma beams are thicker than steam");
        helper.assertTrue(
                fire.body() != bolt.body() && fire.core() != bolt.core(),
                "Elements tint beam palettes");
        helper.assertTrue(
                BeamStyle.of(new SpellFormula(0, 0, 0, 0, 0, 0, 3, 0)).has(BeamStyle.ARCANE_FLOW),
                "Arcane beams keep their flow");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void expiryAndPersistence(GameTestHelper helper) {
        BlockPos p = new BlockPos(1, 2, 1);
        helper.setBlock(p, MagicBlocks.ICE.get());
        helper.setBlock(p.east(), MagicBlocks.EARTH.get());
        MagicBlocks.MagicBlockEntity earth = helper.getBlockEntity(p.east());
        earth.initialize(
                UUID.randomUUID(),
                UUID.randomUUID(),
                helper.absolutePos(p.east()),
                helper.getLevel().getGameTime() + 8,
                true);
        MagicBlocks.MagicBlockEntity data = helper.getBlockEntity(p);
        UUID owner = UUID.randomUUID(), construction = UUID.randomUUID();
        long expire = helper.getLevel().getGameTime() + 8;
        data.initialize(owner, construction, helper.absolutePos(p), expire, false);
        var tag = data.saveWithFullMetadata(helper.getLevel().registryAccess());
        var restored =
                new MagicBlocks.MagicBlockEntity(helper.absolutePos(p), data.getBlockState());
        restored.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertTrue(
                restored.owner.equals(owner)
                        && restored.construction.equals(construction)
                        && restored.expires == expire
                        && restored.root.equals(data.root),
                "Persistent ownership, root and lifetime");
        helper.runAfterDelay(
                12,
                () -> {
                    helper.assertBlockPresent(Blocks.AIR, p);
                    helper.assertBlockPresent(MagicBlocks.EARTH.get(), p.east());
                    helper.succeed();
                });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void rootCollapse(GameTestHelper helper) {
        BlockPos root = new BlockPos(1, 2, 1), child = root.east();
        helper.setBlock(root, MagicBlocks.EARTH.get());
        helper.setBlock(child, MagicBlocks.EARTH.get());
        UUID id = UUID.randomUUID();
        ((MagicBlocks.MagicBlockEntity) helper.getBlockEntity(root))
                .initialize(id, id, helper.absolutePos(root), Long.MAX_VALUE, false);
        ((MagicBlocks.MagicBlockEntity) helper.getBlockEntity(child))
                .initialize(id, id, helper.absolutePos(root), Long.MAX_VALUE, false);
        helper.setBlock(root, Blocks.AIR);
        helper.runAfterDelay(
                15,
                () -> {
                    helper.assertBlockPresent(Blocks.AIR, child);
                    helper.succeed();
                });
    }

    @GameTest(template = "empty")
    public static void canceledPlacementRestoresWorld(GameTestHelper helper) {
        BlockPos local = new BlockPos(1, 2, 1), pos = helper.absolutePos(local);
        helper.setBlock(local.below(), Blocks.STONE);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        Consumer<BlockEvent.EntityPlaceEvent> deny =
                event -> {
                    if (event.getPos().equals(pos)) event.setCanceled(true);
                };
        NeoForge.EVENT_BUS.addListener(deny);
        try {
            helper.assertFalse(
                    WorldPlacement.placeBlock(
                            player,
                            pos,
                            MagicBlocks.EARTH.get().defaultBlockState(),
                            UUID.randomUUID(),
                            pos,
                            false,
                            false,
                            null),
                    "Canceled event must reject placement");
            helper.assertBlockPresent(Blocks.AIR, local);
        } finally {
            NeoForge.EVENT_BUS.unregister(deny);
        }
        helper.assertTrue(
                WorldPlacement.placeBlock(
                        player,
                        pos,
                        MagicBlocks.EARTH.get().defaultBlockState(),
                        UUID.randomUUID(),
                        pos,
                        false,
                        false,
                        null),
                "Placement allowed after listener removed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void collisionAndTerrainPreserved(GameTestHelper helper) {
        BlockPos local = new BlockPos(1, 2, 1), pos = helper.absolutePos(local);
        helper.setBlock(local.below(), Blocks.STONE);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, local);
        helper.assertFalse(
                WorldPlacement.placeBlock(
                        player,
                        pos,
                        MagicBlocks.EARTH.get().defaultBlockState(),
                        UUID.randomUUID(),
                        pos,
                        false,
                        false,
                        null),
                "No suffocation placement");
        pig.discard();
        helper.setBlock(local, Blocks.CHEST);
        helper.assertFalse(
                WorldPlacement.placeBlock(
                        player,
                        pos,
                        MagicBlocks.EARTH.get().defaultBlockState(),
                        UUID.randomUUID(),
                        pos,
                        false,
                        false,
                        null),
                "Do not replace terrain or containers");
        helper.assertBlockPresent(Blocks.CHEST, local);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crossingBeamsExplode(GameTestHelper helper) {
        var v = new net.minecraft.world.phys.Vec3(0, 0, 0);
        helper.assertTrue(
                BeamClash.crossing(
                                v,
                                new net.minecraft.world.phys.Vec3(10, 0, 0),
                                new net.minecraft.world.phys.Vec3(5, -5, .3),
                                new net.minecraft.world.phys.Vec3(5, 5, .3))
                        != null,
                "Crossing beams meet");
        helper.assertTrue(
                BeamClash.crossing(
                                v,
                                new net.minecraft.world.phys.Vec3(10, 0, 0),
                                new net.minecraft.world.phys.Vec3(0, 3, 0),
                                new net.minecraft.world.phys.Vec3(10, 3, 0))
                        == null,
                "Parallel beams pass by");
        var a =
                FakePlayerFactory.get(
                        helper.getLevel(),
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "BeamA"));
        var b =
                FakePlayerFactory.get(
                        helper.getLevel(),
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "BeamB"));
        var pig =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG,
                        new net.minecraft.core.BlockPos(2, 2, 2));
        float hp = pig.getHealth();
        var at = pig.position().add(1, .5, 0);
        BeamClash.beam(a, at.add(-6, 0, 0), at.add(6, 0, 0));
        BeamClash.beam(b, at.add(0, 0, -6), at.add(0, 0, 6));
        helper.assertTrue(pig.getHealth() < hp, "The clash blast hurts what stands nearby");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamElementRules(GameTestHelper helper) {
        SpellFormula fire = new SpellFormula(2, 0, 0, 0, 0, 0, 0, 0);
        SpellFormula cold = new SpellFormula(0, 0, 2, 0, 0, 0, 0, 0);
        SpellFormula water = new SpellFormula(0, 2, 0, 0, 0, 0, 0, 0);
        SpellFormula life = new SpellFormula(0, 0, 0, 0, 0, 2, 0, 0);
        SpellFormula death = new SpellFormula(0, 0, 0, 0, 0, 0, 0, 2);
        helper.assertTrue(BeamClash.opposed(fire, cold), "Fire and cold beams oppose each other");
        helper.assertTrue(BeamClash.opposed(life, death), "Life and death beams oppose each other");
        helper.assertFalse(BeamClash.opposed(fire, water), "Fire and water beams can merge");
        helper.assertTrue(
                BeamClash.opposed(new SpellFormula(0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0), cold),
                "Steam and cold beams oppose");
        SpellFormula merged =
                BeamClash.merge(
                        new SpellFormula(3, 0, 0, 0, 0, 0, 0, 0),
                        new SpellFormula(0, 0, 0, 0, 2, 0, 1, 0));
        helper.assertTrue(
                merged.size() == 5
                        && merged.fire() > 0
                        && merged.earth() > 0
                        && merged.arcane() > 0,
                "Merge keeps both flavors within five elements");
        helper.assertTrue(
                BeamClash.pvpHeadOn(
                        new Vec3(0, 0, 0), new Vec3(5, 0, 0), new Vec3(5, 0, 0), new Vec3(0, 0, 0)),
                "Opposing directions are head-on");
        helper.assertFalse(
                BeamClash.pvpHeadOn(
                        new Vec3(0, 0, 0), new Vec3(5, 0, 0), new Vec3(0, 5, 0), new Vec3(5, 5, 0)),
                "Right-angle beams are not head-on");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void alliedBeamsMerge(GameTestHelper helper) {
        var level = helper.getLevel();
        var a =
                FakePlayerFactory.get(
                        level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MergeA"));
        var b =
                FakePlayerFactory.get(
                        level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MergeB"));
        var team =
                level.getScoreboard()
                        .addPlayerTeam("magicka_beam_" + a.getUUID().toString().substring(0, 8));
        level.getScoreboard().addPlayerToTeam(a.getScoreboardName(), team);
        level.getScoreboard().addPlayerToTeam(b.getScoreboardName(), team);
        try {
            var pig =
                    helper.spawnWithNoFreeWill(
                            net.minecraft.world.entity.EntityType.PIG, new BlockPos(2, 2, 2));
            Vec3 at = pig.position().add(0, 1.5, 0);
            float hp = pig.getHealth();
            BeamClash.beam(
                    a, at.add(-6, 0, 0), at.add(6, 0, 0), new SpellFormula(2, 0, 0, 0, 0, 0, 0, 0));
            BeamClash.beam(
                    b, at.add(0, 0, -6), at.add(0, 0, 6), new SpellFormula(0, 0, 0, 0, 0, 0, 2, 0));
            helper.assertTrue(BeamClash.allied(a, b), "Team players count as allies");
            helper.assertTrue(
                    BeamClash.mergedFormula(a) != null && BeamClash.mergedFormula(b) != null,
                    "Allied beams merge when they cross");
            helper.assertTrue(pig.getHealth() == hp, "Merged beams do not explode");
        } finally {
            level.getScoreboard().removePlayerTeam(team);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void shieldReflectsBeam(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner =
                FakePlayerFactory.get(
                        level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "WardOwner"));
        var caster =
                FakePlayerFactory.get(
                        level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "WardCaster"));
        owner.setPos(helper.absoluteVec(new Vec3(4, 3, 4)));
        SpellFormula shield = new SpellFormula(0, 0, 0, 0, 1, 0, 1, 0, 0, 0, 1);
        CastModes.dome(owner, shield);
        Vec3 center = owner.position();
        double radius = CastModes.domeRadius(shield);
        Vec3 hit = CastModes.reflectBeam(caster, level, center.add(-8, 1, 0), center.add(8, 1, 0));
        helper.assertTrue(
                hit != null
                        && Math.abs(
                                        hit.x
                                                - (center.x
                                                        - Math.sqrt(
                                                                Math.max(0, radius * radius - 1))))
                                < .8,
                "A dome reflects an incoming beam at its shell");
        helper.assertTrue(
                CastModes.reflectBeam(owner, level, center.add(-8, 1, 0), center.add(8, 1, 0))
                        == null,
                "A caster's own dome lets their beam through");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void reflectedBeamHurtsCaster(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var owner =
                FakePlayerFactory.get(
                        helper.getLevel(),
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MirrorOwner"));
        owner.setPos(helper.absoluteVec(new Vec3(1.5, 2, 9.5)));
        CastModes.dome(owner, new SpellFormula(0, 0, 0, 0, 1, 0, 1, 0, 0, 0, 1));
        var nearby =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG, new BlockPos(3, 2, 1));
        float before = nearby.getHealth();
        SpellRuntime.pulse(caster, RecipeGameTests.spell("Arcane Beam"));
        helper.assertTrue(
                nearby.getHealth() < before, "A reflected beam explodes back at its caster");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamKillBurstsWithItsElement(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var victim =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 3, 4));
        var bystander =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG, new BlockPos(3, 3, 4));
        victim.setHealth(1);
        float before = bystander.getHealth();
        SpellRuntime.pulse(caster, RecipeGameTests.spell("Arcane Beam"));
        helper.assertTrue(!victim.isAlive(), "The beam kills a weakened target");
        helper.assertTrue(
                bystander.getHealth() < before,
                "A target killed by a beam bursts with that spell's element");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void liquidBeamsCurveDownward(GameTestHelper helper) {
        SpellFormula water = new SpellFormula(0, 3, 0, 0, 0, 0, 0, 0),
                magma = new SpellFormula(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3),
                arcane = new SpellFormula(0, 0, 0, 0, 0, 0, 3, 0);
        helper.assertTrue(
                !BeamPath.curved(arcane) && BeamPath.curved(water) && BeamPath.curved(magma),
                "Only water and magma beams curve");
        helper.assertTrue(
                BeamPath.gravity(water) > 0 && BeamPath.gravity(magma) > 0,
                "Liquid beams fall under gravity");
        Vec3 from = new Vec3(0, 5, 0), to = from.add(10, 0, 0);
        double bend = BeamPath.bend(from, to, BeamPath.gravity(water));
        helper.assertTrue(bend > 0, "A ballistic arc bulges above the straight chord");
        Vec3 mid = BeamPath.point(from, to, bend, .5);
        helper.assertTrue(
                mid.y > 5 && Math.abs(mid.y - (5 + bend)) < .001,
                "The middle of the arc rides above the chord");
        helper.assertTrue(
                BeamPath.bend(from, from.add(21, 0, 0), BeamPath.gravity(water)) > 4 * bend,
                "Longer shots curve more");
        Vec3 origin = BeamPath.origin(new Vec3(0, 1.62, 0), new Vec3(0, 0, 1), 3);
        helper.assertTrue(
                origin.y < 1.2 && origin.z > .8,
                "Casts start below eye level and ahead of the caster");
        Vec3 down = BeamPath.origin(new Vec3(0, 1.62, 0), new Vec3(0, -1, 0), 0, 3);
        helper.assertTrue(
                down.y > .85 && (Math.abs(down.x) > .3 || Math.abs(down.z) > .5),
                "Looking down keeps the cast point at hand height instead of the feet");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void channelSprayStreamsDamageEveryTick(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var victim =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 3, 4));
        victim.setHealth(10);
        var spell = RecipeGameTests.spell("Inferno");
        helper.assertTrue(
                SpellRuntime.channelStream(caster, spell, 1), "A channel spray keeps running");
        float first = victim.getHealth();
        helper.assertTrue(
                first < 10 && first > 10 - 9.5f, "The first spray tick applies a fractional hit");
        SpellRuntime.channelStream(caster, spell, 2);
        helper.assertTrue(
                victim.getHealth() < first, "The next spray tick drains health without pausing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void channelBeamStreamsDamageEveryTick(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var victim =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 3, 4));
        victim.setHealth(10);
        var spell = RecipeGameTests.spell("Arcane Beam");
        helper.assertTrue(
                SpellRuntime.channelBeam(caster, spell, 1), "A channel beam keeps running");
        float first = victim.getHealth();
        helper.assertTrue(
                first < 10 && first > 10 - 5.5f, "The first stream tick applies a fractional hit");
        SpellRuntime.channelBeam(caster, spell, 2);
        helper.assertTrue(
                victim.getHealth() < first, "The next stream tick drains health without pausing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beamTerrainReactsByElement(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var level = helper.getLevel();
        var death = RecipeRegistry.fusion(new SpellFormula(0, 0, 0, 0, 0, 0, 0, 2));
        BlockPos grass = helper.absolutePos(new BlockPos(2, 2, 2)),
                leaves = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlock(grass, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(leaves, Blocks.OAK_LEAVES.defaultBlockState(), 3);
        BeamTerrain.react(caster, death, Vec3.atCenterOf(grass));
        helper.assertTrue(
                level.getBlockState(grass).is(Blocks.DIRT),
                "Death beams turn grass into bare dirt");
        helper.assertTrue(level.getBlockState(leaves).isAir(), "Death beams wither leaves");
        var life = RecipeRegistry.fusion(new SpellFormula(0, 0, 0, 0, 0, 2, 0, 0));
        BlockPos dirt = helper.absolutePos(new BlockPos(4, 2, 2)),
                stone = helper.absolutePos(new BlockPos(5, 2, 2));
        level.setBlock(dirt, Blocks.DIRT.defaultBlockState(), 3);
        level.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
        BeamTerrain.react(caster, life, Vec3.atCenterOf(dirt));
        helper.assertTrue(
                level.getBlockState(dirt).is(Blocks.GRASS_BLOCK), "Life beams green bare dirt");
        helper.assertTrue(
                level.getBlockState(stone).is(Blocks.MOSSY_COBBLESTONE),
                "Life beams grow moss over stone");
        var cold = RecipeRegistry.fusion(new SpellFormula(0, 0, 3, 0, 0, 0, 0, 0));
        BlockPos water = helper.absolutePos(new BlockPos(6, 2, 2));
        level.setBlock(water, Blocks.WATER.defaultBlockState(), 3);
        BeamTerrain.react(caster, cold, Vec3.atCenterOf(water));
        helper.assertTrue(
                level.getBlockState(water).is(Blocks.ICE)
                        || level.getBlockState(water).is(Blocks.PACKED_ICE),
                "Cold beams freeze water into ice");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void snowMoundKeepsGrowingFromSecondBeam(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var cold = RecipeRegistry.fusion(new SpellFormula(0, 0, 3, 0, 0, 0, 0, 0));
        Vec3 point = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
        for (int i = 0; i < 10; i++) BeamTerrain.react(caster, cold, point);
        int before = snowHeight(helper, new BlockPos(2, 2, 2));
        helper.assertTrue(before > 0, "The first beam builds a snow mound");
        for (int i = 0; i < 10; i++)
            BeamTerrain.react(caster, cold, helper.absoluteVec(new Vec3(3.6, 2.0, 2.5)));
        helper.assertTrue(
                snowHeight(helper, new BlockPos(2, 2, 2)) > before,
                "A second beam hitting the slope keeps growing the same mound");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lifeBeamGrowsRealTree(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var level = helper.getLevel();
        var life = RecipeRegistry.fusion(new SpellFormula(0, 0, 0, 0, 0, 2, 0, 0));
        BlockPos dirt = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(dirt, Blocks.DIRT.defaultBlockState(), 3);
        for (BlockPos pos : BlockPos.betweenClosed(dirt.offset(-3, 1, -3), dirt.offset(3, 30, 3)))
            if (level.getBlockState(pos).is(Blocks.BARRIER))
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        Vec3 point = Vec3.atBottomCenterOf(dirt.above());
        for (int i = 0; i < 55; i++) BeamTerrain.react(caster, life, point);
        int logs = 0, leaves = 0;
        for (BlockPos pos : BlockPos.betweenClosed(dirt.offset(-6, 0, -6), dirt.offset(6, 36, 6))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.OAK_LOG)) logs++;
            if (state.is(Blocks.OAK_LEAVES)) leaves++;
        }
        helper.assertTrue(logs >= 8, "A sustained life beam grows a real tall tree, logs=" + logs);
        helper.assertTrue(leaves >= 20, "The grown tree has a leafy canopy, leaves=" + leaves);
        boolean thick = false, persistent = true;
        int sideLogs = 0;
        for (BlockPos pos : BlockPos.betweenClosed(dirt.offset(-2, 2, -2), dirt.offset(2, 8, 2)))
            if (level.getBlockState(pos).is(Blocks.OAK_LOG)) thick = true;
        for (BlockPos pos : BlockPos.betweenClosed(dirt.offset(-8, 0, -8), dirt.offset(8, 36, 8))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.OAK_LEAVES)
                    && !state.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT))
                persistent = false;
            if (state.is(Blocks.OAK_LOG)
                    && (Math.abs(pos.getX() - dirt.getX()) > 1
                            || Math.abs(pos.getZ() - dirt.getZ()) > 1)) sideLogs++;
        }
        helper.assertTrue(thick && logs >= 10, "The trunk thickens while the tree grows");
        helper.assertTrue(persistent, "Grown leaves are persistent and do not decay");
        helper.assertTrue(sideLogs > 0, "The tree grows side branches");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void waterBeamQuenchesLava(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var level = helper.getLevel();
        BlockPos puddle = helper.absolutePos(new BlockPos(2, 2, 2)),
                lava = helper.absolutePos(new BlockPos(2, 2, 3));
        level.setBlock(puddle, MagicBlocks.MAGMA_PUDDLE.get().defaultBlockState(), 3);
        level.setBlock(lava, Blocks.LAVA.defaultBlockState(), 3);
        BeamTerrain.react(
                caster,
                RecipeGameTests.spell("Jet"),
                new Vec3(puddle.getX() + .5, puddle.getY() + .5, puddle.getZ() + .5));
        helper.assertTrue(
                level.getBlockState(puddle).is(Blocks.COBBLESTONE),
                "Water turns magma puddles into cobblestone");
        helper.assertTrue(
                level.getBlockState(lava).is(Blocks.OBSIDIAN),
                "Water turns lava blocks into obsidian");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void conjureBunsSpellMakesEdibleMagicBread(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var spell = RecipeGameTests.spell("Mana Bread");
        helper.assertTrue(
                spell.formula().equals(new SpellFormula(0, 0, 0, 0, 0, 1, 1, 0)),
                "Mana Bread uses Arcane + Life");
        helper.assertTrue(BalanceRules.plan(spell, 100).mana() == 40, "Mana Bread costs 40 mana");
        var typed = new Formula();
        typed.add(Element.ARCANE);
        typed.add(Element.LIFE);
        helper.assertTrue(
                CastingServer.resolve(caster, typed).id().equals(spell.id()),
                "Arcane then Life selects Mana Bread");
        var soul = new Formula();
        soul.add(Element.LIFE);
        soul.add(Element.ARCANE);
        helper.assertTrue(
                CastingServer.resolve(caster, soul).id().equals(RecipeGameTests.spell("Soul").id()),
                "Life then Arcane still selects Soul");
        helper.assertTrue(
                CastingServer.spoken(Formula.unpack(spell.spokenPacked()))
                        .elements()
                        .equals(spell.spoken()),
                "Quick fill keeps the Mana Bread order");
        SpellRuntime.cast(caster, spell, false, true);
        int buns = 0;
        var inventory = caster.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (!stack.is(MagicItems.MAGIC_BUN.get())) continue;
            buns += stack.getCount();
            helper.assertTrue(stack.hasFoil(), "Magic buns shimmer like enchanted bread");
            helper.assertTrue(
                    net.minecraft.world.food.Foods.BREAD.equals(
                            stack.get(net.minecraft.core.component.DataComponents.FOOD)),
                    "Magic buns feed exactly like bread");
        }
        helper.assertTrue(buns == 2, "The spell conjures two magic buns, got " + buns);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void waterBeamGraduallyFormsWater(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var water = RecipeRegistry.fusion(new SpellFormula(0, 3, 0, 0, 0, 0, 0, 0));
        Vec3 point = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
        for (int i = 0; i < 7; i++) BeamTerrain.react(caster, water, point);
        helper.assertTrue(waterBlocks(helper) == 0, "A brief water beam does not flood the block");
        BeamTerrain.react(caster, water, point);
        int first = waterBlocks(helper);
        helper.assertTrue(first > 0, "A sustained water beam starts forming water");
        for (int i = 0; i < 8; i++) BeamTerrain.react(caster, water, point);
        int second = waterBlocks(helper);
        helper.assertTrue(
                second > first,
                "Continued spraying gradually adds more water, " + first + " -> " + second);
        helper.succeed();
    }

    private static int waterBlocks(GameTestHelper helper) {
        int count = 0;
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        for (BlockPos pos :
                BlockPos.betweenClosed(origin.offset(-1, 0, -1), origin.offset(7, 5, 7))) {
            if (helper.getLevel().getBlockState(pos).is(Blocks.WATER)) count++;
        }
        return count;
    }

    @GameTest(template = "empty")
    public static void magmaCastStaysChanneling(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var p = RecipeGameTests.caster(helper);
        p.setYRot(0);
        p.setXRot(25);
        var server = new CastingServer();
        CastingServer.input(p, 7);
        if (!CastingServer.snapshot(p).instant()) CastingServer.input(p, 11);
        CastingServer.input(p, 0);
        CastingServer.input(p, 4);
        CastingServer.input(p, 0);
        CastingServer.input(p, 4);
        CastingServer.input(p, 9);
        helper.assertTrue(
                CastingServer.snapshot(p).channeling(),
                "Smelting Ray starts channeling: " + CastingServer.snapshot(p));
        for (int i = 0; i < 40; i++)
            server.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(
                CastingServer.snapshot(p).channeling(),
                "Smelting Ray still channels after 40 ticks: " + CastingServer.snapshot(p));
        for (int i = 0; i < 18; i++)
            server.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(
                CastingServer.snapshot(p).channeling(),
                "Smelting Ray keeps its full channel duration: " + CastingServer.snapshot(p));
        CastingServer.input(p, 12);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void magmaBeamKeepsRunning(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        caster.setYRot(0);
        caster.setXRot(25);
        var magma = RecipeRegistry.fusion(new SpellFormula(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        var smelt = RecipeGameTests.spell("Smelting Ray");
        for (int i = 1; i <= 80; i++) {
            helper.assertTrue(
                    SpellRuntime.channelStream(caster, magma, i),
                    "A magma beam keeps running on tick " + i);
            helper.assertTrue(
                    SpellRuntime.channelStream(caster, smelt, i),
                    "Smelting Ray keeps running on tick " + i);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void snowMoundIsSymmetric(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var cold = RecipeRegistry.fusion(new SpellFormula(0, 0, 3, 0, 0, 0, 0, 0));
        Vec3 point = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
        for (int i = 0; i < 20; i++) BeamTerrain.react(caster, cold, point);
        helper.assertTrue(snowHeight(helper, new BlockPos(2, 2, 2)) > 2, "The mound grows tall");
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int a = snowHeight(helper, new BlockPos(2 + dx, 2, 2 + dz));
                int bx = snowHeight(helper, new BlockPos(2 - dx, 2, 2 + dz));
                int bz = snowHeight(helper, new BlockPos(2 + dx, 2, 2 - dz));
                helper.assertTrue(
                        a == bx && a == bz,
                        "Mound stays symmetric at "
                                + dx
                                + ","
                                + dz
                                + ": "
                                + a
                                + "/"
                                + bx
                                + "/"
                                + bz);
            }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void coldBeamSecondCastGrowsSameMound(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        caster.setPos(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        caster.setYRot(0);
        caster.setXRot(38);
        var spell = RecipeGameTests.spell("Freezing Ray");
        for (int i = 0; i < 16; i++) SpellRuntime.channelStream(caster, spell, 5 * (i + 1));
        int first = snowBlocks(helper);
        helper.assertTrue(first > 0, "The first cold beam cast builds snow");
        for (int i = 0; i < 16; i++) SpellRuntime.channelStream(caster, spell, 5 * (i + 1));
        int second = snowBlocks(helper);
        helper.assertTrue(
                second > first,
                "A second cold beam cast on the same spot keeps growing the mound, "
                        + first
                        + " -> "
                        + second);
        helper.succeed();
    }

    private static int snowBlocks(GameTestHelper helper) {
        int count = 0;
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        for (BlockPos pos :
                BlockPos.betweenClosed(origin.offset(-2, 0, -2), origin.offset(10, 12, 12))) {
            var state = helper.getLevel().getBlockState(pos);
            if (state.is(Blocks.SNOW_BLOCK)
                    || state.getBlock() instanceof net.minecraft.world.level.block.SnowLayerBlock)
                count++;
        }
        return count;
    }

    @GameTest(template = "empty")
    public static void snowMoundCoversGrass(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var level = helper.getLevel();
        BlockPos grass = helper.absolutePos(new BlockPos(2, 2, 2)), plant = grass.above();
        level.setBlock(grass, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(plant, Blocks.SHORT_GRASS.defaultBlockState(), 3);
        var cold = RecipeRegistry.fusion(new SpellFormula(0, 0, 3, 0, 0, 0, 0, 0));
        Vec3 point = new Vec3(grass.getX() + .5, grass.getY() + 1.0, grass.getZ() + .5);
        for (int i = 0; i < 12; i++) BeamTerrain.react(caster, cold, point);
        var covered = level.getBlockState(plant);
        helper.assertTrue(
                covered.is(Blocks.SNOW) || covered.is(Blocks.SNOW_BLOCK),
                "Snow replaces blocking grass instead of skipping its column");
        helper.succeed();
    }

    private static int snowHeight(GameTestHelper helper, BlockPos local) {
        int height = 0;
        for (int dy = 0; dy < 12; dy++) {
            var state = helper.getLevel().getBlockState(helper.absolutePos(local.offset(0, dy, 0)));
            if (state.is(Blocks.SNOW_BLOCK)) height++;
            else if (state.getBlock() instanceof net.minecraft.world.level.block.SnowLayerBlock)
                height++;
        }
        return height;
    }

    @GameTest(template = "empty")
    public static void undeadIgnoreDeathMagic(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var zombie =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(2, 2, 3));
        float before = zombie.getHealth();
        var death = RecipeRegistry.fusion(new SpellFormula(0, 0, 0, 0, 0, 0, 0, 2));
        EffectGraph.entity(caster, zombie, death, death.effects(), caster.position(), false);
        helper.assertTrue(
                before - zombie.getHealth() < 1f, "Undead strongly resist death magic damage");
        helper.assertTrue(
                !MagicStatuses.has(zombie, MagicStatuses.Status.WITHERING), "Undead do not wither");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void channelChainStreamsDamage(GameTestHelper helper) {
        DeathGameTests.floor(helper);
        var caster = RecipeGameTests.caster(helper);
        var victim =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 3, 4));
        victim.setHealth(10);
        var spell = RecipeGameTests.spell("Thunder Lance");
        helper.assertTrue(
                SpellRuntime.channelChain(caster, spell, 1), "A channel chain keeps running");
        float first = victim.getHealth();
        helper.assertTrue(first < 10, "The first chain tick damages immediately");
        SpellRuntime.channelChain(caster, spell, 2);
        helper.assertTrue(victim.getHealth() < first, "The next chain tick keeps draining health");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void countermageWardReflectsBeam(GameTestHelper helper) {
        var level = helper.getLevel();
        var caster =
                FakePlayerFactory.get(
                        level,
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "CounterCaster"));
        var mage =
                helper.spawnWithNoFreeWill(
                        com.restor.magicka.enemy.MagicEnemies.COUNTERMAGE.get(),
                        new BlockPos(2, 2, 2));
        mage.raiseWard(Element.FIRE);
        Vec3 center = mage.getBoundingBox().getCenter();
        Vec3 hit = CastModes.reflectBeam(caster, level, center.add(-6, 0, 0), center.add(6, 0, 0));
        helper.assertTrue(
                hit != null && hit.distanceTo(center) <= 2.2,
                "A countermage ward turns an incoming beam aside");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void wadingSoaksAndStaysWet(GameTestHelper helper) {
        helper.setBlock(
                new net.minecraft.core.BlockPos(2, 1, 2),
                net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(
                new net.minecraft.core.BlockPos(2, 2, 2),
                net.minecraft.world.level.block.Blocks.WATER);
        var pig =
                helper.spawnWithNoFreeWill(
                        net.minecraft.world.entity.EntityType.PIG,
                        new net.minecraft.core.BlockPos(2, 2, 2));
        helper.runAfterDelay(
                25,
                () -> {
                    helper.assertTrue(pig.isInWaterOrRain(), "Pig wades in water");
                    helper.assertTrue(
                            MagicStatuses.has(pig, MagicStatuses.Status.WET)
                                    && pig.getPersistentData()
                                            .getCompound("magicka:statuses")
                                            .contains("WET"),
                            "Wading soaks the pig");
                    pig.setNoGravity(true);
                    pig.teleportTo(pig.getX(), pig.getY() + 12, pig.getZ());
                    helper.runAfterDelay(
                            30,
                            () -> {
                                helper.assertTrue(!pig.isInWaterOrRain(), "Pig left the water");
                                helper.assertTrue(
                                        MagicStatuses.has(pig, MagicStatuses.Status.WET),
                                        "A mob stays wet after leaving water");
                                helper.succeed();
                            });
                });
    }

    @GameTest(template = "empty")
    public static void wetCasterIsShockedByOwnLightning(GameTestHelper helper) {
        var player =
                new net.minecraft.server.level.ServerPlayer(
                        helper.getLevel().getServer(),
                        helper.getLevel(),
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "WetTester"),
                        net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = FakePlayerFactory.getMinecraft(helper.getLevel()).connection;
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        player.setXRot(-90);
        for (int i = 0; i < 61; i++) player.tick();
        player.setHealth(20);
        player.invulnerableTime = 0;
        player.getAbilities().invulnerable = false;
        Formula bolt = new Formula();
        bolt.add(Element.LIGHTNING);
        var spell = RecipeRegistry.resolve(bolt.key());
        SpellRuntime.cast(player, spell, false);
        helper.assertTrue(player.getHealth() == 20, "A dry caster is not shocked by own lightning");
        MagicStatuses.apply(player, MagicStatuses.Status.WET, 100, 1);
        SpellRuntime.cast(player, spell, false);
        helper.assertTrue(player.getHealth() < 20, "A wet caster is shocked by own lightning");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void literalSelfAndElementReactions(GameTestHelper helper) {
        // A real ServerPlayer is needed: NeoForge FakePlayer rejects every damage source.
        var player =
                new net.minecraft.server.level.ServerPlayer(
                        helper.getLevel().getServer(),
                        helper.getLevel(),
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "SpellTester"),
                        net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = FakePlayerFactory.getMinecraft(helper.getLevel()).connection;
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        for (int i = 0; i < 61; i++) player.tick(); // Let vanilla spawn invulnerability expire.
        player.setHealth(20);
        player.invulnerableTime = 0;
        player.getAbilities().invulnerable = false;
        Formula water = new Formula();
        water.add(Element.WATER);
        SpellRuntime.cast(player, RecipeRegistry.resolve(water.key()), true);
        helper.assertTrue(
                MagicStatuses.has(player, MagicStatuses.Status.WET), "Self water wets caster");
        Formula cold = new Formula();
        cold.add(Element.COLD);
        SpellRuntime.cast(player, RecipeRegistry.resolve(cold.key()), true);
        helper.assertTrue(player.getTicksFrozen() > 0, "Wet + cold freezes caster");
        helper.assertTrue(
                MagicStatuses.has(player, MagicStatuses.Status.BRITTLE),
                "Frozen targets become brittle");
        player.invulnerableTime = 0;
        Formula earth = new Formula();
        earth.add(Element.EARTH);
        float before = player.getHealth();
        SpellRuntime.cast(player, RecipeRegistry.resolve(earth.key()), true);
        helper.assertTrue(
                player.getHealth() == before
                        && MagicStatuses.has(player, MagicStatuses.Status.STONE_SHELL),
                "Self earth gives stone shell and mass per new spec");
        var fire = new Formula();
        fire.add(Element.FIRE);
        SpellRuntime.cast(player, RecipeRegistry.resolve(fire.key()), true);
        helper.assertTrue(player.getHealth() < before, "Bad Self still harms caster");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void committedCastRejectsAllEdits(GameTestHelper helper) {
        var player =
                FakePlayerFactory.get(
                        helper.getLevel(),
                        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "CommitTester"));
        CastingServer.input(player, 7);
        CastingServer.input(player, 0);
        CastingServer.input(player, 10);
        var before = CastingServer.snapshot(player);
        helper.assertTrue(before.remaining() > 0 && before.intent() == 1, "Self cast starts");
        for (int action : new int[] {8, 4, 9, 11, 7, -1, 1000}) CastingServer.input(player, action);
        helper.assertTrue(
                before.equals(CastingServer.snapshot(player)),
                "Commit must reject edits, mode changes and other intents");
        var server = new CastingServer();
        for (int i = 0; i < before.total(); i++)
            server.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(
                CastingServer.snapshot(player).remaining() == 0
                        && CastingServer.snapshot(player).formula() == 0,
                "Committed cast completes and consumes formula");
        helper.succeed();
    }
}

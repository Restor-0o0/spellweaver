package com.restor.magicka;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.*;
import com.restor.magicka.compat.network.PacketDistributor;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.registry.FabricBrewingRecipeRegistryBuilder;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.server.packs.PackType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTabs;

public final class Magicka implements ModInitializer {
    public static final String ID = "magicka";

    @Override
    public void onInitialize() {
        var configDir = FabricLoader.getInstance().getConfigDir();
        MagicConfig.SPEC.load(configDir.resolve("spellweaver-server.toml"));
        BalanceConfig.SPEC.load(configDir.resolve("spellweaver-balance.toml"));

        com.restor.magicka.enemy.MagicEnemies.TYPES.register(null);
        Elementals.TYPES.register(null);
        MagicBlocks.BLOCKS.register(null);
        MagicBlocks.ENTITIES.register(null);
        GearBonus.COMPONENTS.register(null);
        MagicItems.ITEMS.register(null);
        MagicItems.TABS.register(null);
        GearMenu.MENUS.register(null);
        MagicPotions.EFFECTS.register(null);
        MagicPotions.POTIONS.register(null);

        MagicItems.creative();
        com.restor.magicka.enemy.MagicEnemies.placements();

        var attributes =
                new EntityAttributeCreationEvent(FabricDefaultAttributeRegistry::register);
        com.restor.magicka.enemy.MagicEnemies.attributes(attributes);
        Elementals.attributes(attributes);

        NeoForge.EVENT_BUS.on(ServerStoppedEvent.class, Elementals::stop);
        NeoForge.EVENT_BUS.on(EntityJoinLevelEvent.class, LegendMagic::join);
        NeoForge.EVENT_BUS.on(LivingChangeTargetEvent.class, LegendMagic::target);
        NeoForge.EVENT_BUS.on(LivingIncomingDamageEvent.class, LegendMagic::ward);
        NeoForge.EVENT_BUS.on(LivingDeathEvent.class, LegendLife::death);
        NeoForge.EVENT_BUS.on(LivingIncomingDamageEvent.class, LegendLife::soulShield);
        NeoForge.EVENT_BUS.on(PlayerTickEvent.Pre.class, MagicBlocks::climbRoots);

        NeoForge.EVENT_BUS.register(new CastingServer());
        NeoForge.EVENT_BUS.register(new SpellBalance());
        NeoForge.EVENT_BUS.register(new CastModes());
        NeoForge.EVENT_BUS.register(new MagicStats());
        NeoForge.EVENT_BUS.register(new MagicGear());
        NeoForge.EVENT_BUS.register(new SpellScrolls());
        NeoForge.EVENT_BUS.register(new ScrollDrops());
        NeoForge.EVENT_BUS.register(new MageLevel());
        NeoForge.EVENT_BUS.register(new MagicPotions());
        NeoForge.EVENT_BUS.register(new PotionBelt());
        NeoForge.EVENT_BUS.register(new RecipeRegistry());
        NeoForge.EVENT_BUS.register(new MagicStatuses());
        NeoForge.EVENT_BUS.register(new SpellRuntime());
        NeoForge.EVENT_BUS.register(new RevivalManager());
        NeoForge.EVENT_BUS.register(new UndeadMinions());
        NeoForge.EVENT_BUS.register(new PolymorphManager());
        NeoForge.EVENT_BUS.register(new MagicConstructionManager());
        NeoForge.EVENT_BUS.register(new ShapePattern());
        NeoForge.EVENT_BUS.register(new com.restor.magicka.enemy.MagicEnemies());
        NeoForge.EVENT_BUS.register(new com.restor.magicka.enemy.Arena());

        MagicNetwork.register();

        FabricBrewingRecipeRegistryBuilder.BUILD.register(
                builder ->
                        NeoForge.EVENT_BUS.post(new RegisterBrewingRecipesEvent(builder)));

        var reloaders = new AddReloadListenerEvent();
        NeoForge.EVENT_BUS.post(reloaders);
        for (var listener : reloaders.getListeners())
            ResourceManagerHelper.get(PackType.SERVER_DATA)
                    .registerReloadListener(
                            new net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener() {
                                @Override
                                public net.minecraft.resources.ResourceLocation getFabricId() {
                                    return net.minecraft.resources.ResourceLocation
                                            .fromNamespaceAndPath(ID, "spell_recipes");
                                }

                                @Override
                                public java.util.concurrent.CompletableFuture<Void> reload(
                                        net.minecraft.server.packs.resources.PreparableReloadListener
                                                .PreparationBarrier barrier,
                                        net.minecraft.server.packs.resources.ResourceManager
                                                resourceManager,
                                        net.minecraft.util.profiling.ProfilerFiller preparationsProfiler,
                                        net.minecraft.util.profiling.ProfilerFiller reloadProfiler,
                                        java.util.concurrent.Executor backgroundExecutor,
                                        java.util.concurrent.Executor gameExecutor) {
                                    return listener.reload(
                                            barrier,
                                            resourceManager,
                                            preparationsProfiler,
                                            reloadProfiler,
                                            backgroundExecutor,
                                            gameExecutor);
                                }
                            });

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) ->
                        NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher)));

        ServerLifecycleEvents.SERVER_STARTING.register(PacketDistributor::setServer);
        ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> {
                    PacketDistributor.setServer(null);
                    NeoForge.EVENT_BUS.post(new ServerStoppedEvent(server));
                });
        ServerTickEvents.END_SERVER_TICK.register(
                server -> NeoForge.EVENT_BUS.post(new ServerTickEvent.Post(server)));
        ServerTickEvents.END_WORLD_TICK.register(
                level -> NeoForge.EVENT_BUS.post(new LevelTickEvent.Post(level)));

        ServerLivingEntityEvents.AFTER_DAMAGE.register(
                (entity, source, baseDamage, damageTaken, blocked) ->
                        NeoForge.EVENT_BUS.post(
                                new LivingDamageEvent.Post(entity, source, damageTaken)));
        ServerLivingEntityEvents.ALLOW_DEATH.register(
                (entity, source, amount) ->
                        !NeoForge.EVENT_BUS.post(new LivingDeathEvent(entity, source)).isCanceled());

        ServerPlayerEvents.COPY_FROM.register(
                (oldPlayer, newPlayer, alive) ->
                        NeoForge.EVENT_BUS.post(
                                new PlayerEvent.Clone(
                                        oldPlayer, newPlayer, !alive)));
        ServerPlayerEvents.AFTER_RESPAWN.register(
                (oldPlayer, newPlayer, alive) ->
                        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(newPlayer, alive)));
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {
                    var player = handler.getPlayer();
                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
                    NeoForge.EVENT_BUS.post(new OnDatapackSyncEvent(server, player));
                });
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) ->
                        NeoForge.EVENT_BUS.post(
                                new PlayerEvent.PlayerLoggedOutEvent(handler.getPlayer())));
        ServerEntityEvents.EQUIPMENT_CHANGE.register(
                (entity, slot, oldStack, newStack) ->
                        NeoForge.EVENT_BUS.post(
                                new LivingEquipmentChangeEvent(entity, slot, oldStack, newStack)));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(
                (server, manager, success) -> {
                    if (success)
                        NeoForge.EVENT_BUS.post(new OnDatapackSyncEvent(server, null));
                });
        ServerPlayerEvents.JOIN.register(SettingsData::sendConfigs);

        net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register(
                (tracked, receiver) -> {
                    if (tracked instanceof net.minecraft.server.level.ServerPlayer target
                            && receiver instanceof net.minecraft.server.level.ServerPlayer watcher)
                        NeoForge.EVENT_BUS.post(new PlayerEvent.StartTracking(watcher, target));
                });
        registerBiomeSpawns();
        registerInteractions();
        LootBridge.register();
    }


    private static void registerInteractions() {
        AttackBlockCallback.EVENT.register(
                (player, level, hand, pos, direction) -> {
                    var event = new PlayerInteractEvent.LeftClickBlock(player, hand, pos);
                    NeoForge.EVENT_BUS.post(event);
                    return event.isCanceled() ? cancelResult(event.getCancellationResult()) : InteractionResult.PASS;
                });
        UseBlockCallback.EVENT.register(
                (player, level, hand, hit) -> {
                    var event =
                            new PlayerInteractEvent.RightClickBlock(
                                    player, hand, hit.getBlockPos(), hit.getDirection());
                    NeoForge.EVENT_BUS.post(event);
                    return event.isCanceled() ? cancelResult(event.getCancellationResult()) : InteractionResult.PASS;
                });
        UseItemCallback.EVENT.register(
                (player, level, hand) -> {
                    var event = new PlayerInteractEvent.RightClickItem(player, hand);
                    NeoForge.EVENT_BUS.post(event);
                    if (event.isCanceled())
                        return new InteractionResultHolder<>(cancelResult(event.getCancellationResult()), event.getItemStack());
                    return InteractionResultHolder.pass(event.getItemStack());
                });
        AttackEntityCallback.EVENT.register(
                (player, level, hand, entity, hit) -> {
                    var event = new AttackEntityEvent(player, entity);
                    NeoForge.EVENT_BUS.post(event);
                    return event.isCanceled() ? InteractionResult.FAIL : InteractionResult.PASS;
                });
        UseEntityCallback.EVENT.register(
                (player, level, hand, entity, hit) -> {
                    var event = new PlayerInteractEvent.EntityInteract(player, hand, entity);
                    NeoForge.EVENT_BUS.post(event);
                    return event.isCanceled() ? cancelResult(event.getCancellationResult()) : InteractionResult.PASS;
                });
    }

    private static InteractionResult cancelResult(InteractionResult result) {
        return result == InteractionResult.PASS ? InteractionResult.FAIL : result;
    }

    private static void registerBiomeSpawns() {
        var overworld = BiomeSelectors.tag(BiomeTags.IS_OVERWORLD);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.CAVE_SKITTER.get(), 12, 3, 6);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.SHIELD_BEETLE.get(), 4, 1, 2);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.STONE_CRAWLER.get(), 3, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.MUSHROOM_NURSE.get(), 3, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.ELEMENT_BINDER.get(), 2, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.BURROWER.get(), 3, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.CAVE_WISP.get(), 5, 1, 3);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.STONE_EATER.get(), 2, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.FLOOD_CASTER.get(), 3, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.COUNTERMAGE.get(), 1, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.SPARK_IMP.get(), 4, 2, 3);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_WARRIOR.get(), 4, 2, 4);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_ARCHER.get(), 3, 1, 3);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_MAGE.get(), 2, 1, 2);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_FROST_MAGE.get(), 1, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_STORM_MAGE.get(), 1, 1, 1);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_BOMBER.get(), 2, 1, 2);
        BiomeModifications.addSpawn(
                overworld, MobCategory.MONSTER, com.restor.magicka.enemy.MagicEnemies.GOBLIN_SHAMAN.get(), 1, 1, 1);
    }
}

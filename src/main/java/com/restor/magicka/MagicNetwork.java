package com.restor.magicka;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client-server payloads for casting, stats, HUD and screens. */
public final class MagicNetwork {
    public record SettingsUpdate(int request, String json) implements CustomPacketPayload {
        public static final Type<SettingsUpdate> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "settings_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SettingsUpdate> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.request);
                            b.writeUtf(v.json, 32767);
                        },
                        b -> new SettingsUpdate(b.readVarInt(), b.readUtf(32767)));

        @Override
        public Type<SettingsUpdate> type() {
            return TYPE;
        }
    }

    public record SettingsResult(int request, boolean success, String reason, String detail)
            implements CustomPacketPayload {
        public static final Type<SettingsResult> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "settings_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SettingsResult> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.request);
                            b.writeBoolean(v.success);
                            b.writeUtf(v.reason, 32);
                            b.writeUtf(v.detail, 128);
                        },
                        b ->
                                new SettingsResult(
                                        b.readVarInt(),
                                        b.readBoolean(),
                                        b.readUtf(32),
                                        b.readUtf(128)));

        @Override
        public Type<SettingsResult> type() {
            return TYPE;
        }
    }

    public static java.util.function.Consumer<SettingsResult> settingsReceiver = v -> {};

    public record Balance(
            boolean visible,
            int waitTicks,
            float mana,
            float manaMax,
            float strain,
            float strainMax)
            implements CustomPacketPayload {
        public static final Balance EMPTY = new Balance(false, 0, -1, 0, -1, 0);
        public static final Type<Balance> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "balance"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Balance> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeBoolean(v.visible);
                            b.writeVarInt(v.waitTicks);
                            b.writeFloat(v.mana);
                            b.writeFloat(v.manaMax);
                            b.writeFloat(v.strain);
                            b.writeFloat(v.strainMax);
                        },
                        b ->
                                new Balance(
                                        b.readBoolean(),
                                        b.readVarInt(),
                                        b.readFloat(),
                                        b.readFloat(),
                                        b.readFloat(),
                                        b.readFloat()));

        @Override
        public Type<Balance> type() {
            return TYPE;
        }
    }

    public static Balance clientBalance = Balance.EMPTY;

    public record Visual(
            int kind,
            int formula,
            net.minecraft.world.phys.Vec3 from,
            net.minecraft.world.phys.Vec3 to,
            float radius,
            int ticks,
            int anchor,
            float bend,
            float reach)
            implements CustomPacketPayload {
        public static final Type<Visual> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "visual"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Visual> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.kind);
                            b.writeVarInt(v.formula);
                            b.writeDouble(v.from.x);
                            b.writeDouble(v.from.y);
                            b.writeDouble(v.from.z);
                            b.writeDouble(v.to.x);
                            b.writeDouble(v.to.y);
                            b.writeDouble(v.to.z);
                            b.writeFloat(v.radius);
                            b.writeVarInt(v.ticks);
                            b.writeVarInt(v.anchor + 1);
                            b.writeFloat(v.bend);
                            b.writeFloat(v.reach);
                        },
                        b ->
                                new Visual(
                                        b.readVarInt(),
                                        b.readVarInt(),
                                        new net.minecraft.world.phys.Vec3(
                                                b.readDouble(), b.readDouble(), b.readDouble()),
                                        new net.minecraft.world.phys.Vec3(
                                                b.readDouble(), b.readDouble(), b.readDouble()),
                                        b.readFloat(),
                                        b.readVarInt(),
                                        b.readVarInt() - 1,
                                        b.readFloat(),
                                        b.readFloat()));

        @Override
        public Type<Visual> type() {
            return TYPE;
        }
    }

    public static java.util.function.Consumer<Visual> visualReceiver = v -> {};

    public record QuickFill(int formula) implements CustomPacketPayload {
        public static final Type<QuickFill> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "quick_fill"));
        public static final StreamCodec<RegistryFriendlyByteBuf, QuickFill> CODEC =
                StreamCodec.of(
                        (b, v) -> b.writeVarInt(v.formula), b -> new QuickFill(b.readVarInt()));

        @Override
        public Type<QuickFill> type() {
            return TYPE;
        }
    }

    public record QueueState(int formula, int elapsed) implements CustomPacketPayload {
        public static final Type<QueueState> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "queue"));
        public static final StreamCodec<RegistryFriendlyByteBuf, QueueState> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.formula);
                            b.writeVarInt(v.elapsed);
                        },
                        b -> new QueueState(b.readVarInt(), b.readVarInt()));

        @Override
        public Type<QueueState> type() {
            return TYPE;
        }
    }

    public static QueueState clientQueue = new QueueState(0, 0);

    public record Construction(java.util.UUID id, int placed, int remaining)
            implements CustomPacketPayload {
        public static final Type<Construction> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "construction"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Construction> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeUUID(v.id);
                            b.writeVarInt(v.placed);
                            b.writeVarInt(v.remaining);
                        },
                        b -> new Construction(b.readUUID(), b.readVarInt(), b.readVarInt()));

        @Override
        public Type<Construction> type() {
            return TYPE;
        }
    }

    public static Construction clientConstruction;

    public record Catalog(boolean reset, boolean last, java.util.List<String> entries)
            implements CustomPacketPayload {
        public static final Type<Catalog> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "catalog"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Catalog> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeBoolean(v.reset);
                            b.writeBoolean(v.last);
                            b.writeVarInt(v.entries.size());
                            for (String s : v.entries) b.writeUtf(s, 65536);
                        },
                        b -> {
                            boolean reset = b.readBoolean(), last = b.readBoolean();
                            int count = b.readVarInt();
                            if (count < 0 || count > 12)
                                throw new IllegalArgumentException("Catalog chunk too large");
                            var entries = new java.util.ArrayList<String>();
                            for (int i = 0; i < count; i++) entries.add(b.readUtf(65536));
                            return new Catalog(reset, last, entries);
                        });

        @Override
        public Type<Catalog> type() {
            return TYPE;
        }
    }

    public record Shape(int entity, String shape) implements CustomPacketPayload {
        public static final Type<Shape> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "shape"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Shape> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.entity);
                            b.writeUtf(v.shape, 64);
                        },
                        b -> new Shape(b.readVarInt(), b.readUtf(64)));

        @Override
        public Type<Shape> type() {
            return TYPE;
        }
    }

    public static final java.util.Map<Integer, String> clientShapes = new java.util.HashMap<>();

    public record Locks(int mask, int ticks) implements CustomPacketPayload {
        public static final Type<Locks> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "locks"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Locks> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.mask);
                            b.writeVarInt(v.ticks);
                        },
                        b -> new Locks(b.readVarInt(), b.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static int clientLocks;
    public static long clientLocksUntil;

    public record Statuses(int entity, int mask) implements CustomPacketPayload {
        public static final Type<Statuses> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "statuses"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Statuses> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.entity);
                            b.writeVarInt(v.mask);
                        },
                        b -> new Statuses(b.readVarInt(), b.readVarInt()));

        @Override
        public Type<Statuses> type() {
            return TYPE;
        }
    }

    public record Stats(int[] values, int[] gear) implements CustomPacketPayload {
        public static final Type<Stats> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "stats"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stats> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            writeRow(b, v.values);
                            writeRow(b, v.gear);
                        },
                        b -> new Stats(readRow(b), readRow(b)));

        private static void writeRow(RegistryFriendlyByteBuf b, int[] row) {
            b.writeVarInt(row.length);
            for (int x : row) b.writeVarInt(x + 10000);
        }

        private static int[] readRow(RegistryFriendlyByteBuf b) {
            int n = b.readVarInt();
            if (n < 0 || n > 64) throw new IllegalArgumentException("Too many stats");
            int[] row = new int[n];
            for (int i = 0; i < n; i++) row[i] = b.readVarInt() - 10000;
            return row;
        }

        @Override
        public Type<Stats> type() {
            return TYPE;
        }
    }

    public record ShapeGrid(long low, long high) implements CustomPacketPayload {
        public static final Type<ShapeGrid> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "shape_grid"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShapeGrid> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeLong(v.low);
                            b.writeLong(v.high);
                        },
                        b -> new ShapeGrid(b.readLong(), b.readLong()));

        @Override
        public Type<ShapeGrid> type() {
            return TYPE;
        }
    }

    public static long[] clientPattern = ShapePattern.defaults();

    public record SetShapeGrid(long low, long high) implements CustomPacketPayload {
        public static final Type<SetShapeGrid> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "set_shape_grid"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetShapeGrid> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeLong(v.low);
                            b.writeLong(v.high);
                        },
                        b -> new SetShapeGrid(b.readLong(), b.readLong()));

        @Override
        public Type<SetShapeGrid> type() {
            return TYPE;
        }
    }

    public record SetStat(int index, int value) implements CustomPacketPayload {
        public static final Type<SetStat> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "set_stat"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetStat> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.index);
                            b.writeVarInt(v.value);
                        },
                        b -> new SetStat(b.readVarInt(), b.readVarInt()));

        @Override
        public Type<SetStat> type() {
            return TYPE;
        }
    }

    public record Scrolls(boolean all, java.util.List<String> known)
            implements CustomPacketPayload {
        public static final Type<Scrolls> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "scrolls"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Scrolls> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeBoolean(v.all);
                            b.writeVarInt(v.known.size());
                            for (String s : v.known) b.writeUtf(s, 256);
                        },
                        b -> {
                            boolean all = b.readBoolean();
                            int count = b.readVarInt();
                            if (count < 0 || count > RecipeRegistry.CATALOG_SIZE + 256)
                                throw new IllegalArgumentException("Too many scrolls");
                            var known = new java.util.ArrayList<String>();
                            for (int i = 0; i < count; i++) known.add(b.readUtf(256));
                            return new Scrolls(all, known);
                        });

        @Override
        public Type<Scrolls> type() {
            return TYPE;
        }
    }

    public record MageXp(int xp) implements CustomPacketPayload {
        public static final Type<MageXp> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "mage_xp"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MageXp> CODEC =
                StreamCodec.of((b, v) -> b.writeVarInt(v.xp), b -> new MageXp(b.readVarInt()));

        @Override
        public Type<MageXp> type() {
            return TYPE;
        }
    }

    public record Config(String file, byte[] data) implements CustomPacketPayload {
        public static final Type<Config> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Config> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeUtf(v.file);
                            b.writeByteArray(v.data);
                        },
                        b -> new Config(b.readUtf(), b.readByteArray()));

        @Override
        public Type<Config> type() {
            return TYPE;
        }
    }

    public record Belt(
            java.util.List<net.minecraft.world.item.ItemStack> items, int first, int second)
            implements CustomPacketPayload {
        public static final Type<Belt> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "belt"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Belt> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.items.size());
                            for (var s : v.items)
                                net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.encode(
                                        b, s);
                            b.writeVarInt(v.first);
                            b.writeVarInt(v.second);
                        },
                        b -> {
                            int count = b.readVarInt();
                            if (count < 0 || count > MagicGear.BELT)
                                throw new IllegalArgumentException("Belt too large");
                            var items =
                                    new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
                            for (int i = 0; i < count; i++)
                                items.add(
                                        net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC
                                                .decode(b));
                            return new Belt(
                                    items,
                                    Math.clamp(b.readVarInt(), 0, MagicGear.BELT - 1),
                                    Math.clamp(b.readVarInt(), 0, MagicGear.BELT - 1));
                        });

        @Override
        public Type<Belt> type() {
            return TYPE;
        }
    }

    public record BeltAction(int button, int slot) implements CustomPacketPayload {
        public static final Type<BeltAction> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "belt_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BeltAction> CODEC =
                StreamCodec.of(
                        (b, v) -> {
                            b.writeVarInt(v.button);
                            b.writeVarInt(v.slot + 1);
                        },
                        b -> new BeltAction(b.readVarInt(), b.readVarInt() - 1));

        @Override
        public Type<BeltAction> type() {
            return TYPE;
        }
    }

    public static int[] clientStats = MagicStats.defaults();
    public static int[] clientGear = new int[MagicStats.COUNT];
    public static final java.util.List<String> catalogBuffer = new java.util.ArrayList<>();
    public static final java.util.Map<Integer, Integer> clientStatuses = new java.util.HashMap<>();

    public static void clearClient() {
        clientBalance = Balance.EMPTY;
        clientState = new State(false, 0, 0, 0, 0, 0, false, false);
        clientQueue = new QueueState(0, 0);
        catalogBuffer.clear();
        clientStatuses.clear();
        clientShapes.clear();
        clientConstruction = null;
        clientLocks = 0;
        clientLocksUntil = 0;
        clientStats = MagicStats.defaults();
        clientGear = new int[MagicStats.COUNT];
        clientPattern = ShapePattern.defaults();
        RecipeRegistry.resetClient();
        SpellScrolls.acceptClient(false, java.util.List.of());
        MageLevel.acceptClient(0);
        PotionBelt.clearClient();
    }

    public static void construction(
            ServerPlayer player, java.util.UUID id, int placed, int remaining) {
        Formula formula = Formula.unpack(CastingServer.snapshot(player).formula());
        if (!formula.empty())
            CastingServer.construction(
                    player,
                    Math.max(0, MagicStats.resolve(player, formula.key()).budget() - remaining));
        com.restor.magicka.compat.network.PacketDistributor.sendToPlayer(
                player, new Construction(id, placed, remaining));
    }

    // One bounded command, never client-provided world coordinates or block counts.
    public record Input(int action) implements CustomPacketPayload {
        public static final Type<Input> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC =
                StreamCodec.of(
                        (buf, value) -> buf.writeVarInt(value.action),
                        buf -> new Input(buf.readVarInt()));

        @Override
        public Type<Input> type() {
            return TYPE;
        }
    }

    public record State(
            boolean enabled,
            int formula,
            int remaining,
            int total,
            int intent,
            int budget,
            boolean instant,
            boolean channeling)
            implements CustomPacketPayload {
        public static final Type<State> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Magicka.ID, "state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC =
                StreamCodec.of(
                        (buf, v) -> {
                            buf.writeBoolean(v.enabled);
                            buf.writeVarInt(v.formula);
                            buf.writeVarInt(v.remaining);
                            buf.writeVarInt(v.total);
                            buf.writeVarInt(v.intent);
                            buf.writeVarInt(v.budget);
                            buf.writeBoolean(v.instant);
                            buf.writeBoolean(v.channeling);
                        },
                        buf ->
                                new State(
                                        buf.readBoolean(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readBoolean(),
                                        buf.readBoolean()));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    /** Contains no client classes, so the payload handler is safe on dedicated servers. */
    public static State clientState = new State(false, 0, 0, 0, 0, 0, false, false);

    public static void register() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay().register(SettingsUpdate.TYPE, SettingsUpdate.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay().register(QuickFill.TYPE, QuickFill.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay().register(Input.TYPE, Input.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay().register(BeltAction.TYPE, BeltAction.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay().register(SetShapeGrid.TYPE, SetShapeGrid.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.serverboundPlay().register(SetStat.TYPE, SetStat.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(SettingsResult.TYPE, SettingsResult.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Balance.TYPE, Balance.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Visual.TYPE, Visual.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Locks.TYPE, Locks.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(QueueState.TYPE, QueueState.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Construction.TYPE, Construction.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Stats.TYPE, Stats.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Belt.TYPE, Belt.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Config.TYPE, Config.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(MageXp.TYPE, MageXp.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Scrolls.TYPE, Scrolls.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(ShapeGrid.TYPE, ShapeGrid.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Shape.TYPE, Shape.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Statuses.TYPE, Statuses.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(Catalog.TYPE, Catalog.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(SettingsUpdate.TYPE, (packet, context) -> {
            if (context.player() instanceof ServerPlayer p) SettingsData.apply(p, packet);
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(QuickFill.TYPE, (packet, context) -> {
            if (context.player() instanceof ServerPlayer p) CastingServer.quickFill(p, packet.formula);
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(Input.TYPE, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) CastingServer.input(player, packet.action());
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(BeltAction.TYPE, (packet, context) -> {
            if (context.player() instanceof ServerPlayer p) {
                if (packet.slot < 0) PotionBelt.drink(p, packet.button);
                else PotionBelt.select(p, packet.button, packet.slot);
            }
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(SetShapeGrid.TYPE, (packet, context) -> {
            if (context.player() instanceof ServerPlayer p) ShapePattern.store(p, packet.low, packet.high);
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(SetStat.TYPE, (packet, context) -> {
            if (context.player() instanceof ServerPlayer p) {
                if (packet.index < 0) MagicStats.reset(p);
                else MagicStats.set(p, packet.index, packet.value);
            }
        });
    }

        public static final class ClientReceivers {
        public static void register() {
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.SettingsResult.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MagicNetwork.settingsReceiver.accept(packet)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Balance.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MagicNetwork.clientBalance = packet));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Visual.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MagicNetwork.visualReceiver.accept(packet)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Locks.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () -> {
                                                MagicNetwork.clientLocks = packet.mask;
                                                MagicNetwork.clientLocksUntil =
                                                        System.currentTimeMillis() + packet.ticks * 50L;
                                            }));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.QueueState.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MagicNetwork.clientQueue = packet));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.State.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MagicNetwork.clientState = packet));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Construction.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MagicNetwork.clientConstruction = packet));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Stats.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () -> {
                                                int[] v = MagicStats.defaults();
                                                System.arraycopy(
                                                        packet.values,
                                                        0,
                                                        v,
                                                        0,
                                                        Math.min(v.length, packet.values.length));
                                                MagicNetwork.clientStats = v;
                                                int[] g = new int[MagicStats.COUNT];
                                                System.arraycopy(
                                                        packet.gear,
                                                        0,
                                                        g,
                                                        0,
                                                        Math.min(g.length, packet.gear.length));
                                                MagicNetwork.clientGear = g;
                                            }));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Belt.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () ->
                                                    PotionBelt.acceptClient(
                                                            packet.items, packet.first, packet.second)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Config.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () ->
                                                    SettingsData.receiveSyncedConfig(
                                                            packet.file, packet.data)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.MageXp.TYPE,
                    (packet, context) ->
                            context.client().execute(() -> MageLevel.acceptClient(packet.xp)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Scrolls.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () ->
                                                    SpellScrolls.acceptClient(packet.all, packet.known)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.ShapeGrid.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () ->
                                                    MagicNetwork.clientPattern =
                                                            ShapePattern.sanitize(
                                                                    packet.low, packet.high)));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Shape.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () -> {
                                                if (packet.shape.isEmpty())
                                                    MagicNetwork.clientShapes.remove(packet.entity);
                                                else
                                                    MagicNetwork.clientShapes.put(
                                                            packet.entity, packet.shape);
                                            }));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Statuses.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () -> {
                                                if (packet.mask == 0)
                                                    MagicNetwork.clientStatuses.remove(packet.entity);
                                                else
                                                    MagicNetwork.clientStatuses.put(
                                                            packet.entity, packet.mask);
                                            }));
            ClientPlayNetworking.registerGlobalReceiver(
                    MagicNetwork.Catalog.TYPE,
                    (packet, context) ->
                            context.client()
                                    .execute(
                                            () -> {
                                                if (packet.reset) MagicNetwork.catalogBuffer.clear();
                                                MagicNetwork.catalogBuffer.addAll(packet.entries);
                                                if (MagicNetwork.catalogBuffer.size()
                                                        > RecipeRegistry.CATALOG_SIZE + 256)
                                                    throw new IllegalArgumentException(
                                                            "Catalog too large");
                                                if (packet.last) {
                                                    RecipeRegistry.acceptClient(
                                                            MagicNetwork.catalogBuffer);
                                                    MagicNetwork.catalogBuffer.clear();
                                                }
                                            }));
        }


    }

    private MagicNetwork() {}
}

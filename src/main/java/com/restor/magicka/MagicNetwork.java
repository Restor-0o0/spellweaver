package com.restor.magicka;

import net.minecraft.util.Mth;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class MagicNetwork {
    public record SettingsUpdate(int request,String json) implements Packet {
        public static final Codec<SettingsUpdate> CODEC=Codec.of((b,v)->{b.writeVarInt(v.request);b.writeUtf(v.json,32767);},b->new SettingsUpdate(b.readVarInt(),b.readUtf(32767)));
    }
    public record SettingsResult(int request,boolean success,String reason,String detail) implements Packet {
        public static final Codec<SettingsResult> CODEC=Codec.of((b,v)->{b.writeVarInt(v.request);b.writeBoolean(v.success);b.writeUtf(v.reason,32);b.writeUtf(v.detail,128);},b->new SettingsResult(b.readVarInt(),b.readBoolean(),b.readUtf(32),b.readUtf(128)));
    }
    public static java.util.function.Consumer<SettingsResult> settingsReceiver=v->{};
    public record Balance(boolean visible,int waitTicks,float mana,float manaMax,float strain,float strainMax) implements Packet {
        public static final Balance EMPTY=new Balance(false,0,-1,0,-1,0);
        public static final Codec<Balance> CODEC=Codec.of((b,v)->{b.writeBoolean(v.visible);b.writeVarInt(v.waitTicks);b.writeFloat(v.mana);b.writeFloat(v.manaMax);b.writeFloat(v.strain);b.writeFloat(v.strainMax);},b->new Balance(b.readBoolean(),b.readVarInt(),b.readFloat(),b.readFloat(),b.readFloat(),b.readFloat()));
    }
    public static Balance clientBalance=Balance.EMPTY;
    public record Visual(int kind,int formula,net.minecraft.world.phys.Vec3 from,net.minecraft.world.phys.Vec3 to,float radius,int ticks,int anchor,float bend,float reach) implements Packet {
        public static final Codec<Visual> CODEC=Codec.of((b,v)->{b.writeVarInt(v.kind);b.writeVarInt(v.formula);b.writeDouble(v.from.x);b.writeDouble(v.from.y);b.writeDouble(v.from.z);b.writeDouble(v.to.x);b.writeDouble(v.to.y);b.writeDouble(v.to.z);b.writeFloat(v.radius);b.writeVarInt(v.ticks);b.writeVarInt(v.anchor+1);b.writeFloat(v.bend);b.writeFloat(v.reach);},
                b->new Visual(b.readVarInt(),b.readVarInt(),new net.minecraft.world.phys.Vec3(b.readDouble(),b.readDouble(),b.readDouble()),new net.minecraft.world.phys.Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readFloat(),b.readVarInt(),b.readVarInt()-1,b.readFloat(),b.readFloat()));
    }
    public static java.util.function.Consumer<Visual> visualReceiver=v->{};
    public record QuickFill(int formula) implements Packet {
        public static final Codec<QuickFill> CODEC=Codec.of((b,v)->b.writeVarInt(v.formula),b->new QuickFill(b.readVarInt()));
    }
    public record QueueState(int formula,int elapsed) implements Packet {
        public static final Codec<QueueState> CODEC=Codec.of((b,v)->{b.writeVarInt(v.formula);b.writeVarInt(v.elapsed);},b->new QueueState(b.readVarInt(),b.readVarInt()));
    }
    public static QueueState clientQueue=new QueueState(0,0);
    public record Construction(java.util.UUID id,int placed,int remaining) implements Packet {
        public static final Codec<Construction> CODEC=Codec.of((b,v)->{b.writeUUID(v.id);b.writeVarInt(v.placed);b.writeVarInt(v.remaining);},b->new Construction(b.readUUID(),b.readVarInt(),b.readVarInt()));
    }
    public static Construction clientConstruction;
    public record Catalog(boolean reset, boolean last, java.util.List<String> entries) implements Packet {
        public static final Codec<Catalog> CODEC = Codec.of((b,v)->{
            b.writeBoolean(v.reset);b.writeBoolean(v.last);b.writeVarInt(v.entries.size());for(String s:v.entries)b.writeUtf(s,65536);
        }, b->{boolean reset=b.readBoolean(),last=b.readBoolean();int count=b.readVarInt();if(count<0 || count>12)throw new IllegalArgumentException("Catalog chunk too large");var entries=new java.util.ArrayList<String>();for(int i=0;i<count;i++)entries.add(b.readUtf(65536));return new Catalog(reset,last,entries);});
    }
    public record Shape(int entity, String shape) implements Packet {
        public static final Codec<Shape> CODEC=Codec.of((b,v)->{b.writeVarInt(v.entity);b.writeUtf(v.shape,64);},b->new Shape(b.readVarInt(),b.readUtf(64)));
    }
    public static final java.util.Map<Integer,String> clientShapes=new java.util.HashMap<>();
    public record Locks(int mask,int ticks) implements Packet {
        public static final Codec<Locks> CODEC=Codec.of((b,v)->{b.writeVarInt(v.mask);b.writeVarInt(v.ticks);},b->new Locks(b.readVarInt(),b.readVarInt()));
    }
    public static int clientLocks;
    public static long clientLocksUntil;
    public record Statuses(int entity, int mask) implements Packet {
        public static final Codec<Statuses> CODEC=Codec.of((b,v)->{b.writeVarInt(v.entity);b.writeVarInt(v.mask);},b->new Statuses(b.readVarInt(),b.readVarInt()));
    }
    public record Stats(int[] values,int[] gear) implements Packet {
        public static final Codec<Stats> CODEC=Codec.of((b,v)->{writeRow(b,v.values);writeRow(b,v.gear);},
                b->new Stats(readRow(b),readRow(b)));
        private static void writeRow(FriendlyByteBuf b,int[] row){b.writeVarInt(row.length);for(int x:row)b.writeVarInt(x+10000);}
        private static int[] readRow(FriendlyByteBuf b){
            int n=b.readVarInt();if(n<0 || n>64)throw new IllegalArgumentException("Too many stats");
            int[] row=new int[n];for(int i=0;i<n;i++)row[i]=b.readVarInt()-10000;return row;
        }
    }
    public record ShapeGrid(long low, long high) implements Packet {
        public static final Codec<ShapeGrid> CODEC=Codec.of((b,v)->{b.writeLong(v.low);b.writeLong(v.high);},b->new ShapeGrid(b.readLong(),b.readLong()));
    }
    public static long[] clientPattern=ShapePattern.defaults();
    public record SetShapeGrid(long low, long high) implements Packet {
        public static final Codec<SetShapeGrid> CODEC=Codec.of((b,v)->{b.writeLong(v.low);b.writeLong(v.high);},b->new SetShapeGrid(b.readLong(),b.readLong()));
    }
    public record SetStat(int index, int value) implements Packet {
        public static final Codec<SetStat> CODEC=Codec.of((b,v)->{b.writeVarInt(v.index);b.writeVarInt(v.value);},b->new SetStat(b.readVarInt(),b.readVarInt()));
    }
    public record Scrolls(boolean all, java.util.List<String> known) implements Packet {
        public static final Codec<Scrolls> CODEC=Codec.of((b,v)->{b.writeBoolean(v.all);b.writeVarInt(v.known.size());for(String s:v.known)b.writeUtf(s,256);},
                b->{boolean all=b.readBoolean();int count=b.readVarInt();if(count<0 || count>RecipeRegistry.CATALOG_SIZE+256)throw new IllegalArgumentException("Too many scrolls");var known=new java.util.ArrayList<String>();for(int i=0;i<count;i++)known.add(b.readUtf(256));return new Scrolls(all,known);});
    }
    public record MageXp(int xp) implements Packet {
        public static final Codec<MageXp> CODEC=Codec.of((b,v)->b.writeVarInt(v.xp),b->new MageXp(b.readVarInt()));
    }
    public record Config(String file, byte[] data) implements Packet {
        public static final Codec<Config> CODEC=Codec.of((b,v)->{b.writeUtf(v.file);b.writeByteArray(v.data);},b->new Config(b.readUtf(),b.readByteArray()));
    }
    public record Belt(java.util.List<net.minecraft.world.item.ItemStack> items, int first, int second) implements Packet {
        public static final Codec<Belt> CODEC=Codec.of((b,v)->{b.writeVarInt(v.items.size());for(var s:v.items)b.writeItem(s);b.writeVarInt(v.first);b.writeVarInt(v.second);},
                b->{int count=b.readVarInt();if(count<0 || count>MagicGear.BELT)throw new IllegalArgumentException("Belt too large");var items=new java.util.ArrayList<net.minecraft.world.item.ItemStack>();for(int i=0;i<count;i++)items.add(b.readItem());
                    return new Belt(items,Mth.clamp(b.readVarInt(),0,MagicGear.BELT-1),Mth.clamp(b.readVarInt(),0,MagicGear.BELT-1));});
    }
    public record BeltAction(int button, int slot) implements Packet {
        public static final Codec<BeltAction> CODEC=Codec.of((b,v)->{b.writeVarInt(v.button);b.writeVarInt(v.slot+1);},b->new BeltAction(b.readVarInt(),b.readVarInt()-1));
    }
    public static int[] clientStats=MagicStats.defaults();
    public static int[] clientGear=new int[MagicStats.COUNT];
    private static final java.util.List<String> catalogBuffer=new java.util.ArrayList<>();
    public static final java.util.Map<Integer,Integer> clientStatuses=new java.util.HashMap<>();
    public static void clearClient(){clientBalance=Balance.EMPTY;clientState=new State(false,0,0,0,0,0,false,false);clientQueue=new QueueState(0,0);catalogBuffer.clear();clientStatuses.clear();clientShapes.clear();clientConstruction=null;clientLocks=0;clientLocksUntil=0;clientStats=MagicStats.defaults();clientGear=new int[MagicStats.COUNT];clientPattern=ShapePattern.defaults();RecipeRegistry.resetClient();SpellScrolls.acceptClient(false,java.util.List.of());MageLevel.acceptClient(0);PotionBelt.clearClient();}
    public static void construction(ServerPlayer player, java.util.UUID id, int placed, int remaining){
        Formula formula=Formula.unpack(CastingServer.snapshot(player).formula());
        if(!formula.empty()) CastingServer.construction(player,Math.max(0,MagicStats.resolve(player,formula.key()).budget()-remaining));
        sendToPlayer(player,new Construction(id,placed,remaining));
    }
    // One bounded command, never client-provided world coordinates or block counts.
    public record Input(int action) implements Packet {
        public static final Codec<Input> CODEC = Codec.of(
                (buf, value) -> buf.writeVarInt(value.action), buf -> new Input(buf.readVarInt()));
    }
    public record State(boolean enabled, int formula, int remaining, int total, int intent, int budget, boolean instant, boolean channeling) implements Packet {
        public static final Codec<State> CODEC = Codec.of(
                (buf, v) -> { buf.writeBoolean(v.enabled); buf.writeVarInt(v.formula); buf.writeVarInt(v.remaining); buf.writeVarInt(v.total); buf.writeVarInt(v.intent); buf.writeVarInt(v.budget); buf.writeBoolean(v.instant); buf.writeBoolean(v.channeling); },
                buf -> new State(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean()));
    }
    /** Contains no client classes, so the payload handler is safe on dedicated servers. */
    public static State clientState = new State(false, 0, 0, 0, 0, 0, false, false);
    public static void register() {
        toServer(SettingsUpdate.class,SettingsUpdate.CODEC,(packet,player)->SettingsData.apply(player,packet));
        toClient(SettingsResult.class,SettingsResult.CODEC,packet->settingsReceiver.accept(packet));
        toClient(Balance.class,Balance.CODEC,packet->clientBalance=packet);
        toClient(Visual.class,Visual.CODEC,packet->visualReceiver.accept(packet));
        toServer(QuickFill.class,QuickFill.CODEC,(packet,p)->{CastingServer.quickFill(p,packet.formula);});
        toClient(Locks.class,Locks.CODEC,packet->{clientLocks=packet.mask;clientLocksUntil=System.currentTimeMillis()+packet.ticks*50L;});
        toClient(QueueState.class,QueueState.CODEC,packet->clientQueue=packet);
        toServer(Input.class,Input.CODEC,(packet,player)->CastingServer.input(player, packet.action()));
        toClient(State.class,State.CODEC,packet->clientState = packet);
        toClient(Construction.class,Construction.CODEC,packet->clientConstruction=packet);
        toClient(Stats.class,Stats.CODEC,packet->{
            int[] v=MagicStats.defaults();System.arraycopy(packet.values,0,v,0,Math.min(v.length,packet.values.length));clientStats=v;
            int[] g=new int[MagicStats.COUNT];System.arraycopy(packet.gear,0,g,0,Math.min(g.length,packet.gear.length));clientGear=g;
        });
        toClient(Belt.class,Belt.CODEC,packet->PotionBelt.acceptClient(packet.items,packet.first,packet.second));
        toServer(BeltAction.class,BeltAction.CODEC,(packet,p)->{if(packet.slot<0)PotionBelt.drink(p,packet.button);else PotionBelt.select(p,packet.button,packet.slot);});
        toClient(Config.class,Config.CODEC,packet->acceptConfig(packet));
        toClient(MageXp.class,MageXp.CODEC,packet->MageLevel.acceptClient(packet.xp));
        toClient(Scrolls.class,Scrolls.CODEC,packet->SpellScrolls.acceptClient(packet.all,packet.known));
        toClient(ShapeGrid.class,ShapeGrid.CODEC,packet->clientPattern=ShapePattern.sanitize(packet.low,packet.high));
        toServer(SetShapeGrid.class,SetShapeGrid.CODEC,(packet,p)->ShapePattern.store(p,packet.low,packet.high));
        toServer(SetStat.class,SetStat.CODEC,(packet,p)->{if(packet.index<0)MagicStats.reset(p);else MagicStats.set(p,packet.index,packet.value);});
        toClient(Shape.class,Shape.CODEC,packet->{if(packet.shape.isEmpty())clientShapes.remove(packet.entity);else clientShapes.put(packet.entity,packet.shape);});
        toClient(Statuses.class,Statuses.CODEC,packet->{if(packet.mask==0)clientStatuses.remove(packet.entity);else clientStatuses.put(packet.entity,packet.mask);});
        toClient(Catalog.class,Catalog.CODEC,packet->{
            if(packet.reset)catalogBuffer.clear();catalogBuffer.addAll(packet.entries);
            if(catalogBuffer.size()>RecipeRegistry.CATALOG_SIZE+256)throw new IllegalArgumentException("Catalog too large");
            if(packet.last){RecipeRegistry.acceptClient(catalogBuffer);catalogBuffer.clear();}
        });
    }
    private static void acceptConfig(Config packet) {
        SettingsData.receiveSyncedConfig(packet.file, packet.data);
    }
    public static void sendConfig(net.minecraft.server.MinecraftServer server, String file) {
        var spec = file.equals("spellweaver-server.toml") ? MagicConfig.SPEC
                : file.equals("spellweaver-balance.toml") ? BalanceConfig.SPEC : null;
        if (spec == null) return;
        byte[] data = spec.serialize().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            sendToPlayer(player, new Config(file, data));
    }
    public interface Packet {}
    public record Codec<T>(BiConsumer<FriendlyByteBuf,T> writer, Function<FriendlyByteBuf,T> reader) {
        public static <T> Codec<T> of(BiConsumer<FriendlyByteBuf,T> writer, Function<FriendlyByteBuf,T> reader) { return new Codec<>(writer,reader); }
    }
    private record Sender<T>(ResourceLocation id, Codec<T> codec) {}
    private record ClientHandler<T>(ResourceLocation id, Codec<T> codec, Consumer<T> handler) {}
    private static volatile MinecraftServer server;
    public static void setServer(MinecraftServer value) { server = value; }
    public static MinecraftServer getServer() { return server; }
    private static final java.util.Map<Class<?>, Sender<?>> SENDERS = new java.util.HashMap<>();
    private static final java.util.List<ClientHandler<?>> CLIENT_HANDLERS = new java.util.ArrayList<>();
    private static ResourceLocation channel(Class<?> type) {
        return new ResourceLocation(Magicka.ID, type.getSimpleName().toLowerCase(java.util.Locale.ROOT));
    }
    private static synchronized <T extends Packet> void toClient(Class<T> type, Codec<T> codec, Consumer<T> handler) {
        ResourceLocation id = channel(type);
        SENDERS.put(type, new Sender<>(id, codec));
        CLIENT_HANDLERS.add(new ClientHandler<>(id, codec, handler));
    }
    private static synchronized <T extends Packet> void toServer(Class<T> type, Codec<T> codec, BiConsumer<T,ServerPlayer> handler) {
        ResourceLocation id = channel(type);
        SENDERS.put(type, new Sender<>(id, codec));
        ServerPlayNetworking.registerGlobalReceiver(id, (server, player, netHandler, buf, responseSender) -> {
            T packet = codec.reader().apply(buf);
            server.execute(() -> { if (player != null && player.isAlive()) handler.accept(packet, player); });
        });
    }
    @SuppressWarnings("unchecked")
    private static <T extends Packet> void send(ServerPlayer target, T packet) {
        Sender<T> sender = (Sender<T>) SENDERS.get(packet.getClass());
        if (sender == null) return;
        FriendlyByteBuf buf = PacketByteBufs.create();
        sender.codec.writer().accept(buf, packet);
        ServerPlayNetworking.send(target, sender.id(), buf);
    }
    public static void sendToPlayer(ServerPlayer player, Packet packet) { send(player, packet); }
    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, Packet packet) {
        for (ServerPlayer player : PlayerLookup.tracking(entity)) send(player, packet);
        if (entity instanceof ServerPlayer self) send(self, packet);
    }
    public static void sendToServer(Packet packet) {
        CLIENT_SEND.accept(packet);
    }
    @Environment(EnvType.CLIENT)
    private static void sendFromClient(Packet packet) {
        @SuppressWarnings("unchecked")
        Sender<Packet> sender = (Sender<Packet>) SENDERS.get(packet.getClass());
        if (sender == null) return;
        FriendlyByteBuf buf = PacketByteBufs.create();
        sender.codec.writer().accept(buf, packet);
        ClientPlayNetworking.send(sender.id(), buf);
    }
    private static final Consumer<Packet> CLIENT_SEND = packet -> {
        try {
            sendFromClient(packet);
        } catch (LinkageError | RuntimeException ignored) {}
    };
    public static final class ClientReceivers {
        @Environment(EnvType.CLIENT)
        @SuppressWarnings("unchecked")
        public static void register() {
            for (ClientHandler<?> raw : CLIENT_HANDLERS) {
                registerClient((ClientHandler) raw);
            }
        }
        @Environment(EnvType.CLIENT)
        private static <T extends Packet> void registerClient(ClientHandler<T> handler) {
            ClientPlayNetworking.registerGlobalReceiver(handler.id(), (client, netHandler, buf, responseSender) -> {
                T packet;
                try {
                    packet = handler.codec().reader().apply(buf);
                } catch (RuntimeException e) {
                    return;
                }
                client.execute(() -> handler.handler().accept(packet));
            });
        }
    }
    private MagicNetwork() {}
}

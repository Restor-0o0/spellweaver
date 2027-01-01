package com.restor.magicka;

import net.minecraft.util.Mth;
import com.google.gson.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class EffectGraph {
    private static final Set<String> TYPES = Set.of("deal_damage","heal","apply_status","remove_status","apply_force","set_wet","modify_temperature","add_charge",
            "spawn_projectile","spawn_zone","create_construction","destroy_blocks","mine_blocks","heave_blocks","chain_targets","delay","conditional","revive","grow_plants","brittle_terrain","drain_life","summon_undead","raise_dead",
            "apply_effect","polymorph","place_light","light_path","light_ring","place_glowstone","reveal","extinguish","thermal_shock","rebirth","ignite_ground","magma_ground","magma_crust","steam_cloud","convert_health_to_mana","conjure_item");
    public static void validate(JsonObject node, int depth) {
        String type = text(node,"type","");
        if (!TYPES.contains(type) || depth > 6) throw new IllegalArgumentException("Invalid effect graph node " + type);
        if (node.has("status")) MagicStatuses.Status.valueOf(text(node,"status","").toUpperCase(Locale.ROOT));
        if (type.equals("apply_effect") && net.minecraft.resources.ResourceLocation.tryParse(text(node,"effect","")) == null) throw new IllegalArgumentException("Invalid mob effect " + text(node,"effect",""));
        if (type.equals("conjure_item") && net.minecraft.resources.ResourceLocation.tryParse(text(node,"item","")) == null) throw new IllegalArgumentException("Invalid conjured item " + text(node,"item",""));
        for (var field : node.entrySet()) if (field.getValue().isJsonPrimitive() && field.getValue().getAsJsonPrimitive().isNumber()) {
            double value = field.getValue().getAsDouble();
            if (!Double.isFinite(value) || Math.abs(value) > 72000) throw new IllegalArgumentException("Invalid effect number " + field.getKey());
        }
        if (node.has("effects")) {
            if (node.getAsJsonArray("effects").size() > 64) throw new IllegalArgumentException("Effect graph too large");
            for (JsonElement child : node.getAsJsonArray("effects")) validate(child.getAsJsonObject(),depth+1);
        }
    }
    public static String text(JsonObject n, String key, String fallback) { return n.has(key) ? n.get(key).getAsString() : fallback; }
    public static double number(JsonObject n, String key, double fallback) { return n.has(key) ? n.get(key).getAsDouble() : fallback; }
    public static List<JsonObject> children(JsonObject node) { return node.has("effects") ? java.util.stream.StreamSupport.stream(node.getAsJsonArray("effects").spliterator(),false).map(JsonElement::getAsJsonObject).toList() : List.of(); }
    public static boolean canHarm(ServerPlayer caster, LivingEntity target) {
        if (caster == target) return true;
        if (target instanceof Player other && !caster.canHarmPlayer(other)) return false;
        return MagicConfig.FRIENDLY_FIRE.get() || (!(target instanceof Player) && !caster.isAlliedTo(target) && !target.isAlliedTo(caster));
    }
    public static boolean ally(ServerPlayer caster, LivingEntity target) {
        return target == caster || UndeadMinions.ownedBy(target, caster) || LegendMagic.charmedBy(target, caster) || target.isAlliedTo(caster) || caster.isAlliedTo(target) || target instanceof Player;
    }
    public static void entity(ServerPlayer caster, LivingEntity target, SpellDefinition spell, List<JsonObject> graph, Vec3 origin, boolean self) {
        if (!target.isAlive() || target.isSpectator()) return;
        boolean frozen = MagicStatuses.has(target,MagicStatuses.Status.FROZEN) || MagicStatuses.has(target,MagicStatuses.Status.BRITTLE);
        float damage = executeEntity(caster,target,spell,graph,origin,self,frozen);
        manaRegen(target,spell);
        if (damage > 0 && canHarm(caster,target)) {
            if (target instanceof Player && (target != caster || !self)) damage *= MagicConfig.PLAYER_DAMAGE.get().floatValue();
            if (target == caster && !self) damage *= MagicConfig.selfHarmScale();
            com.restor.magicka.enemy.MagicEnemies.hurt(target,target == caster ? net.minecraft.world.damagesource.DamageSource.MAGIC : net.minecraft.world.damagesource.DamageSource.indirectMagic(caster,caster),damage,caster,spell,frozen);
            if (!target.isAlive()) DeathFx.play(target,spell.formula());
            Conduction.puddle(caster,target,spell,graph,origin);
        }
    }
    private static void manaRegen(LivingEntity target, SpellDefinition spell) {
        int life = spell.formula().life();
        if (life > 0 && target instanceof ServerPlayer player && target.isAlive())
            MagicStatuses.apply(player, MagicStatuses.Status.MANA_REGENERATING, 140 + 40 * Math.min(3, life), Math.min(5, life));
    }
    private static final Set<String> STREAM_DAMAGE = Set.of("deal_damage","drain_life","heal");
    private static final Set<String> BENEFICIAL = Set.of("regenerating","mana_regenerating","stone_shell","slow_falling","haste");
    public static void stream(ServerPlayer caster, LivingEntity target, SpellDefinition spell, List<JsonObject> graph, Vec3 origin, double fraction, boolean periodic) {
        if (!target.isAlive() || target.isSpectator()) return;
        List<JsonObject> streamed = streamGraph(graph, fraction, periodic);
        if (streamed.isEmpty()) return;
        boolean frozen = MagicStatuses.has(target,MagicStatuses.Status.FROZEN) || MagicStatuses.has(target,MagicStatuses.Status.BRITTLE);
        float damage = executeEntity(caster,target,spell,streamed,origin,false,frozen);
        if (periodic) manaRegen(target,spell);
        if (damage > 0 && canHarm(caster,target)) {
            if (target instanceof Player) damage *= MagicConfig.PLAYER_DAMAGE.get().floatValue();
            if (target == caster) damage *= MagicConfig.selfHarmScale();
            Vec3 velocity = target.getDeltaMovement();
            boolean silent = target.isSilent(), marked = target.hurtMarked;
            target.invulnerableTime = 0;
            target.setSilent(true);
            try { com.restor.magicka.enemy.MagicEnemies.hurt(target,target == caster ? net.minecraft.world.damagesource.DamageSource.MAGIC : net.minecraft.world.damagesource.DamageSource.indirectMagic(caster,caster),damage,caster,spell,frozen); }
            finally { target.setSilent(silent); target.setDeltaMovement(velocity); target.hurtMarked = marked; }
            if (!target.isAlive()) DeathFx.play(target,spell.formula());
            if (periodic) Conduction.puddle(caster,target,spell,graph,origin);
        }
    }
    private static List<JsonObject> streamGraph(List<JsonObject> graph, double fraction, boolean periodic) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject node : graph) {
            String type = text(node,"type","");
            if (STREAM_DAMAGE.contains(type)) {
                JsonObject copy = node.deepCopy();
                copy.addProperty("amount", number(copy,"amount",1) * fraction);
                out.add(copy);
            } else if (type.equals("conditional")) {
                List<JsonObject> children = streamGraph(children(node), fraction, periodic);
                if (children.isEmpty()) continue;
                JsonObject copy = node.deepCopy();
                JsonArray array = new JsonArray();
                for (JsonObject child : children) array.add(child);
                copy.add("effects", array);
                out.add(copy);
            } else if (periodic) out.add(node);
        }
        return out;
    }
    private static float executeEntity(ServerPlayer caster, LivingEntity target, SpellDefinition spell, List<JsonObject> graph, Vec3 origin, boolean self, boolean frozen) {
        float damage = 0;
        for (JsonObject node : graph) {
            String type = text(node,"type",""); double amount = number(node,"amount",1);
            int ticks = (int)number(node,"duration_ticks",100), strength = (int)number(node,"strength",1);
            switch(type) {
                case "deal_damage" -> {
                    if (!canHarm(caster,target)) break;
                    String element = text(node,"element","arcane");
                    boolean wet = target.isInWaterOrBubble() || MagicStatuses.has(target,MagicStatuses.Status.WET);
                    double multiplier = element.equals("lightning") && wet ? 2 : element.equals("earth") && frozen ? 2 : element.equals("fire") && wet ? .5 : 1;
                    if (element.equals("death") && target.isInvertedHealAndHarm()) multiplier*=.1;
                    damage += (float)(amount*multiplier*MobResistances.multiplier(target,element));
                }
                case "heal" -> target.heal(MagicGear.heal(caster,target,(float)amount));
                case "drain_life" -> {
                    if (!canHarm(caster,target) || target == caster) break;
                    double scale=target.isInvertedHealAndHarm()?.1:1;
                    damage += (float)(amount*scale*MobResistances.multiplier(target,"death"));
                    caster.heal((float)(amount*scale*number(node,"fraction",.5)));
                }
                case "set_wet" -> MagicStatuses.apply(target,MagicStatuses.Status.WET,ticks,1);
                case "modify_temperature" -> { if (canHarm(caster,target) && !MagicGear.blocked(caster,target,type,amount)) MagicStatuses.temperature(target,amount); }
                case "add_charge" -> { if (canHarm(caster,target) && !MagicGear.blocked(caster,target,type,amount)) MagicStatuses.charge(target,amount); }
                case "apply_status" -> {
                    String status = text(node,"status","");
                    if (status.equals("withering") && target.isInvertedHealAndHarm()) break;
                    if (BENEFICIAL.contains(status) || canHarm(caster,target)) { MagicStatuses.apply(target,status,ticks,strength); MagicGear.status(caster,target,status); }
                }
                case "apply_effect" -> SupportMagic.effect(caster,target,text(node,"effect",""),ticks,strength);
                case "thermal_shock" -> {
                    if (!canHarm(caster,target)) break;
                    if (MagicStatuses.has(target,MagicStatuses.Status.BURNING) || MagicStatuses.has(target,MagicStatuses.Status.FROZEN)) {
                        MagicStatuses.remove(target,MagicStatuses.Status.BURNING); MagicStatuses.remove(target,MagicStatuses.Status.FROZEN);
                        damage += (float)amount;
                        if (target.level instanceof net.minecraft.server.level.ServerLevel level) EpicMagic.fx(level,net.minecraft.core.particles.ParticleTypes.EXPLOSION,target.getX(),target.getY()+target.getBbHeight()*.5,target.getZ(),1,0,0,0,0);
                    }
                    MagicStatuses.apply(target,MagicStatuses.Status.BRITTLE,ticks,1);
                }
                case "rebirth" -> { if (canHarm(caster,target) && !(target instanceof Player)) FusionRules.markRebirth(caster,target,ticks); }
                case "polymorph" -> PolymorphManager.apply(caster,target,text(node,"entity","minecraft:sheep"),ticks,node.has("allow_large_targets") && node.get("allow_large_targets").getAsBoolean());
                case "remove_status" -> MagicStatuses.remove(target,MagicStatuses.Status.valueOf(text(node,"status","").toUpperCase(Locale.ROOT)));
                case "apply_force" -> {
                    if (!canHarm(caster,target)) break;
                    Vec3 direction = target.position().subtract(origin).normalize();
                    if (direction.lengthSqr() < .001) direction = caster.getLookAngle();
                    double lift = number(node,"lift",0);
                    if (target instanceof Player && (target != caster || !self)) { amount *= MagicConfig.PLAYER_KNOCKBACK; lift = lift*MagicConfig.PLAYER_KNOCKBACK+.1; }
                    target.push(direction.x*amount,lift,direction.z*amount); target.hurtMarked = true;
                }
                case "conditional" -> {
                    boolean passes = switch(text(node,"condition","")) { case "wet" -> MagicStatuses.has(target,MagicStatuses.Status.WET); case "was_frozen","brittle" -> frozen; case "self" -> self;
                        case "low_health" -> target.getHealth() < target.getMaxHealth()*.2F; case "ally" -> ally(caster,target); case "undead" -> target.isInvertedHealAndHarm(); default -> false; };
                    if (passes) damage += executeEntity(caster,target,spell,children(node),origin,self,frozen);
                }
                case "delay" -> SpellRuntime.delay(caster,Mth.clamp((int)number(node,"ticks",20),1,1200), () -> {
                    if (target.isAlive() && target.level == caster.level) entity(caster,target,spell,children(node),origin,self);
                });
                default -> {} // World-only effects are dispatched once per impact, not once per victim.
            }
        }
        return damage;
    }
    public static void world(ServerPlayer caster, SpellDefinition spell, List<JsonObject> graph, Vec3 point, boolean self, boolean allowSpawn) {
        world(caster,spell,graph,point,self,allowSpawn,1.0);
    }
    public static void world(ServerPlayer caster, SpellDefinition spell, List<JsonObject> graph, Vec3 point, boolean self, boolean allowSpawn, double fraction) {
        FusionRules.world(caster,spell,point,self);
        if (fraction < 1.0) {
            for (JsonObject node : graph) if ("mine_blocks".equals(text(node,"type","")))
                MiningMagic.mineStream(caster,point,text(node,"mode","single"),(int)number(node,"budget",1),(int)number(node,"depth",1),number(node,"radius",0),(int)number(node,"tier",0),node.has("smelt") && node.get("smelt").getAsBoolean(),node.has("bulk_only") && node.get("bulk_only").getAsBoolean(),node.has("universal") && node.get("universal").getAsBoolean(),fraction);
            return;
        }
        for (JsonObject node : graph) switch(text(node,"type","")) {
            case "ignite_ground" -> WorldMagic.ignite(caster,point,number(node,"radius",2));
            case "modify_temperature" -> WorldMagic.temperature(caster,point,number(node,"amount",0),spell);
            case "set_wet" -> {
                SupportMagic.extinguish(caster,point,Mth.clamp(spell.number("radius",2),2,4));
                if (allowSpawn && spell.shape()!=SpellShape.BEAM && spell.shape()!=SpellShape.SPRAY) SpellRuntime.wetZone(caster,point,Math.min(2,spell.number("radius",1)),(int)number(node,"duration_ticks",160));
            }
            case "destroy_blocks" -> WorldMagic.destroy(caster,point,(int)number(node,"budget",1),number(node,"radius",1),spell.ultimate());
            case "mine_blocks" -> MiningMagic.mine(caster,point,text(node,"mode","single"),(int)number(node,"budget",1),(int)number(node,"depth",1),number(node,"radius",0),(int)number(node,"tier",0),node.has("smelt") && node.get("smelt").getAsBoolean(),node.has("bulk_only") && node.get("bulk_only").getAsBoolean(),node.has("universal") && node.get("universal").getAsBoolean());
            case "magma_ground" -> WorldMagic.magmaGround(caster,point,number(node,"radius",2),(int)number(node,"duration_ticks",120));
            case "magma_crust" -> WorldMagic.magmaCrust(caster,point,number(node,"radius",2));
            case "steam_cloud" -> WorldMagic.steamCloud(caster,point,number(node,"radius",2));
            case "heave_blocks" -> WorldMagic.heave(caster,point,(int)number(node,"budget",8),number(node,"radius",3),number(node,"lift",.6));
            case "brittle_terrain" -> WorldMagic.brittle(caster,point,number(node,"radius",2));
            case "grow_plants" -> WorldMagic.grow(caster,point,(int)number(node,"budget",1));
            case "convert_health_to_mana" -> { if (allowSpawn) SpellBalance.convertHealthToMana(caster); }
            case "conjure_item" -> { if (allowSpawn) SupportMagic.conjureItem(caster,text(node,"item",""),(int)number(node,"count",1)); }
            case "summon_undead" -> { if (allowSpawn) UndeadMinions.summon(caster,caster.position(),text(node,"entity","minecraft:zombie"),(int)number(node,"count",1)+(int)spell.number("summon_extra",0),(int)number(node,"duration_ticks",600),spell.number("summon_health",1)); }
            case "raise_dead" -> { if (allowSpawn) RevivalManager.raise(caster,caster.position(),number(node,"radius",spell.number("radius",6)),(int)number(node,"count",3)+(int)spell.number("summon_extra",0),(int)number(node,"duration_ticks",900),spell.number("summon_health",1)); }
            case "place_light" -> SupportMagic.light(caster,point,number(node,"offset_y",0));
            case "light_path" -> SupportMagic.path(caster,point,number(node,"spacing",6),(int)number(node,"count",8));
            case "light_ring" -> SupportMagic.ring(caster,point,number(node,"radius",5),(int)number(node,"count",6));
            case "place_glowstone" -> SupportMagic.glowstone(caster,point,number(node,"offset_y",0));
            case "reveal" -> SupportMagic.reveal(caster,point,number(node,"radius",24),(int)number(node,"duration_ticks",600));
            case "extinguish" -> SupportMagic.extinguish(caster,point,number(node,"radius",5));
            case "revive" -> RevivalManager.revive(caster,point,spell.number("radius",3),(float)number(node,"health_fraction",.3));
            case "create_construction" -> { if (allowSpawn) MagicConstructionManager.start(caster,spell,self,point); }
            case "spawn_zone" -> { if (allowSpawn) SpellRuntime.zone(caster,spell,point,(int)number(node,"duration_ticks",100),number(node,"radius",2),false,false); }
            case "spawn_projectile" -> { if (allowSpawn) SpellRuntime.projectile(caster,spell,point,caster.getLookAngle(),false); }
            case "chain_targets" -> SpellRuntime.chain(caster,spell,point,(int)number(node,"count",4),number(node,"range",4),(float)number(node,"amount",2));
            case "delay" -> { if (allowSpawn) SpellRuntime.delay(caster,(int)number(node,"ticks",20),() -> world(caster,spell,children(node),point,self,false)); }
            default -> {}
        }
    }
    private EffectGraph() {}
}

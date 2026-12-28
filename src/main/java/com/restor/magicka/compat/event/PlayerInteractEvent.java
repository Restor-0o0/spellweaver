package com.restor.magicka.compat.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class PlayerInteractEvent extends Event {
    private final Player entity;
    private final InteractionHand hand;
    private final ItemStack itemStack;
    private final Level level;
    private final BlockPos pos;
    private final Entity target;
    private InteractionResult cancellationResult = InteractionResult.PASS;

    public PlayerInteractEvent(
            Player entity,
            InteractionHand hand,
            ItemStack itemStack,
            Level level,
            BlockPos pos,
            Entity target) {
        this.entity = entity;
        this.hand = hand;
        this.itemStack = itemStack;
        this.level = level;
        this.pos = pos;
        this.target = target;
    }

    public Player getEntity() {
        return entity;
    }

    public InteractionHand getHand() {
        return hand;
    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    public Level getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public Entity getTarget() {
        return target;
    }

    public InteractionResult getCancellationResult() {
        return cancellationResult;
    }

    public void setCancellationResult(InteractionResult result) {
        this.cancellationResult = result;
    }

    public static class LeftClickBlock extends PlayerInteractEvent {
        public LeftClickBlock(Player entity, InteractionHand hand, BlockPos pos) {
            super(entity, hand, entity.getItemInHand(hand), entity.level(), pos, null);
        }
    }

    public static class RightClickBlock extends PlayerInteractEvent {
        public RightClickBlock(
                Player entity, InteractionHand hand, BlockPos pos, Direction face) {
            super(entity, hand, entity.getItemInHand(hand), entity.level(), pos, null);
        }
    }

    public static class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(Player entity, InteractionHand hand) {
            super(entity, hand, entity.getItemInHand(hand), entity.level(), null, null);
        }
    }

    public static class EntityInteract extends PlayerInteractEvent {
        public EntityInteract(Player entity, InteractionHand hand, Entity target) {
            super(entity, hand, entity.getItemInHand(hand), entity.level(), null, target);
        }
    }
}

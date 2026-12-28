package com.restor.magicka.compat.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import com.restor.magicka.compat.BlockSnapshot;

public class BlockEvent extends Event {
    public static class BreakEvent extends BlockEvent {
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;
        private final Player player;

        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player) {
            this.level = level;
            this.pos = pos;
            this.state = state;
            this.player = player;
        }

        public Level getLevel() {
            return level;
        }

        public BlockPos getPos() {
            return pos;
        }

        public BlockState getState() {
            return state;
        }

        public Player getPlayer() {
            return player;
        }
    }

    public static class EntityPlaceEvent extends BlockEvent {
        private final BlockSnapshot blockSnapshot;
        private final BlockState placedBlock;
        private final Entity entity;

        public EntityPlaceEvent(BlockSnapshot snapshot, BlockState placedAgainst, Entity entity) {
            this.blockSnapshot = snapshot;
            this.placedBlock = placedAgainst;
            this.entity = entity;
        }

        public BlockSnapshot getBlockSnapshot() {
            return blockSnapshot;
        }

        public BlockState getPlacedBlock() {
            return placedBlock;
        }

        public Entity getEntity() {
            return entity;
        }
    }
}

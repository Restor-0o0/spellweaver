package com.restor.magicka.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockSnapshot {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState state;

    private BlockSnapshot(ServerLevel level, BlockPos pos, BlockState state) {
        this.level = level;
        this.pos = pos;
        this.state = state;
    }

    public static BlockSnapshot create(
            ResourceKey<Level> dimension, ServerLevel level, BlockPos pos) {
        return new BlockSnapshot(level, pos.immutable(), level.getBlockState(pos));
    }

    public ServerLevel getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getState() {
        return state;
    }

    public void restore(boolean forced, boolean suppressBlockUpdates) {
        level.setBlock(pos, state, suppressBlockUpdates ? 2 : 3);
    }

    public void restore() {
        level.setBlock(pos, state, 3);
    }
}

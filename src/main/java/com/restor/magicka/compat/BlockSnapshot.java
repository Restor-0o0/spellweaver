package com.restor.magicka.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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

    public void restore(boolean replace, boolean force) {
        level.setBlock(pos, state, 3);
    }

    public void restore() {
        restore(true, false);
    }
}

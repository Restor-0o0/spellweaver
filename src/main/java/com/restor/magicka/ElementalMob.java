package com.restor.magicka;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** Shared synced element/action state for companion elementals and titans. */
public abstract class ElementalMob extends PathfinderMob implements ElementalBody {
    private static final EntityDataAccessor<Integer> ELEMENT =
            SynchedEntityData.defineId(ElementalMob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION =
            SynchedEntityData.defineId(ElementalMob.class, EntityDataSerializers.INT);
    protected ServerPlayer owner;
    private int actionStart, shown, previous;

    protected ElementalMob(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ELEMENT, 0).define(ACTION, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key)) {
            previous = shown;
            shown = entityData.get(ACTION);
            actionStart = tickCount;
        }
    }

    @Override
    public Element element() {
        return Element.values()[Math.floorMod(entityData.get(ELEMENT), Element.values().length)];
    }

    @Override
    public int action() {
        return entityData.get(ACTION);
    }

    @Override
    public int previousAction() {
        return previous;
    }

    @Override
    public float actionTime(float partial) {
        return tickCount - actionStart + partial;
    }

    public ServerPlayer owner() {
        return owner;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.magicka." + modelId());
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    protected void setElement(Element element) {
        entityData.set(ELEMENT, element.ordinal());
    }

    protected void act(int action) {
        entityData.set(ACTION, action);
    }
}

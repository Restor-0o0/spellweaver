package com.restor.magicka.compat.event;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class ItemTooltipEvent extends Event {
    private final ItemStack itemStack;
    private final List<Component> toolTip;
    private final Player entity;

    public ItemTooltipEvent(ItemStack itemStack, List<Component> toolTip, Player entity) {
        this.itemStack = itemStack;
        this.toolTip = toolTip;
        this.entity = entity;
    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    public List<Component> getToolTip() {
        return toolTip;
    }

    public Player getEntity() {
        return entity;
    }
}

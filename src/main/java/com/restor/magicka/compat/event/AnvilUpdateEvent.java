package com.restor.magicka.compat.event;

import net.minecraft.world.item.ItemStack;

public class AnvilUpdateEvent extends Event {
    private final ItemStack left;
    private final ItemStack right;
    private ItemStack output = ItemStack.EMPTY;
    private int cost;
    private int materialCost;

    public AnvilUpdateEvent(ItemStack left, ItemStack right) {
        this.left = left;
        this.right = right;
    }

    public ItemStack getLeft() {
        return left;
    }

    public ItemStack getRight() {
        return right;
    }

    public ItemStack getOutput() {
        return output;
    }

    public void setOutput(ItemStack output) {
        this.output = output;
    }

    public int getCost() {
        return cost;
    }

    public void setXpCost(int xpCost) {
        this.cost = xpCost;
    }

    public int getXpCost() {
        return cost;
    }

    public void setCost(int cost) {
        this.cost = cost;
    }

    public int getMaterialCost() {
        return materialCost;
    }

    public void setMaterialCost(int materialCost) {
        this.materialCost = materialCost;
    }
}

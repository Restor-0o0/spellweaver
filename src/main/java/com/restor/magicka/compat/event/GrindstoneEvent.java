package com.restor.magicka.compat.event;

import net.minecraft.world.item.ItemStack;

public class GrindstoneEvent extends Event {
    public static class OnPlaceItem extends GrindstoneEvent {
        private final ItemStack top;
        private final ItemStack bottom;
        private ItemStack output = ItemStack.EMPTY;
        private int xp;

        public OnPlaceItem(ItemStack top, ItemStack bottom) {
            this.top = top;
            this.bottom = bottom;
        }

        public ItemStack getTopItem() {
            return top;
        }

        public ItemStack getBottomItem() {
            return bottom;
        }

        public ItemStack getOutput() {
            return output;
        }

        public void setOutput(ItemStack output) {
            this.output = output;
        }

        public int getXp() {
            return xp;
        }

        public void setXp(int xp) {
            this.xp = xp;
        }
    }
}

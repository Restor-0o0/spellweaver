package com.restor.magicka.compat.event;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;

public class InputEvent extends Event {
    public static class Key extends InputEvent {
        private final KeyEvent keyEvent;
        private final int action;

        public Key(KeyEvent keyEvent, int action) {
            this.keyEvent = keyEvent;
            this.action = action;
        }

        public KeyEvent getKeyEvent() {
            return keyEvent;
        }

        public int getAction() {
            return action;
        }
    }

    public static class MouseButton extends InputEvent {
        private final MouseButtonInfo buttonInfo;
        private final int action;

        public MouseButton(MouseButtonInfo buttonInfo, int action) {
            this.buttonInfo = buttonInfo;
            this.action = action;
        }

        public MouseButtonInfo getMouseButtonInfo() {
            return buttonInfo;
        }

        public int getAction() {
            return action;
        }

        public static class Pre extends MouseButton {
            public Pre(MouseButtonInfo buttonInfo, int action) {
                super(buttonInfo, action);
            }
        }
    }

    public static class InteractionKeyMappingTriggered extends InputEvent {
        private final boolean attack;
        private final boolean useItem;
        private boolean swingHand = true;

        public InteractionKeyMappingTriggered(boolean attack, boolean useItem) {
            this.attack = attack;
            this.useItem = useItem;
        }

        public boolean isAttack() {
            return attack;
        }

        public boolean isUseItem() {
            return useItem;
        }

        public boolean shouldSwingHand() {
            return swingHand;
        }

        public void setSwingHand(boolean swingHand) {
            this.swingHand = swingHand;
        }
    }
}

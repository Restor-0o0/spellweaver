package com.restor.magicka.compat.event;

public class InputEvent extends Event {
    public static class Key extends InputEvent {
        private final int key;
        private final int scanCode;
        private final int action;

        public Key(int key, int scanCode, int action) {
            this.key = key;
            this.scanCode = scanCode;
            this.action = action;
        }

        public int getKey() {
            return key;
        }

        public int getScanCode() {
            return scanCode;
        }

        public int getAction() {
            return action;
        }
    }

    public static class MouseButton extends InputEvent {
        private final int button;
        private final int action;

        public MouseButton(int button, int action) {
            this.button = button;
            this.action = action;
        }

        public int getButton() {
            return button;
        }

        public int getAction() {
            return action;
        }

        public static class Pre extends MouseButton {
            public Pre(int button, int action) {
                super(button, action);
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

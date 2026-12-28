package com.restor.magicka.compat.event;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

public class ScreenEvent extends Event {
    private final Screen screen;

    public ScreenEvent(Screen screen) {
        this.screen = screen;
    }

    public Screen getScreen() {
        return screen;
    }

    public static class Init extends ScreenEvent {
        public Init(Screen screen) {
            super(screen);
        }

        public static class Post extends Init {
            public Post(Screen screen) {
                super(screen);
            }

            public List<? extends GuiEventListener> getListenersList() {
                return getScreen().children();
            }

            public void addListener(GuiEventListener listener) {
                com.restor.magicka.compat.client.ClientHooks.addScreenWidget(getScreen(), listener);
            }
        }
    }

    public static class Render extends ScreenEvent {
        public Render(Screen screen) {
            super(screen);
        }

        public static class Pre extends Render {
            public Pre(Screen screen) {
                super(screen);
            }
        }
    }
}

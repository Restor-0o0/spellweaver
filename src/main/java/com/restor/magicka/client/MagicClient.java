package com.restor.magicka.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.restor.magicka.CharmItem;
import com.restor.magicka.Element;
import com.restor.magicka.EquipmentStats;
import com.restor.magicka.Formula;
import com.restor.magicka.Magicka;
import com.restor.magicka.compat.event.*;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.client.ModifierKeyMapping;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import com.restor.magicka.compat.event.EntityRenderersEvent;
import com.restor.magicka.MagicNetwork;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import com.restor.magicka.compat.event.SubscribeEvent;
import com.restor.magicka.compat.event.ClientPlayerNetworkEvent;
import com.restor.magicka.compat.event.InputEvent;
import com.restor.magicka.compat.event.RegisterGuiLayersEvent;
import com.restor.magicka.compat.event.RegisterKeyMappingsEvent;
import com.restor.magicka.compat.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;

/** Client-side input, HUD, tooltips and spell visual hooks. */
public final class MagicClient implements ClientModInitializer {
    static {
        MagicNetwork.visualReceiver = SpellVisuals::receive;
        MagicNetwork.settingsReceiver =
                result -> {
                    if (Minecraft.getInstance().screen instanceof SpellSettingsScreen screen)
                        screen.accept(result);
                };
    }

    public static com.restor.magicka.SpellDefinition spell(
            com.restor.magicka.SpellFormula formula) {
        return com.restor.magicka.SpellScrolls.clientResolve(
                Minecraft.getInstance().player, formula);
    }

    public static com.restor.magicka.SpellDefinition spell(Formula formula) {
        var ordered = com.restor.magicka.RecipeRegistry.clientResolveOrdered(formula);
        if (ordered != null)
            return com.restor.magicka.SpellScrolls.clientResolve(
                    Minecraft.getInstance().player, ordered);
        return spell(formula.key());
    }

    @SubscribeEvent
    public static void charms(com.restor.magicka.compat.event.ItemTooltipEvent event) {
        CharmItem.describe(event.getItemStack(), event.getToolTip()::add);
        EquipmentStats.describe(event.getItemStack(), event.getToolTip());
    }

    @SubscribeEvent
    public static void visualsTick(com.restor.magicka.compat.event.ClientTickEvent.Post event) {
        SpellVisuals.tick();
        var player = Minecraft.getInstance().player;
        if (player != null
                && MagicNetwork.clientState.channeling()
                && !directedHeld
                && player.tickCount % 5 == 0) send(12);
        for (int i = 0; i < POTIONS.length; i++)
            if (potionHeld[i] >= 0
                    && potionHeld[i] < WHEEL_TICKS
                    && ++potionHeld[i] == WHEEL_TICKS) {
                if (playable()) PotionWheelScreen.open(i);
                else potionHeld[i] = -1;
            }
    }

    @SubscribeEvent
    public static void visuals(com.restor.magicka.compat.event.RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getStage()
                        != com.restor.magicka.compat.event.RenderLevelStageEvent.Stage
                                .AFTER_PARTICLES
                || mc.level == null) return;
        var pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        SpellVisuals.render(
                pose,
                mc.renderBuffers().bufferSource(),
                camera,
                event.getPartialTick().getGameTimeDeltaPartialTick(false));
        pose.popPose();
    }

    // Elements stay under the resting left hand: 1-4 above WASD, Q E R F around it.
    private static final int[] ELEMENT_KEYS = {
        GLFW.GLFW_KEY_1,
        GLFW.GLFW_KEY_2,
        GLFW.GLFW_KEY_3,
        GLFW.GLFW_KEY_4,
        GLFW.GLFW_KEY_Q,
        GLFW.GLFW_KEY_E,
        GLFW.GLFW_KEY_R,
        GLFW.GLFW_KEY_F
    };
    private static final KeyMapping[] ELEMENTS =
            Element.BASE.stream()
                    .map(
                            e ->
                                    key(
                                            e.name().toLowerCase(java.util.Locale.ROOT),
                                            InputConstants.Type.KEYSYM,
                                            ELEMENT_KEYS[e.ordinal()]))
                    .toArray(KeyMapping[]::new);
    private static final KeyMapping TOGGLE =
            key("toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G);
    private static final KeyMapping CLEAR =
            key("clear", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V);
    private static final KeyMapping DIRECTED =
            key("directed", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    private static final KeyMapping SELF =
            key("self", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    private static final KeyMapping AREA =
            new ModifierKeyMapping(
                    "key.magicka.area",
                    ModifierKeyMapping.Modifier.SHIFT,
                    InputConstants.Type.MOUSE,
                    GLFW.GLFW_MOUSE_BUTTON_RIGHT,
                    "key.categories.magicka");
    private static final KeyMapping IMBUE =
            new ModifierKeyMapping(
                    "key.magicka.imbue",
                    ModifierKeyMapping.Modifier.SHIFT,
                    InputConstants.Type.MOUSE,
                    GLFW.GLFW_MOUSE_BUTTON_LEFT,
                    "key.categories.magicka");
    private static final KeyMapping BOOK =
            key("spellbook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B);
    private static final KeyMapping SHAPE =
            key("shape", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K);
    private static final KeyMapping LOADOUT =
            key("loadout", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J);
    private static final KeyMapping HUD_LAYOUT =
            key("hud_layout", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H);
    private static final int[] QUICK_KEYS = {
        GLFW.GLFW_KEY_1,
        GLFW.GLFW_KEY_2,
        GLFW.GLFW_KEY_3,
        GLFW.GLFW_KEY_4,
        GLFW.GLFW_KEY_5,
        GLFW.GLFW_KEY_6,
        GLFW.GLFW_KEY_7,
        GLFW.GLFW_KEY_8,
        GLFW.GLFW_KEY_9,
        GLFW.GLFW_KEY_0,
        GLFW.GLFW_KEY_MINUS,
        GLFW.GLFW_KEY_EQUAL
    };
    private static final KeyMapping[] QUICK =
            java.util.stream.IntStream.range(0, QUICK_KEYS.length)
                    .mapToObj(
                            i ->
                                    new ModifierKeyMapping(
                                            "key.magicka.quick_" + (i + 1),
                                            ModifierKeyMapping.Modifier.ALT,
                                            InputConstants.Type.KEYSYM,
                                            QUICK_KEYS[i],
                                            "key.categories.magicka"))
                    .toArray(KeyMapping[]::new);
    private static final KeyMapping[] POTIONS = {
        key("potion_1", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z),
        key("potion_2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X)
    };
    private static final int WHEEL_TICKS = 6;
    private static final int[] potionHeld = {-1, -1};

    public static Component potionKey(int index) {
        return POTIONS[index].getTranslatedKeyMessage();
    }

    public static Component quickKey(int index) {
        return QUICK[index].getTranslatedKeyMessage();
    }

    public static Component elementKey(Element element) {
        return ELEMENTS[element.ordinal()].getTranslatedKeyMessage();
    }

    public static Component bookKey() {
        return BOOK.getTranslatedKeyMessage();
    }

    public static Component hudLayoutKey() {
        return HUD_LAYOUT.getTranslatedKeyMessage();
    }

    public static Component toggleKey() {
        return TOGGLE.getTranslatedKeyMessage();
    }

    public static boolean bookMatches(int key, int scan) {
        return BOOK.matches(key, scan);
    }

    public static boolean shapeMatches(int key, int scan) {
        return SHAPE.matches(key, scan);
    }

    public static Component loadoutKey() {
        return LOADOUT.getTranslatedKeyMessage();
    }

    public static void openSettings(net.minecraft.client.gui.screens.Screen parent) {
        Minecraft.getInstance().setScreen(new SpellSettingsScreen(parent));
    }

    private static net.minecraft.client.gui.components.AbstractWidget settingsAnchor,
            settingsButton;
    private static net.minecraft.client.gui.screens.Screen settingsScreen;
    private static SettingsButtonPlacement settingsPlacement = new SettingsButtonPlacement();

    private static boolean labelled(
            net.minecraft.client.gui.components.events.GuiEventListener listener, String key) {
        return listener instanceof net.minecraft.client.gui.components.Button button
                && button.getMessage().getContents()
                        instanceof net.minecraft.network.chat.contents.TranslatableContents text
                && text.getKey().equals(key);
    }

    @SubscribeEvent(priority = com.restor.magicka.compat.event.EventPriority.LOWEST)
    public static void settingsButton(
            com.restor.magicka.compat.event.ScreenEvent.Init.Post event) {
        settingsAnchor = settingsButton = null;
        settingsScreen = null;
        settingsPlacement = new SettingsButtonPlacement();
        String key =
                event.getScreen() instanceof net.minecraft.client.gui.screens.PauseScreen
                        ? "menu.options"
                        : event.getScreen()
                                        instanceof
                                        net.minecraft.client.gui.screens.options.OptionsScreen
                                ? "gui.done"
                                : null;
        if (key == null || Minecraft.getInstance().level == null) return;
        var anchor =
                event.getListenersList().stream()
                        .filter(l -> labelled(l, key))
                        .map(l -> (net.minecraft.client.gui.components.AbstractWidget) l)
                        .findFirst()
                        .orElse(null);
        if (anchor == null) return;
        Component title = Component.translatable("magicka.configuration.title");
        var button =
                net.minecraft.client.gui.components.SpriteIconButton.builder(
                                title, b -> openSettings(event.getScreen()), true)
                        .sprite(
                                ResourceLocation.fromNamespaceAndPath(Magicka.ID, "settings"),
                                16,
                                16)
                        .size(20, 20)
                        .build();
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(title));
        settingsScreen = event.getScreen();
        settingsAnchor = anchor;
        settingsButton = button;
        place(event.getScreen());
        event.addListener(button);
    }

    @SubscribeEvent(priority = com.restor.magicka.compat.event.EventPriority.LOWEST)
    public static void settingsButtonFollow(
            com.restor.magicka.compat.event.ScreenEvent.Render.Pre event) {
        place(event.getScreen());
    }

    private static SettingsButtonPlacement.Rect widgetBounds(
            net.minecraft.client.gui.components.AbstractWidget widget) {
        return new SettingsButtonPlacement.Rect(
                widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
    }

    private static void settingsObstacles(
            net.minecraft.client.gui.components.events.GuiEventListener listener,
            java.util.List<SettingsButtonPlacement.Rect> obstacles,
            java.util.Set<net.minecraft.client.gui.components.events.GuiEventListener> seen) {
        if (listener == settingsButton || !seen.add(listener)) return;
        if (listener instanceof net.minecraft.client.gui.components.AbstractWidget widget) {
            if (widget.visible) {
                var rect = widgetBounds(widget);
                if (rect.width() > 0
                        && rect.height() > 0
                        && rect.x() < settingsScreen.width
                        && rect.y() < settingsScreen.height
                        && rect.x() + rect.width() > 0
                        && rect.y() + rect.height() > 0) obstacles.add(rect);
            }
            return;
        }
        if (listener
                instanceof
                net.minecraft.client.gui.components.events.ContainerEventHandler container)
            for (var child : container.children()) settingsObstacles(child, obstacles, seen);
    }

    private static void place(net.minecraft.client.gui.screens.Screen screen) {
        if (screen != settingsScreen || settingsAnchor == null || settingsButton == null) return;
        if (!settingsAnchor.visible) {
            settingsButton.visible = false;
            return;
        }
        var obstacles = new java.util.ArrayList<SettingsButtonPlacement.Rect>();
        var seen =
                java.util.Collections.newSetFromMap(
                        new java.util.IdentityHashMap<
                                net.minecraft.client.gui.components.events.GuiEventListener,
                                Boolean>());
        for (var child : screen.children()) settingsObstacles(child, obstacles, seen);
        var point =
                settingsPlacement.place(
                        screen.width, screen.height, widgetBounds(settingsAnchor), obstacles);
        settingsButton.visible = point != null;
        if (point != null) settingsButton.setPosition(point.x(), point.y());
    }

    public static void openLoadout() {
        PacketDistributor.sendToServer(new MagicNetwork.Input(14));
    }

    public static Component castHint(String intent) {
        return Component.translatable(
                        intent.equals("self") ? "intent.magicka.self" : "intent.magicka.directed")
                .append(": ")
                .append(
                        intent.equals("self")
                                ? SELF.getTranslatedKeyMessage()
                                : DIRECTED.getTranslatedKeyMessage());
    }

    private static boolean modifierActive(KeyMapping key) {
        return !(key instanceof ModifierKeyMapping mapped) || mapped.modifierActive();
    }

    private static KeyMapping key(String id, InputConstants.Type type, int code) {
        return new ModifierKeyMapping(
                "key.magicka." + id,
                ModifierKeyMapping.Modifier.NONE,
                type,
                code,
                "key.categories.magicka");
    }

    private static boolean playable() {
        var mc = Minecraft.getInstance();
        return mc.player != null
                && mc.level != null
                && mc.screen == null
                && !mc.player.isSpectator();
    }

    private static boolean hudBookContext() {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.level != null && mc.screen instanceof GrimoireScreen;
    }

    public static void openHudLayout() {
        var mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.setScreen(new HudLayoutScreen());
    }

    private static boolean dispatch(java.util.function.Predicate<KeyMapping> matches) {
        if (matches.test(HUD_LAYOUT) && hudBookContext()) {
            openHudLayout();
            return true;
        }
        if (!playable()) return false;
        for (int i = 0; i < Math.min(QUICK.length, MagicHudLayout.quickCount()); i++)
            if (matches.test(QUICK[i])
                    && modifierActive(QUICK[i])) {
                int formula = BookPreferences.get().slot(i);
                if (formula != 0)
                    PacketDistributor.sendToServer(new MagicNetwork.QuickFill(formula));
                else
                    Minecraft.getInstance()
                            .player
                            .displayClientMessage(
                                    Component.translatable("hud.magicka.quick_empty", i + 1), true);
                return true;
            }
        if (matches.test(BOOK)) {
            Minecraft.getInstance().setScreen(book());
            return true;
        }
        if (matches.test(SHAPE)) {
            Minecraft.getInstance().setScreen(new ShapeEditorScreen());
            return true;
        }
        if (matches.test(LOADOUT)) {
            send(14);
            return true;
        }
        if (matches.test(HUD_LAYOUT)) {
            openHudLayout();
            return true;
        }
        for (int i = 0; i < POTIONS.length; i++)
            if (matches.test(POTIONS[i])) {
                if (potionHeld[i] < 0) potionHeld[i] = 0;
                return true;
            }
        if (matches.test(SELF)
                && Minecraft.getInstance()
                        .player
                        .getMainHandItem()
                        .is(com.restor.magicka.MagicItems.SPELLBOOK.get())) {
            Minecraft.getInstance().setScreen(book());
            return true;
        }
        var state = MagicNetwork.clientState;
        if (matches.test(TOGGLE)) {
            if (state.remaining() == 0) {
                send(7);
                MagicNetwork.clientState =
                        new MagicNetwork.State(
                                !state.enabled(),
                                state.formula(),
                                0,
                                0,
                                0,
                                state.budget(),
                                state.instant(),
                                false);
            }
            return true;
        }
        if (!state.enabled()) return false;
        for (int i = 0; i < ELEMENTS.length; i++)
            if (matches.test(ELEMENTS[i])) {
                send(elementAction(Element.BASE.get(i)));
                return true;
            }
        if (matches.test(CLEAR)) {
            send(8);
            return true;
        }
        if (matches.test(AREA) && modifierActive(AREA)) {
            send(15);
            return true;
        }
        if (matches.test(IMBUE) && modifierActive(IMBUE)) {
            send(16);
            return true;
        }
        if (matches.test(DIRECTED)) {
            directedHeld = true;
            send(9);
            return true;
        }
        if (matches.test(SELF)) {
            send(10);
            return true;
        }
        return false;
    }

    public static net.minecraft.client.gui.screens.Screen book() {
        return new GrimoireScreen();
    }

    public static int elementAction(Element element) {
        return element == Element.DEATH ? 13 : element.ordinal();
    }

    private static void send(int action) {
        PacketDistributor.sendToServer(new MagicNetwork.Input(action));
    }

    @SubscribeEvent
    public static void movement(
            com.restor.magicka.compat.event.MovementInputUpdateEvent event) {
        int mask = MagicNetwork.clientStatuses.getOrDefault(event.getEntity().getId(), 0);
        int frozen =
                (1 << com.restor.magicka.MagicStatuses.Status.FROZEN.ordinal())
                        | (1 << com.restor.magicka.MagicStatuses.Status.STUNNED.ordinal())
                        | (1 << com.restor.magicka.MagicStatuses.Status.ROOTED.ordinal());
        if ((mask & frozen) != 0) {
            var input = event.getInput();
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.jumping = false;
        }
    }

    @SubscribeEvent
    public static void useBook(
            com.restor.magicka.compat.event.PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide
                && event.getItemStack().is(com.restor.magicka.MagicItems.SPELLBOOK.get())) {
            Minecraft.getInstance().setScreen(book());
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    /**
     * Drops the vanilla action bound to the same key, so an element key cannot also open the
     * inventory.
     */
    private static void suppressVanilla(int keyCode, int scanCode) {
        for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
            if ("key.categories.magicka".equals(key.getCategory())
                    || !key.matches(keyCode, scanCode)) continue;
            while (key.consumeClick()) {}
            key.setDown(false);
        }
    }

    private static boolean directedHeld;

    private static void release(java.util.function.Predicate<KeyMapping> matches) {
        for (int i = 0; i < POTIONS.length; i++)
            if (matches.test(POTIONS[i]) && potionHeld[i] >= 0) {
                boolean wheel = potionHeld[i] >= WHEEL_TICKS;
                potionHeld[i] = -1;
                if (!wheel) PacketDistributor.sendToServer(new MagicNetwork.BeltAction(i, -1));
                else if (Minecraft.getInstance().screen instanceof PotionWheelScreen screen
                        && screen.button == i) screen.confirm();
            }
        if (!matches.test(DIRECTED)) return;
        directedHeld = false;
        if (MagicNetwork.clientState.channeling()) send(12);
    }

    @SubscribeEvent(priority = com.restor.magicka.compat.event.EventPriority.HIGHEST)
    public static void keyboard(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_RELEASE) {
            release(key -> key.matches(event.getKey(), event.getScanCode()));
            return;
        }
        if (!playable() && !hudBookContext()) return;
        boolean handled =
                event.getAction() == GLFW.GLFW_PRESS
                        && dispatch(key -> key.matches(event.getKey(), event.getScanCode()));
        boolean repeatedElement =
                MagicNetwork.clientState.enabled()
                        && java.util.Arrays.stream(ELEMENTS)
                                .anyMatch(key -> key.matches(event.getKey(), event.getScanCode()));
        repeatedElement |=
                java.util.Arrays.stream(QUICK)
                        .anyMatch(
                                key ->
                                        key.matches(event.getKey(), event.getScanCode())
                                                && modifierActive(key));
        if (handled || repeatedElement) suppressVanilla(event.getKey(), event.getScanCode());
    }

    @SubscribeEvent(priority = com.restor.magicka.compat.event.EventPriority.HIGHEST)
    public static void mouse(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_RELEASE)
            release(key -> key.matchesMouse(event.getButton()));
        if (event.getAction() == GLFW.GLFW_PRESS
                && dispatch(key -> key.matchesMouse(event.getButton()))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (playable()
                && MagicNetwork.clientState.enabled()
                && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        MagicNetwork.clearClient();
        java.util.Arrays.fill(potionHeld, -1);
        SpellVisuals.clear();
        PolymorphVisuals.clear();
    }

    @SubscribeEvent
    public static void preview(com.restor.magicka.compat.event.RenderLevelStageEvent event) {
        if (event.getStage()
                        != com.restor.magicka.compat.event.RenderLevelStageEvent.Stage
                                .AFTER_TRANSLUCENT_BLOCKS
                || !playable()) return;
        var state = MagicNetwork.clientState;
        if (!state.enabled()
                || state.remaining() > 0
                || state.formula() == 0
                || !spell(Formula.unpack(state.formula())).shape().construction()) return;
        var mc = Minecraft.getInstance();
        if (!com.restor.magicka.MagicConfig.CONSTRUCTION.get()) return;
        Formula formula = Formula.unpack(state.formula());
        var recipe = spell(formula);
        var path =
                new com.restor.magicka.MagicConstructionManager.Plan(
                        mc.player,
                        recipe,
                        false,
                        com.restor.magicka.SpellRuntime.origin(
                                mc.player, recipe.origin(), recipe.formula().size()));
        var camera = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);
        var buffers = mc.renderBuffers().bufferSource();
        boolean stencil =
                com.restor.magicka.SpellDefinition.string(recipe.construction(), "template", "")
                        .equals("custom");
        int shown =
                stencil && path.template != null
                        ? path.template.size()
                        : Math.min(3, state.budget());
        for (int i = 0; i < shown; i++) {
            var pos = path.next(mc.player, i);
            if (pos == null) break;
            boolean free = mc.level.getBlockState(pos).isAir();
            net.minecraft.client.renderer.LevelRenderer.renderLineBox(
                    stack,
                    buffers.getBuffer(net.minecraft.client.renderer.RenderType.lines()),
                    new net.minecraft.world.phys.AABB(pos).inflate(0.002),
                    free ? 0.5F : 1F,
                    free ? 0.9F : 0.3F,
                    0.95F,
                    0.7F);
        }
        stack.popPose();
        buffers.endBatch(net.minecraft.client.renderer.RenderType.lines());
    }

    @Override
    public void onInitializeClient() {
        BeamRenderType.init();
        NeoForge.EVENT_BUS.registerClass(MagicClient.class);
        NeoForge.EVENT_BUS.registerClass(PolymorphVisuals.class);
        MagicNetwork.ClientReceivers.register();
        ItemTooltipCallback.EVENT.register(
                (stack, context, tooltipType, lines) ->
                        NeoForge.EVENT_BUS.post(
                                new ItemTooltipEvent(
                                        stack, lines, Minecraft.getInstance().player)));
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    if (client.player != null)
                        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(client.player));
                    NeoForge.EVENT_BUS.post(new ClientTickEvent.Post());
                    if (client.player != null)
                        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(client.player));
                });
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) ->
                        NeoForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.LoggingOut()));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(
                context ->
                        NeoForge.EVENT_BUS.post(
                                new RenderLevelStageEvent(
                                        RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS,
                                        context.matrixStack(),
                                        context.camera(),
                                        context.tickCounter())));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(
                context ->
                        NeoForge.EVENT_BUS.post(
                                new RenderLevelStageEvent(
                                        RenderLevelStageEvent.Stage.AFTER_PARTICLES,
                                        context.matrixStack(),
                                        context.camera(),
                                        context.tickCounter())));
        ScreenEvents.AFTER_INIT.register(
                (client, screen, width, height) -> {
                    NeoForge.EVENT_BUS.post(new ScreenEvent.Init.Post(screen));
                    ScreenEvents.beforeRender(screen)
                            .register(
                                    (s, graphics, mouseX, mouseY, tickDelta) ->
                                            NeoForge.EVENT_BUS.post(
                                                    new ScreenEvent.Render.Pre(s)));
                });
        Registration.keys(new RegisterKeyMappingsEvent());
        Registration.screens(new RegisterMenuScreensEvent());
        Registration.layers(new RegisterGuiLayersEvent());
        com.restor.magicka.client.enemy.EnemyClient.layers(
                new EntityRenderersEvent.RegisterLayerDefinitions());
        com.restor.magicka.client.enemy.EnemyClient.renderers(
                new EntityRenderersEvent.RegisterRenderers());
    }

    public static final class Registration {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            for (KeyMapping key : ELEMENTS) event.register(key);
            for (KeyMapping key : QUICK) event.register(key);
            for (KeyMapping key :
                    new KeyMapping[] {
                        TOGGLE, CLEAR, DIRECTED, SELF, AREA, IMBUE, BOOK, SHAPE, LOADOUT, HUD_LAYOUT
                    }) event.register(key);
            for (KeyMapping key : POTIONS) event.register(key);
        }

        @SubscribeEvent
        public static void screens(
                com.restor.magicka.compat.event.RegisterMenuScreensEvent event) {
            event.register(com.restor.magicka.GearMenu.TYPE.get(), GearScreen::new);
        }

        @SubscribeEvent
        public static void layers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(
                    ResourceLocation.fromNamespaceAndPath(Magicka.ID, "casting"),
                    (graphics, timer) -> MagicHud.render(graphics));
        }
    }

    public MagicClient() {}
}

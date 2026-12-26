package com.restor.magicka.client;

import com.restor.magicka.GearItem;
import com.restor.magicka.GearMenu;
import com.restor.magicka.MagicGear;
import com.restor.magicka.MagicStats;
import com.restor.magicka.PotionBelt;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.*;

/** Loadout and potion belt screen. */
public final class GearScreen extends AbstractContainerScreen<GearMenu> {
    private static final String[] ROW_LABELS = {"equipment", "rings", "trinkets"};
    private static final int[] ROW_Y = {21, 53, 85};
    public static final int[] BUTTON_COLORS = {0xFF7FD0FF, 0xFFFFB86B};

    public GearScreen(GearMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 214;
        imageHeight = 248;
        titleLabelX = 10;
        titleLabelY = 7;
        inventoryLabelX = 26;
        inventoryLabelY = GearMenu.INVENTORY_Y - 10;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        MagicUi.panel(g, leftPos, topPos, imageWidth, imageHeight);
        MagicUi.panel(g, leftPos + 18, topPos + 16, 104, 102);
        MagicUi.panel(g, leftPos + 126, topPos + 16, 80, 102);
        for (int row = 0; row < ROW_LABELS.length; row++)
            UiText.line(
                    g,
                    Component.translatable("screen.magicka.row." + ROW_LABELS[row]),
                    leftPos + 25,
                    topPos + ROW_Y[row],
                    90,
                    8,
                    .75f,
                    false,
                    MagicUi.GOLD);
        for (MagicGear.Slot slot : MagicGear.Slot.values()) {
            int[] position = GearMenu.POSITIONS[slot.ordinal()];
            socket(
                    g,
                    leftPos + position[0] - 1,
                    topPos + position[1] - 1,
                    menu.slots.get(slot.ordinal()).hasItem());
        }
        belt(g);
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                socket(
                        g,
                        leftPos + 25 + column * 18,
                        topPos + GearMenu.INVENTORY_Y - 1 + row * 18,
                        false);
        for (int column = 0; column < 9; column++)
            socket(g, leftPos + 25 + column * 18, topPos + GearMenu.INVENTORY_Y + 57, false);
        summary(g);
    }

    private void belt(GuiGraphics g) {
        MagicUi.panel(g, leftPos + 18, topPos + 121, 188, 28);
        for (int i = 0; i < MagicGear.BELT; i++) {
            int x = leftPos + GearMenu.BELT_X - 1 + i * 18, y = topPos + GearMenu.BELT_Y - 1;
            socket(g, x, y, menu.slots.get(MagicGear.SLOTS + i).hasItem());
            for (int button = 0; button < PotionBelt.BUTTONS; button++)
                if (PotionBelt.clientSelected(button) == i)
                    g.fill(
                            x + 1 + button * 9,
                            y + 16,
                            x + 8 + button * 9,
                            y + 17,
                            BUTTON_COLORS[button]);
        }
        int x = leftPos + GearMenu.BELT_X + MagicGear.BELT * 18 + 4;
        UiText.line(
                g,
                Component.translatable("screen.magicka.row.belt"),
                x,
                topPos + 125,
                Math.max(0, leftPos + imageWidth - 12 - x),
                9,
                .75f,
                true,
                MagicUi.GOLD);
        for (int button = 0; button < PotionBelt.BUTTONS; button++)
            UiText.line(
                    g,
                    MagicClient.potionKey(button),
                    x + button * 30,
                    topPos + 136,
                    26,
                    9,
                    .75f,
                    true,
                    BUTTON_COLORS[button]);
    }

    private static void socket(GuiGraphics g, int x, int y, boolean filled) {
        g.fill(x, y, x + 18, y + 18, 0xFF0E1119);
        g.renderOutline(x, y, 18, 18, filled ? MagicUi.GOLD : 0xFF423E4C);
    }

    private void summary(GuiGraphics g) {
        int[] deltas = new int[MagicStats.COUNT];
        Set<MagicGear.Trait> traits = EnumSet.noneOf(MagicGear.Trait.class);
        int replaced = 0;
        for (int index = 0; index < MagicGear.SLOTS; index++) {
            if (!(menu.slots.get(index).getItem().getItem() instanceof GearItem gear)) continue;
            gear.stats().forEach((stat, delta) -> deltas[stat.ordinal()] += delta);
            traits.addAll(gear.traits());
            replaced += gear.patches().size();
        }
        int x = leftPos + 132, y = topPos + 22;
        UiText.line(
                g,
                Component.translatable("screen.magicka.summary"),
                x,
                y,
                68,
                10,
                1,
                true,
                MagicUi.GOLD);
        y += 11;
        List<String> roles = roles(deltas, traits);
        if (roles.isEmpty()) {
            UiText.line(
                    g,
                    Component.translatable("screen.magicka.role.none"),
                    x,
                    y,
                    68,
                    8,
                    .75f,
                    false,
                    MagicUi.MUTED);
            y += 8;
        } else
            for (String role : roles) {
                UiText.line(
                        g,
                        Component.translatable("screen.magicka.role." + role),
                        x,
                        y,
                        68,
                        8,
                        .75f,
                        false,
                        0xFF8FD4A8);
                y += 8;
            }
        y += 4;
        for (MagicStats.Stat stat : MagicStats.Stat.values()) {
            if (deltas[stat.ordinal()] == 0 || y > topPos + 104) continue;
            int delta = deltas[stat.ordinal()];
            UiText.line(
                    g,
                    Component.literal((delta > 0 ? "+" : "") + delta + "% ")
                            .append(Component.translatable("book.magicka.stat." + stat.key())),
                    x,
                    y,
                    68,
                    8,
                    .75f,
                    false,
                    delta > 0 ? 0xFF9AD68F : 0xFFD68F8F);
            y += 8;
        }
        if (replaced > 0 && y <= topPos + 104)
            UiText.line(
                    g,
                    Component.translatable("screen.magicka.replaced", replaced),
                    x,
                    y,
                    68,
                    8,
                    .75f,
                    false,
                    0xFFC79ADB);
    }

    private static List<String> roles(int[] deltas, Set<MagicGear.Trait> traits) {
        List<String> roles = new ArrayList<>();
        if (deltas[MagicStats.Stat.HEALING.ordinal()] + deltas[MagicStats.Stat.LIFE.ordinal()]
                >= 30) roles.add("heal");
        if (deltas[MagicStats.Stat.SUMMONS.ordinal()] >= 30) roles.add("summon");
        if (deltas[MagicStats.Stat.CONSTRUCTION.ordinal()] >= 30) roles.add("build");
        if (deltas[MagicStats.Stat.EARTH.ordinal()] >= 30
                || traits.contains(MagicGear.Trait.STONEHEART)) roles.add("tank");
        if (deltas[MagicStats.Stat.LIGHTNING.ordinal()] + deltas[MagicStats.Stat.CHAINS.ordinal()]
                >= 30) roles.add("storm");
        if (deltas[MagicStats.Stat.COLD.ordinal()] >= 30) roles.add("frost");
        if (deltas[MagicStats.Stat.FIRE.ordinal()] >= 30) roles.add("pyro");
        if (traits.contains(MagicGear.Trait.GLASS_HEART)
                || traits.contains(MagicGear.Trait.CHAOS_LENS)
                || traits.contains(MagicGear.Trait.BLOOD_FOCUS)
                || traits.contains(MagicGear.Trait.FIRE_FRAIL)) roles.add("risk");
        return roles;
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int x, int y) {
        Slot slot = hoveredSlot;
        if (slot instanceof GearMenu.GearSlot gear && !slot.hasItem())
            g.renderTooltip(
                    font, Component.translatable("screen.magicka.slot." + gear.gear.key()), x, y);
        else if (slot instanceof GearMenu.BeltSlot && !slot.hasItem())
            g.renderTooltip(font, Component.translatable("screen.magicka.slot.belt"), x, y);
        else super.renderTooltip(g, x, y);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g, mouseX, mouseY, partial);
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        UiText.line(
                g, title, titleLabelX, titleLabelY - 1, imageWidth - 20, 10, 1, true, MagicUi.GOLD);
        UiText.line(
                g,
                playerInventoryTitle,
                inventoryLabelX,
                inventoryLabelY,
                imageWidth - inventoryLabelX - 12,
                9,
                1,
                false,
                MagicUi.MUTED);
    }
}

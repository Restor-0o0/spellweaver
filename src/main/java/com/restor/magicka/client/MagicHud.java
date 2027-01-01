package com.restor.magicka.client;

import com.restor.magicka.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Compact corner HUD; the crosshair, vanilla health and hotbar retain their own space. */
/** In-game casting HUD and status overlays. */
public final class MagicHud {
    private record Rune(Element element, int composite, int sourceEnd) {}

    private static void socket(GuiGraphics g, Element element, int x, int y, boolean lit) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(.7f, .7f, 1);
        MagicUi.socket(g, element, 0, 0, lit);
        g.pose().popPose();
    }

    private static void socket(GuiGraphics g, Rune rune, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(.7f, .7f, 1);
        if (rune == null) MagicUi.socket(g, null, 0, 0, true);
        else if (rune.composite >= 0) MagicUi.compositeSocket(g, rune.composite, 0, 0);
        else MagicUi.socket(g, rune.element, 0, 0, true);
        g.pose().popPose();
    }

    private static java.util.List<Rune> resolve(Formula formula) {
        var runes = new java.util.ArrayList<Rune>();
        for (int source = 0; source < formula.size(); source++) {
            Element element = formula.elements().get(source);
            int found = -1, composite = -1;
            for (int i = runes.size() - 1; i >= 0; i--) {
                if (runes.get(i).composite >= 0) continue;
                int match = MagicUi.composite(element, runes.get(i).element);
                if (match >= 0) {
                    found = i;
                    composite = match;
                    break;
                }
            }
            if (found >= 0) runes.set(found, new Rune(null, composite, source + 1));
            else runes.add(new Rune(element, -1, source + 1));
        }
        return java.util.List.copyOf(runes);
    }

    private static void keyBadge(GuiGraphics g, Component key, int x, int y) {
        String label = key.getString().replace(" ", "");
        int width = Math.min(14, (int) Math.ceil(Minecraft.getInstance().font.width(label) * .75f));
        g.pose().pushPose();
        g.pose().translate(0, 0, 5);
        g.fill(x, y, x + width + 2, y + 7, 0xE80B0D14);
        UiText.line(
                g, Component.literal(label), x + 1, y + .5f, width, 6, .75f, true, MagicUi.GOLD);
        g.pose().popPose();
    }

    private static void countBadge(GuiGraphics g, int count, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 5);
        g.fill(x - 6, y - 7, x, y, 0xE80B0D14);
        UiText.line(g, Component.literal("" + count), x - 6, y - 7, 6, 7, .75f, true, 0xFFFFFFFF);
        g.pose().popPose();
    }

    private static void quickKeyBadge(GuiGraphics g, int slot) {
        String label = MagicClient.quickKey(slot).getString().replace(" ", "");
        UiText.line(g, Component.literal(label), 2, .5f, 20, 6.5f, .75f, true, MagicUi.GOLD);
    }

    private static ElementalTitan titan() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        for (var entity : mc.level.entitiesForRendering())
            if (entity instanceof ElementalTitan titan
                    && titan.isAlive()
                    && !titan.sinking()
                    && titan.ownedBy(mc.player)) return titan;
        return null;
    }

    private static void manaBar(GuiGraphics g,int x,int y,float mana,float max){
        if(MagicHudLayout.verticalMana()){
            int barX=x+(MagicHudLayout.manaPanelWidth()-4)/2,barY=y+4,barWidth=4,barHeight=MagicHudLayout.manaPanelHeight()-8;
            g.fill(barX,barY,barX+barWidth,barY+barHeight,0xFF2A2536);
            int filled=Math.round(barHeight*Math.clamp(mana/Math.max(1f,max),0f,1f));
            if(filled>0)g.fill(barX,barY+barHeight-filled,barX+barWidth,barY+barHeight,0xFF64B5F6);
            g.renderOutline(barX,barY,barWidth,barHeight,0xFF423E4C);
            return;
        }
        if(MagicHudLayout.textHints(MagicHudLayout.Widget.MANA))UiText.line(g,Component.translatable("balance.magicka.mana",(int)Math.floor(mana),(int)Math.floor(max)),x+4,y+2,MagicHudLayout.manaPanelWidth()-8,9,.75f,false,0xFFB8D8FF);
        int barX=x+4,barY=y+13,barWidth=MagicHudLayout.manaPanelWidth()-8,barHeight=4;
        g.fill(barX,barY,barX+barWidth,barY+barHeight,0xFF2A2536);
        int filled=Math.round(barWidth*Math.clamp(mana/Math.max(1f,max),0f,1f));
        if(filled>0)g.fill(barX,barY,barX+filled,barY+barHeight,0xFF64B5F6);
        g.renderOutline(barX,barY,barWidth,barHeight,0xFF423E4C);
    }

    public static void render(GuiGraphics g, MagicNetwork.State state, int vanillaHeight) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator() || mc.screen != null)
            return;
        renderLayoutPreview(g, state, vanillaHeight);
    }

    public static void renderLayoutPreview(
            GuiGraphics g, MagicNetwork.State state, int vanillaHeight) {
        int w = g.guiWidth(), h = g.guiHeight();
        Formula prepared = Formula.unpack(state.formula());
        boolean editor = Minecraft.getInstance().screen instanceof HudLayoutScreen;
        var player = Minecraft.getInstance().player;
        int capacity =
                player == null
                        ? Formula.MAX
                        : com.restor.magicka.MageLevel.clientMaxElements(player);
        Formula castFormula =
                MagicNetwork.clientQueue.formula() != 0
                        ? Formula.unpack(MagicNetwork.clientQueue.formula())
                        : prepared;
        MagicHudLayout.castCount(
                resolve(castFormula).size() + Math.max(0, capacity - castFormula.size()));
        MagicHudLayout.clampToScreen(w, h, vanillaHeight);
        if (MagicHudLayout.visible(MagicHudLayout.Widget.ELEMENTS) || editor) {
            int px = 6, py = Math.max(6, h - 110);
            var elementsClip =
                    MagicHudLayout.editBounds(MagicHudLayout.Widget.ELEMENTS, w, h, vanillaHeight);
            g.enableScissor(
                    elementsClip.x(),
                    elementsClip.y(),
                    elementsClip.x() + elementsClip.width(),
                    elementsClip.y() + elementsClip.height());
            HudView elementsView = new HudView(MagicHudLayout.Widget.ELEMENTS);
            elementsView.begin(g, px, py);
            drawPanel(
                    g,
                    MagicHudLayout.Widget.ELEMENTS,
                    px,
                    py,
                    MagicHudLayout.elementPanelWidth(),
                    MagicHudLayout.elementPanelHeight(),
                    editor);
            elementsView.beginContent(g);
            if (MagicHudLayout.titleVisible(MagicHudLayout.Widget.ELEMENTS))
                UiText.line(
                        g,
                        Component.translatable("hud.magicka.elements"),
                        px + 4,
                        py + 3,
                        MagicHudLayout.elementPanelWidth()
                                - 8
                                - (state.instant() || !state.enabled() ? 14 : 0),
                        8,
                        .75f,
                        true,
                        MagicUi.GOLD);
            if (MagicHudLayout.titleVisible(MagicHudLayout.Widget.ELEMENTS) && state.instant())
                UiText.line(
                        g,
                        Component.literal("⚡"),
                        px + MagicHudLayout.elementPanelWidth() - 12,
                        py + 3,
                        8,
                        8,
                        .75f,
                        true,
                        0xFFFFDC84);
            else if (MagicHudLayout.titleVisible(MagicHudLayout.Widget.ELEMENTS)
                    && !state.enabled())
                UiText.line(
                        g,
                        MagicClient.toggleKey(),
                        px + MagicHudLayout.elementPanelWidth() - 12,
                        py + 3,
                        8,
                        8,
                        .75f,
                        true,
                        MagicUi.MUTED);
            for (Element element : Element.BASE) {
                int sx = px + (int) Math.round(MagicHudLayout.elementX(element.ordinal())),
                        sy = py + (int) Math.round(MagicHudLayout.elementY(element.ordinal()));
                g.pose().pushPose();
                g.pose().translate(sx, sy, 0);
                float buttonScale = (float) MagicHudLayout.elementScale(element.ordinal());
                g.pose().scale(buttonScale, buttonScale, 1);
                MagicUi.elementGlyph(g, element, 0, 0, 17);
                long lockLeft = MagicNetwork.clientLocksUntil - System.currentTimeMillis();
                if (lockLeft > 0 && (MagicNetwork.clientLocks & 1 << element.ordinal()) != 0) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 6);
                    g.fill(0, 0, 17, 17, 0xB0100008);
                    g.renderOutline(0, 0, 17, 17, 0xFFE0424A);
                    g.fill(3, 8, 14, 9, 0xFFE0424A);
                    MagicUi.small(
                            g, Component.literal("" + (lockLeft / 1000 + 1)), 6, 10, 0xFFFF9A9A);
                    g.pose().popPose();
                }
                if (MagicHudLayout.textHints(MagicHudLayout.Widget.ELEMENTS))
                    keyBadge(g, MagicClient.elementKey(element), 0, 0);
                if (prepared.count(element) > 0) countBadge(g, prepared.count(element), 17, 17);
                g.pose().popPose();
            }
            elementsView.endContent(g);
            g.disableScissor();
            elementsView.end(g);
            if (!MagicHudLayout.visible(MagicHudLayout.Widget.ELEMENTS))
                dimWindow(g, MagicHudLayout.Widget.ELEMENTS, w, h, vanillaHeight);
        }
        renderBookHint(g, w, h, vanillaHeight, editor);

        int panelX = w - 117;
        // At narrow GUI sizes the right corner overlaps vanilla horizontally, so raise it above the
        // bars.
        int bottom = w >= 410 ? h - 6 : h - Math.max(49, vanillaHeight) - 7;
        int quickRows = MagicHudLayout.quickRows();
        int presetY = Math.max(6, bottom - (quickRows * 32 - 8));
        if (MagicHudLayout.visible(MagicHudLayout.Widget.QUICK_SLOTS) || editor) {
            var quickClip =
                    MagicHudLayout.editBounds(
                            MagicHudLayout.Widget.QUICK_SLOTS, w, h, vanillaHeight);
            g.enableScissor(
                    quickClip.x(),
                    quickClip.y(),
                    quickClip.x() + quickClip.width(),
                    quickClip.y() + quickClip.height());
            HudView quickView = new HudView(MagicHudLayout.Widget.QUICK_SLOTS);
            quickView.begin(g, panelX, presetY);
            quickView.beginContent(g);
            for (int i = 0; i < MagicHudLayout.quickCount(); i++) {
                double slotX = MagicHudLayout.quickSlotX(i), slotY = MagicHudLayout.quickSlotY(i);
                int packed = BookPreferences.get().slot(i);
                g.pose().pushPose();
                g.pose().translate(panelX + slotX, presetY + slotY, 0);
                g.pose()
                        .scale(
                                (float) MagicHudLayout.quickSlotScale(i),
                                (float) MagicHudLayout.quickSlotScale(i),
                                1);
                drawSlotBackground(
                        g,
                        MagicHudLayout.Widget.QUICK_SLOTS,
                        packed != 0 && MagicNetwork.clientQueue.formula() == packed,
                        editor);
                if (MagicHudLayout.textHints(MagicHudLayout.Widget.QUICK_SLOTS))
                    quickKeyBadge(g, i);
                if (packed != 0) {
                    var f = MagicClient.spell(Formula.unpack(packed)).spokenFormula();
                    MagicUi.formulaIcon(
                            g,
                            f,
                            3,
                            MagicHudLayout.textHints(MagicHudLayout.Widget.QUICK_SLOTS) ? 7 : 3,
                            MagicHudLayout.textHints(MagicHudLayout.Widget.QUICK_SLOTS) ? 14 : 18);
                    for (int j = 0; j < Math.min(f.size(), 7); j++)
                        g.fill(2 + j * 3, 22, 4 + j * 3, 23, f.elements().get(j).color);
                }
                g.pose().popPose();
            }
            quickView.endContent(g);
            g.disableScissor();
            quickView.end(g);
            if (!MagicHudLayout.visible(MagicHudLayout.Widget.QUICK_SLOTS))
                dimWindow(g, MagicHudLayout.Widget.QUICK_SLOTS, w, h, vanillaHeight);
        }
        var manaState = MagicNetwork.clientBalance;
        if ((MagicHudLayout.visible(MagicHudLayout.Widget.MANA) || editor)
                && (editor || manaState.mana() >= 0)) {
            int mx = MagicHudLayout.base(MagicHudLayout.Widget.MANA, w, h, vanillaHeight).x(),
                    my = MagicHudLayout.base(MagicHudLayout.Widget.MANA, w, h, vanillaHeight).y();
            var manaClip =
                    MagicHudLayout.editBounds(MagicHudLayout.Widget.MANA, w, h, vanillaHeight);
            g.enableScissor(
                    manaClip.x(),
                    manaClip.y(),
                    manaClip.x() + manaClip.width(),
                    manaClip.y() + manaClip.height());
            HudView manaView = new HudView(MagicHudLayout.Widget.MANA);
            manaView.begin(g, mx, my);
            drawPanel(
                    g,
                    MagicHudLayout.Widget.MANA,
                    mx,
                    my,
                    MagicHudLayout.manaPanelWidth(),
                    MagicHudLayout.manaPanelHeight(),
                    editor);
            manaView.beginContent(g);
            float mana = manaState.mana() >= 0 ? manaState.mana() : 50f,
                    max =
                            manaState.mana() >= 0 && manaState.manaMax() > 0
                                    ? manaState.manaMax()
                                    : 100f;
            manaBar(g, mx, my, mana, max);
            manaView.endContent(g);
            g.disableScissor();
            manaView.end(g);
            if (!MagicHudLayout.visible(MagicHudLayout.Widget.MANA))
                dimWindow(g, MagicHudLayout.Widget.MANA, w, h, vanillaHeight);
        }
        boolean queuing = MagicNetwork.clientQueue.formula() != 0, casting = state.remaining() > 0;
        ElementalTitan titan = titan();
        if ((MagicHudLayout.visible(MagicHudLayout.Widget.CAST_STATUS) || editor)
                && (editor || state.enabled() || !prepared.empty() || queuing || titan != null)) {
            int y = MagicHudLayout.base(MagicHudLayout.Widget.CAST_STATUS, w, h, vanillaHeight).y();
            var castClip =
                    MagicHudLayout.editBounds(
                            MagicHudLayout.Widget.CAST_STATUS, w, h, vanillaHeight);
            g.enableScissor(
                    castClip.x(),
                    castClip.y(),
                    castClip.x() + castClip.width(),
                    castClip.y() + castClip.height());
            HudView castView = new HudView(MagicHudLayout.Widget.CAST_STATUS);
            castView.begin(g, panelX, y);
            drawPanel(
                    g,
                    MagicHudLayout.Widget.CAST_STATUS,
                    panelX,
                    y,
                    111,
                    MagicHudLayout.castPanelHeight(),
                    editor);
            castView.beginContent(g);
            Formula display =
                    queuing ? Formula.unpack(MagicNetwork.clientQueue.formula()) : prepared;
            var runes = resolve(display);
            var spell = display.empty() ? null : MagicClient.spell(display);
            boolean named =
                    spell != null && spell.ordered() && spell.spoken().equals(display.elements());
            Component label =
                    spell == null
                            ? Component.translatable("hud.magicka.prepared")
                            : named ? spell.displayName() : Component.empty();
            if (MagicHudLayout.titleVisible(MagicHudLayout.Widget.CAST_STATUS))
                UiText.line(
                        g,
                        label,
                        panelX + 4,
                        y + 2,
                        103,
                        9,
                        .75f,
                        true,
                        queuing ? 0xFFFFDC84 : casting ? 0xFFE0B3FF : MagicUi.GOLD);
            int cells = runes.size() + Math.max(0, capacity - display.size());
            for (int i = 0; i < cells; i++) {
                Rune rune = i < runes.size() ? runes.get(i) : null;
                int runeY = MagicHudLayout.castSlotY(), slotX = MagicHudLayout.castSlotX(i, cells);
                socket(g, rune, panelX + slotX, y + runeY);
                if (queuing && rune != null && rune.sourceEnd > prepared.size())
                    g.fill(
                            panelX + slotX + 1,
                            y + runeY + 1,
                            panelX + slotX + 16,
                            y + runeY + 16,
                            0xAF0E1119);
            }
            if (casting || queuing || titan != null) {
                float progress =
                        titan != null
                                ? titan.getHealth() / Math.max(1, titan.getMaxHealth())
                                : queuing
                                        ? MagicNetwork.clientQueue.elapsed()
                                                / (float)
                                                        Math.max(
                                                                1,
                                                                Formula.unpack(
                                                                                        MagicNetwork
                                                                                                .clientQueue
                                                                                                .formula())
                                                                                .size()
                                                                        * com.restor.magicka
                                                                                .CastingServer
                                                                                .QUEUE_TICKS_PER_ELEMENT)
                                        : 1
                                                - state.remaining()
                                                        / (float) Math.max(1, state.total());
                int color =
                        titan != null ? titan.element().color : queuing ? MagicUi.GOLD : 0xFFBF92E6;
                int progressY = y + MagicHudLayout.castSlotY() + 15;
                g.fill(panelX + 2, progressY, panelX + 109, progressY + 2, 0xFF30293B);
                g.fill(
                        panelX + 2,
                        progressY,
                        panelX + 2 + (int) (107 * Math.clamp(progress, 0, 1)),
                        progressY + 2,
                        color);
            }
            if (MagicNetwork.clientBalance.visible()) {
                var balance = MagicNetwork.clientBalance;
                int statusY = y + MagicHudLayout.castSlotY() + 20;
                UiText.line(
                        g,
                        balance.waitTicks() > 0
                                ? Component.translatable(
                                        "balance.magicka.hud_wait",
                                        String.format(
                                                java.util.Locale.ROOT,
                                                "%.1f",
                                                balance.waitTicks() / 20f))
                                : Component.translatable("balance.magicka.ready"),
                        panelX + 4,
                        statusY,
                        103,
                        8,
                        .65f,
                        true,
                        balance.waitTicks() > 0 ? 0xFFFFCC80 : 0xFFA5D6A7);
                statusY += 9;
                if (balance.strain() >= 0)
                    balanceRow(
                            g,
                            panelX,
                            statusY,
                            "balance.magicka.strain",
                            balance.strain(),
                            balance.strainMax(),
                            0xFFFFAB70);
            }
            castView.endContent(g);
            g.disableScissor();
            castView.end(g);
            if (!MagicHudLayout.visible(MagicHudLayout.Widget.CAST_STATUS))
                dimWindow(g, MagicHudLayout.Widget.CAST_STATUS, w, h, vanillaHeight);
        }
    }

    private static void balanceRow(
            GuiGraphics g, int x, int y, String key, float value, float max, int color) {
        UiText.line(
                g,
                Component.translatable(key, (int) value, (int) max),
                x + 4,
                y,
                103,
                8,
                .65f,
                true,
                color);
        g.fill(x + 4, y + 8, x + 107, y + 9, 0xFF30293B);
        g.fill(
                x + 4,
                y + 8,
                x + 4 + (int) (103 * Math.clamp(value / Math.max(1, max), 0, 1)),
                y + 9,
                color);
    }

    private static void renderBookHint(
            GuiGraphics g, int width, int height, int vanillaHeight, boolean editor) {
        var widget = MagicHudLayout.Widget.BOOK_HINT;
        if (!MagicHudLayout.visible(widget) && !editor) return;
        var base = MagicHudLayout.base(widget, width, height, vanillaHeight);
        int x = base.x(), y = base.y();
        var bookClip = MagicHudLayout.editBounds(widget, width, height, vanillaHeight);
        g.enableScissor(
                bookClip.x(),
                bookClip.y(),
                bookClip.x() + bookClip.width(),
                bookClip.y() + bookClip.height());
        HudView bookView = new HudView(widget);
        bookView.begin(g, x, y);
        drawSmallBackground(g, widget, x, y, 21, editor);
        bookView.beginContent(g);
        if (MagicHudLayout.textHints(widget)) {
            g.pose().pushPose();
            g.pose().translate(x + 5, y + 5, 0);
            g.pose().scale(.7f, .7f, 1);
            g.renderItem(MagicItems.SPELLBOOK.get().getDefaultInstance(), 0, 0);
            g.pose().popPose();
        }
        if (MagicHudLayout.textHints(widget)) keyBadge(g, MagicClient.bookKey(), x + 2, y + 2);
        bookView.endContent(g);
        g.disableScissor();
        bookView.end(g);
        if (!MagicHudLayout.visible(widget)) dimWindow(g, widget, width, height, vanillaHeight);
    }

    private static void dimWindow(
            GuiGraphics g, MagicHudLayout.Widget widget, int width, int height, int vanillaHeight) {
        var b = MagicHudLayout.editBounds(widget, width, height, vanillaHeight);
        g.pose().pushPose();
        g.pose().translate(0, 0, MagicHudLayout.renderLayer(widget) * 100 + 2);
        g.fill(b.x(), b.y(), b.x() + b.width(), b.y() + b.height(), 0x80000000);
        g.pose().popPose();
    }

    private static void drawPanel(
            GuiGraphics g,
            MagicHudLayout.Widget widget,
            int x,
            int y,
            int width,
            int height,
            boolean editor) {
        width = MagicHudLayout.frameWidth(widget, width);
        height = MagicHudLayout.frameHeight(widget, height);
        if (MagicHudLayout.background(widget)) {
            MagicUi.panel(g, x, y, width, height);
            return;
        }
        if (editor) {
            g.fill(x, y, x + width, y + height, 0x80141820);
            g.renderOutline(x, y, width, height, 0x80645D70);
        }
    }

    private static void drawSmallBackground(
            GuiGraphics g, MagicHudLayout.Widget widget, int x, int y, int size, boolean editor) {
        int width = MagicHudLayout.frameWidth(widget, size),
                height = MagicHudLayout.frameHeight(widget, size);
        if (MagicHudLayout.background(widget)) {
            g.fill(x, y, x + width, y + height, 0xFF0E1119);
            g.renderOutline(x, y, width, height, 0xFF423E4C);
        } else if (editor) {
            g.fill(x, y, x + width, y + height, 0x800E1119);
            g.renderOutline(x, y, width, height, 0x80423E4C);
        }
    }

    private static void drawSlotBackground(
            GuiGraphics g, MagicHudLayout.Widget widget, boolean active, boolean editor) {
        if (MagicHudLayout.background(widget)) {
            g.fill(0, 0, 24, 24, 0xD0141820);
            g.renderOutline(0, 0, 24, 24, active ? MagicUi.GOLD : 0xFF494454);
        } else if (editor) {
            g.fill(0, 0, 24, 24, 0x68141820);
            g.renderOutline(0, 0, 24, 24, active ? 0x80FFD875 : 0x80494454);
        }
    }

    public static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator() || mc.screen != null)
            return;
        render(g, MagicNetwork.clientState, com.restor.magicka.compat.client.HudMetrics.bottomInset());
    }

    private MagicHud() {}
}

package dev.numbfede.lyricsmod.ui;

import dev.numbfede.lyricsmod.LyricsConfig;
import dev.numbfede.lyricsmod.LyricsEngine;
import dev.numbfede.lyricsmod.NowPlayingHud;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.WidgetPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Menu in vetro viola. Il gioco resta visibile accanto al pannello, così ogni modifica si vede subito
 * sul testo vero o sul brano dimostrativo; il riquadro "in riproduzione" si trascina direttamente.
 */
public final class LyricsScreen extends Screen {
    private enum Tab { LOOK, POSITION, WORLD, WIDGET }

    private static final int PANEL_WIDTH = 224;
    private static final int MARGIN = 8;
    private static final int INNER = 10;
    private static final int ROW_HEIGHT = 18;
    private static final int ROW_GAP = 3;
    private static final int HEADER_HEIGHT = 22;
    private static final int GUIDE_COLOR = 0xB0FFFFFF;
    private static final int LEFT_BUTTON = 0;
    private static final int RIGHT_BUTTON = 1;
    private static final DisplayOptions.Preset[] PRESET_CYCLE = {
            DisplayOptions.Preset.BOUNCY, DisplayOptions.Preset.CINEMATIC, DisplayOptions.Preset.MINIMAL,
            DisplayOptions.Preset.KARAOKE, DisplayOptions.Preset.PVP, DisplayOptions.Preset.FLOOR,
    };

    private static Tab lastTab = Tab.LOOK;

    private final LyricsEngine engine;
    private final LyricsConfig config;
    private final NowPlayingHud widget;
    private final List<Control> fixed = new ArrayList<>();
    private final List<Control> rows = new ArrayList<>();
    private Tab tab = lastTab;
    private Control pressed;
    private double scroll;
    private int contentHeight;
    private boolean draggingWidget;
    private float dragOffsetX;
    private float dragOffsetY;

    // Rettangolo del pannello e dell'elenco, ricalcolati in init().
    private int panelX;
    private int panelY;
    private int panelHeight;
    private int listTop;
    private int listBottom;

    public LyricsScreen(LyricsEngine engine, LyricsConfig config, NowPlayingHud widget) {
        super(Component.translatable("numbfedelyrics.menu.title"));
        this.engine = engine;
        this.config = config;
        this.widget = widget;
    }

    @Override
    protected void init() {
        panelX = config.menuRight ? this.width - PANEL_WIDTH - MARGIN : MARGIN;
        panelY = MARGIN;
        panelHeight = this.height - MARGIN * 2;
        buildFixed();
        buildRows();
    }

    // ----------------------------------------------------------------------------------- struttura

    private void buildFixed() {
        fixed.clear();
        int x = panelX + INNER;
        int inner = PANEL_WIDTH - INNER * 2;
        int top = panelY + 8;

        fixed.add(new Switch(panelX + PANEL_WIDTH - INNER - 20, top + 3, () -> config.enabled, value -> config.enabled = value));
        fixed.add(new Button(panelX + PANEL_WIDTH - INNER - 38, top + 1, 14, 14, () -> Component.literal("⇄"), () -> {
            config.menuRight = !config.menuRight;
            config.save();
            init();
        }));

        int row = top + HEADER_HEIGHT + 4;
        int demoWidth = 62;
        fixed.add(new Button(x, row, inner - demoWidth - 4, ROW_HEIGHT, this::presetLabel, this::nextPreset, this::previousPreset));
        fixed.add(new Button(x + inner - demoWidth, row, demoWidth, ROW_HEIGHT,
                () -> Component.translatable(engine.demoActive() ? "numbfedelyrics.menu.demo_stop" : "numbfedelyrics.menu.demo"),
                () -> {
                    if (engine.demoActive()) {
                        engine.stopDemo();
                    } else {
                        engine.startDemo();
                    }
                }));

        int tabsTop = row + ROW_HEIGHT + 6;
        Tab[] tabs = Tab.values();
        int tabWidth = inner / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            Tab target = tabs[i];
            int width = i == tabs.length - 1 ? inner - tabWidth * i : tabWidth;
            fixed.add(new TabButton(x + tabWidth * i, tabsTop, width, 16, target));
        }

        listTop = tabsTop + 16 + 6;
        int doneTop = panelY + panelHeight - INNER - ROW_HEIGHT;
        listBottom = doneTop - 6;
        fixed.add(new Button(x, doneTop, inner, ROW_HEIGHT, () -> Component.translatable("numbfedelyrics.menu.done"), this::onClose));
    }

    private void buildRows() {
        rows.clear();
        switch (tab) {
            case LOOK -> {
                cycle("mode", DisplayOptions.Mode.values(), () -> config.mode, value -> config.mode = value, null);
                cycle("style", DisplayOptions.Style.values(), () -> config.style, value -> config.style = value, null);
                cycle("palette", DisplayOptions.Palette.values(), () -> config.palette, value -> config.palette = value,
                        () -> config.style == DisplayOptions.Style.PUNCHY);
                cycle("font", DisplayOptions.FontChoice.values(), () -> config.font, value -> config.font = value, null);
                toggle("bold", () -> config.bold, value -> config.bold = value, null, true);
                toggle("outline", () -> config.outline, value -> config.outline = value, null, true);
                slider("size", 0.3, 4.0, 0.05, () -> config.scale, value -> config.scale = (float) value, LyricsScreen::multiplier, null, true);
                header("tilt");
                slider("tilt_x", -60, 60, 1, () -> config.tiltX, value -> config.tiltX = (float) value, LyricsScreen::degrees, this::worldMode, true);
                slider("tilt_y", -60, 60, 1, () -> config.tiltY, value -> config.tiltY = (float) value, LyricsScreen::degrees, this::worldMode, true);
                slider("tilt_z", -45, 45, 1, () -> config.tiltZ, value -> config.tiltZ = (float) value, LyricsScreen::degrees, null, true);
                header("sync");
                slider("offset", -3000, 3000, 50, () -> config.offsetMs, value -> config.offsetMs = (int) value,
                        value -> String.format(Locale.ROOT, "%+.0f ms", value), null, false);
            }
            case POSITION -> {
                cycle("anchor", DisplayOptions.Anchor.values(), () -> config.anchor, value -> config.anchor = value, this::worldMode);
                cycle("layout", DisplayOptions.Layout.values(), () -> config.layout, value -> config.layout = value, this::worldMode);
                slider("distance", 2, 32, 0.5, () -> config.distance, value -> config.distance = (float) value, LyricsScreen::blocks, this::worldMode, true);
                slider("height", -5, 10, 0.1, () -> config.height, value -> config.height = (float) value, LyricsScreen::blocks, this::worldMode, true);
                toggle("keep_up", () -> config.keepUp, value -> config.keepUp = value, this::followMode, true);
                toggle("follow_vertical", () -> config.followVertical, value -> config.followVertical = value, this::followMode, true);
                header("area");
                slider("max_words", 3, 12, 1, () -> config.maxWords, value -> config.maxWords = (int) value,
                        value -> String.format(Locale.ROOT, "%.0f", value), this::scatterMode, true);
                slider("spread_width", 0.2, 1.0, 0.01, () -> config.spreadWidth, value -> config.spreadWidth = (float) value, LyricsScreen::percent, this::scatterMode, true);
                slider("spread_height", 0.1, 1.0, 0.01, () -> config.spreadHeight, value -> config.spreadHeight = (float) value, LyricsScreen::percent, this::scatterMode, true);
                slider("spread_x", -0.4, 0.4, 0.01, () -> config.spreadX, value -> config.spreadX = (float) value, LyricsScreen::signedPercent, this::scatterMode, true);
                slider("spread_y", -0.4, 0.4, 0.01, () -> config.spreadY, value -> config.spreadY = (float) value, LyricsScreen::signedPercent, this::scatterMode, true);
            }
            case WORLD -> {
                toggle("smart_placement", () -> config.smartPlacement, value -> config.smartPlacement = value, this::worldMode, true);
                toggle("battle_words", () -> config.battleWords, value -> config.battleWords = value, this::worldMode, true);
                toggle("face_camera", () -> config.faceCamera, value -> config.faceCamera = value,
                        () -> worldMode() && config.anchor == DisplayOptions.Anchor.WORLD, true);
                toggle("see_through", () -> config.seeThrough, value -> config.seeThrough = value, this::worldMode, true);
                toggle("show_previous", () -> config.showPrevious, value -> config.showPrevious = value,
                        () -> config.layout == DisplayOptions.Layout.LINE || config.mode == DisplayOptions.Mode.HUD, true);
                toggle("show_in_cinematics", () -> config.showInCinematics, value -> config.showInCinematics = value, null, false);
                info("world_hint");
            }
            case WIDGET -> {
                toggle("widget_enabled", () -> config.widgetEnabled, value -> config.widgetEnabled = value, null, false);
                toggle("widget_cover", () -> config.widgetCover, value -> config.widgetCover = value, () -> config.widgetEnabled, false);
                toggle("widget_progress", () -> config.widgetProgress, value -> config.widgetProgress = value, () -> config.widgetEnabled, false);
                slider("widget_size", WidgetPlacement.MIN_SCALE, WidgetPlacement.MAX_SCALE, 0.05, () -> config.widgetScale,
                        value -> config.widgetScale = (float) value, LyricsScreen::multiplier, () -> config.widgetEnabled, false);
                action("widget_reset", () -> {
                    LyricsConfig defaults = new LyricsConfig();
                    config.widgetX = defaults.widgetX;
                    config.widgetY = defaults.widgetY;
                    config.widgetScale = defaults.widgetScale;
                });
                info("widget_hint");
            }
        }
        contentHeight = 0;
        for (Control row : rows) {
            contentHeight += row.height + ROW_GAP;
        }
        clampScroll();
    }

    @SuppressWarnings("unchecked")
    private <E extends Enum<E>> void cycle(String key, E[] values, Supplier<E> getter, Consumer<E> setter, BooleanSupplier active) {
        rows.add(new Cycle(key, values, getter::get, value -> setter.accept((E) value), active));
    }

    private void toggle(String key, BooleanSupplier getter, Consumer<Boolean> setter, BooleanSupplier active, boolean look) {
        rows.add(new Toggle(key, getter, setter, active, look));
    }

    private void slider(String key, double min, double max, double step, DoubleSupplier getter, DoubleConsumer setter,
                        DoubleFunction<String> format, BooleanSupplier active, boolean look) {
        rows.add(new Slider(key, min, max, step, getter, setter, format, active, look));
    }

    private void header(String key) {
        rows.add(new Header(key));
    }

    private void info(String key) {
        rows.add(new Info(key));
    }

    private void action(String key, Runnable run) {
        rows.add(new Action(key, run));
    }

    // -------------------------------------------------------------------------------------- preset

    private Component presetLabel() {
        return Component.translatable("numbfedelyrics.menu.preset").append(": ")
                .append(Component.translatable("numbfedelyrics.menu.preset." + config.preset.name().toLowerCase(Locale.ROOT)));
    }

    private void nextPreset() {
        applyPreset(1);
    }

    private void previousPreset() {
        applyPreset(-1);
    }

    private void applyPreset(int direction) {
        int current = -1;
        for (int i = 0; i < PRESET_CYCLE.length; i++) {
            if (PRESET_CYCLE[i] == config.preset) {
                current = i;
            }
        }
        int next = current < 0 ? (direction > 0 ? 0 : PRESET_CYCLE.length - 1)
                : Math.floorMod(current + direction, PRESET_CYCLE.length);
        config.apply(PRESET_CYCLE[next]);
        config.save();
    }

    /** Una modifica a mano all'aspetto: il preset diventa "Personalizzato". */
    private void changed(boolean look) {
        if (look) {
            config.preset = DisplayOptions.Preset.CUSTOM;
        }
    }

    private boolean worldMode() {
        return config.mode == DisplayOptions.Mode.WORLD;
    }

    private boolean followMode() {
        return worldMode() && config.anchor == DisplayOptions.Anchor.FOLLOW;
    }

    private boolean scatterMode() {
        return worldMode() && config.layout == DisplayOptions.Layout.SCATTER;
    }

    // ------------------------------------------------------------------------------------ disegno

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // Nessuno sfondo: serve vedere il risultato sul gioco.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        engine.requestPreview();
        if (tab == Tab.POSITION && scatterMode() && config.anchor == DisplayOptions.Anchor.FOLLOW) {
            drawSpreadGuide(graphics);
        }
        drawWidgetFrame(graphics, mouseX, mouseY);

        Glass.panel(graphics, panelX, panelY, PANEL_WIDTH, panelHeight, 0.68f);
        int x = panelX + INNER;
        int top = panelY + 8;
        Glass.gradientText(graphics, this.font, "Numbfede's Lyrics", x, top + 1, Glass.ACCENT_FROM, Glass.ACCENT_TO);
        String status = engine.statusLine().getString();
        int statusWidth = PANEL_WIDTH - INNER * 2 - 44;
        graphics.text(this.font, fit(status, statusWidth), x, top + 12, Glass.TEXT_DIM, false);

        boolean overPanel = insidePanel(mouseX, mouseY);
        for (Control control : fixed) {
            control.draw(graphics, mouseX, mouseY, overPanel && control.contains(mouseX, mouseY));
        }

        graphics.enableScissor(panelX + 1, listTop, panelX + PANEL_WIDTH - 1, listBottom);
        int y = listTop - (int) Math.round(scroll);
        boolean overList = overPanel && mouseY >= listTop && mouseY < listBottom;
        for (Control row : rows) {
            row.x = x;
            row.y = y;
            row.width = PANEL_WIDTH - INNER * 2 - 4;
            if (y + row.height >= listTop && y <= listBottom) {
                row.draw(graphics, mouseX, mouseY, overList && row.contains(mouseX, mouseY));
            }
            y += row.height + ROW_GAP;
        }
        graphics.disableScissor();
        drawScrollbar(graphics);
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics) {
        int visible = listBottom - listTop;
        if (contentHeight <= visible) {
            return;
        }
        int trackX = panelX + PANEL_WIDTH - INNER + 2;
        graphics.fill(trackX, listTop, trackX + 2, listBottom, 0x30FFFFFF);
        int thumb = Math.max(14, visible * visible / contentHeight);
        int travel = visible - thumb;
        int thumbTop = listTop + (int) Math.round(travel * scroll / (contentHeight - visible));
        graphics.fill(trackX, thumbTop, trackX + 2, thumbTop + thumb, 0xC0E2CCFF);
    }

    /** Contorno tratteggiato attorno al riquadro "in riproduzione", che nel menu si può spostare. */
    private void drawWidgetFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!config.widgetEnabled || !widget.visible()) {
            return;
        }
        int x0 = Math.round(widget.boundsX()) - 2;
        int y0 = Math.round(widget.boundsY()) - 2;
        int x1 = Math.round(widget.boundsX() + widget.boundsWidth()) + 2;
        int y1 = Math.round(widget.boundsY() + widget.boundsHeight()) + 2;
        boolean hovered = draggingWidget || (!insidePanel(mouseX, mouseY) && widget.contains(mouseX, mouseY));
        Glass.dashed(graphics, x0, y0, x1, y1, hovered ? 0xFFFFFFFF : 0x90E2CCFF);
        if (hovered || tab == Tab.WIDGET) {
            String hint = Component.translatable("numbfedelyrics.menu.widget_drag").getString();
            int hintY = y1 + 3 + this.font.lineHeight > this.height ? y0 - 3 - this.font.lineHeight : y1 + 3;
            graphics.text(this.font, hint, x0, hintY, 0xFFE2CCFF, true);
        }
    }

    /** Riquadro della zona in cui possono comparire le parole. */
    private void drawSpreadGuide(GuiGraphicsExtractor graphics) {
        float centerX = this.width * (0.5f + config.spreadX);
        float centerY = this.height * (0.5f - config.spreadY - verticalLift());
        int x0 = Math.round(centerX - this.width * config.spreadWidth / 2f);
        int x1 = Math.round(centerX + this.width * config.spreadWidth / 2f);
        int y0 = Math.round(centerY - this.height * config.spreadHeight / 2f);
        int y1 = Math.round(centerY + this.height * config.spreadHeight / 2f);
        Glass.dashed(graphics, x0, y0, x1, y1, GUIDE_COLOR);
    }

    /** Lo spostamento di "Altezza" in blocchi, come frazione dello schermo (visuale standard alta 1,4 volte la distanza). */
    private float verticalLift() {
        return config.distance > 0 ? config.height / (config.distance * 1.4f) : 0f;
    }

    private String fit(String text, int width) {
        if (this.font.width(text) <= width) {
            return text;
        }
        return this.font.plainSubstrByWidth(text, Math.max(0, width - this.font.width("…"))) + "…";
    }

    // -------------------------------------------------------------------------------------- input

    private boolean insidePanel(double mouseX, double mouseY) {
        return mouseX >= panelX && mouseX < panelX + PANEL_WIDTH && mouseY >= panelY && mouseY < panelY + panelHeight;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (insidePanel(mouseX, mouseY)) {
            for (Control control : fixed) {
                if (control.contains(mouseX, mouseY) && control.active() && control.press(mouseX, button)) {
                    pressed = control;
                    return true;
                }
            }
            if (mouseY >= listTop && mouseY < listBottom) {
                for (Control row : rows) {
                    if (row.contains(mouseX, mouseY) && row.active() && row.press(mouseX, button)) {
                        pressed = row;
                        return true;
                    }
                }
            }
            return true;
        }
        if (button == LEFT_BUTTON && config.widgetEnabled && widget.contains(mouseX, mouseY)) {
            draggingWidget = true;
            dragOffsetX = (float) (mouseX - widget.boundsX());
            dragOffsetY = (float) (mouseY - widget.boundsY());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingWidget) {
            config.widgetX = WidgetPlacement.fraction((float) event.x() - dragOffsetX, this.width, widget.boundsWidth());
            config.widgetY = WidgetPlacement.fraction((float) event.y() - dragOffsetY, this.height, widget.boundsHeight());
            return true;
        }
        if (pressed != null) {
            pressed.drag(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingWidget) {
            draggingWidget = false;
            config.save();
            return true;
        }
        if (pressed != null) {
            Control released = pressed;
            pressed = null;
            released.release(event.x(), event.y());
            config.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (insidePanel(mouseX, mouseY)) {
            scroll -= scrollY * (ROW_HEIGHT + ROW_GAP);
            clampScroll();
            return true;
        }
        if (config.widgetEnabled && widget.contains(mouseX, mouseY)) {
            // Rotella sul riquadro: lo ingrandisce o lo rimpicciolisce.
            config.widgetScale = WidgetPlacement.clampScale(config.widgetScale + (float) Math.signum(scrollY) * 0.1f);
            config.save();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void clampScroll() {
        int visible = listBottom - listTop;
        double max = Math.max(0, contentHeight - visible);
        scroll = Math.max(0, Math.min(max, scroll));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        lastTab = tab;
        config.save();
        super.onClose();
    }

    private int infoHeight(String key) {
        int lines = this.font.split(label(key), PANEL_WIDTH - INNER * 2 - 8).size();
        return Math.max(1, lines) * (this.font.lineHeight + 1) + 4;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
    }

    private static Component label(String key) {
        return Component.translatable("numbfedelyrics.menu." + key);
    }

    private static String multiplier(double value) {
        return String.format(Locale.ROOT, "%.2fx", value);
    }

    private static String degrees(double value) {
        return String.format(Locale.ROOT, "%+.0f°", value);
    }

    private static String blocks(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.0f%%", value * 100);
    }

    private static String signedPercent(double value) {
        return String.format(Locale.ROOT, "%+.0f%%", value * 100);
    }

    // ----------------------------------------------------------------------------------- controlli

    /** Elemento del menu: disegno e input sono gestiti dallo schermo, senza i widget del gioco. */
    private abstract class Control {
        int x;
        int y;
        int width;
        final int height;
        private final BooleanSupplier activeWhen;

        Control(int x, int y, int width, int height, BooleanSupplier activeWhen) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.activeWhen = activeWhen;
        }

        boolean active() {
            return activeWhen == null || activeWhen.getAsBoolean();
        }

        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }

        boolean isPressed() {
            return pressed == this;
        }

        abstract void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered);

        /** True se il controllo prende il clic. */
        boolean press(double mouseX, int button) {
            return false;
        }

        void drag(double mouseX) {
        }

        void release(double mouseX, double mouseY) {
        }
    }

    /** Pulsante: agisce al rilascio, come quelli del gioco. Il tasto destro può avere un'azione inversa. */
    private final class Button extends Control {
        private final Supplier<Component> text;
        private final Runnable onPress;
        private final Runnable onRightPress;

        Button(int x, int y, int width, int height, Supplier<Component> text, Runnable onPress) {
            this(x, y, width, height, text, onPress, null);
        }

        Button(int x, int y, int width, int height, Supplier<Component> text, Runnable onPress, Runnable onRightPress) {
            super(x, y, width, height, null);
            this.text = text;
            this.onPress = onPress;
            this.onRightPress = onRightPress;
        }

        private int pressedWith = -1;

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            boolean down = isPressed() && hovered;
            Glass.button(graphics, x, y, width, height, hovered, down, active());
            String value = fit(text.get().getString(), width - 8);
            int textY = y + (height - 8) / 2 + (down ? 1 : 0);
            graphics.centeredText(font, value, x + width / 2, textY, active() ? Glass.TEXT : Glass.TEXT_DISABLED);
        }

        @Override
        boolean press(double mouseX, int button) {
            if (button == LEFT_BUTTON || (button == RIGHT_BUTTON && onRightPress != null)) {
                pressedWith = button;
                return true;
            }
            return false;
        }

        @Override
        void release(double mouseX, double mouseY) {
            if (contains(mouseX, mouseY)) {
                click();
                if (pressedWith == RIGHT_BUTTON && onRightPress != null) {
                    onRightPress.run();
                } else {
                    onPress.run();
                }
            }
            pressedWith = -1;
        }
    }

    private final class TabButton extends Control {
        private final Tab target;

        TabButton(int x, int y, int width, int height, Tab target) {
            super(x, y, width, height, null);
            this.target = target;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            boolean selected = tab == target;
            if (selected) {
                Glass.rounded(graphics, x + 1, y, x + width - 1, y + height, 0xE08A5CF0, 0xE05B33B5);
                Glass.ring(graphics, x + 1, y, x + width - 1, y + height, 0xFFFFFFFF);
            } else if (hovered) {
                Glass.rounded(graphics, x + 1, y, x + width - 1, y + height, 0x60FFFFFF, 0x30FFFFFF);
            }
            String text = fit(label("tab." + target.name().toLowerCase(Locale.ROOT)).getString(), width - 4);
            graphics.centeredText(font, text, x + width / 2, y + 4, selected ? Glass.TEXT : Glass.TEXT_DIM);
            if (!selected) {
                graphics.fill(x + width / 2 - 6, y + height - 1, x + width / 2 + 6, y + height, 0x40FFFFFF);
            }
        }

        @Override
        boolean press(double mouseX, int button) {
            return button == LEFT_BUTTON;
        }

        @Override
        void release(double mouseX, double mouseY) {
            if (contains(mouseX, mouseY) && tab != target) {
                click();
                tab = target;
                lastTab = target;
                scroll = 0;
                buildRows();
            }
        }
    }

    /** Interruttore in alto a destra per accendere o spegnere tutto. */
    private final class Switch extends Control {
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;
        private float progress = Float.NaN;

        Switch(int x, int y, BooleanSupplier getter, Consumer<Boolean> setter) {
            super(x, y, 20, 10, null);
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            progress = animate(progress, getter.getAsBoolean());
            Glass.toggle(graphics, x, y, progress, true);
            if (hovered) {
                Glass.ring(graphics, x - 1, y - 1, x + width + 1, y + height + 1, 0x80FFFFFF);
            }
        }

        @Override
        boolean press(double mouseX, int button) {
            return button == LEFT_BUTTON;
        }

        @Override
        void release(double mouseX, double mouseY) {
            if (contains(mouseX, mouseY)) {
                click();
                setter.accept(!getter.getAsBoolean());
            }
        }
    }

    private static float animate(float progress, boolean on) {
        float target = on ? 1f : 0f;
        if (Float.isNaN(progress)) {
            return target;
        }
        float next = progress + (target - progress) * 0.35f;
        return Math.abs(next - target) < 0.01f ? target : next;
    }

    private final class Toggle extends Control {
        private final String key;
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;
        private final boolean look;
        private float progress = Float.NaN;

        Toggle(String key, BooleanSupplier getter, Consumer<Boolean> setter, BooleanSupplier active, boolean look) {
            super(0, 0, 0, ROW_HEIGHT, active);
            this.key = key;
            this.getter = getter;
            this.setter = setter;
            this.look = look;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            boolean active = active();
            boolean down = isPressed() && hovered;
            Glass.button(graphics, x, y, width, height, hovered && active, down, active);
            int textY = y + (height - 8) / 2 + (down ? 1 : 0);
            graphics.text(font, fit(label(key).getString(), width - 36), x + 6, textY, active ? Glass.TEXT : Glass.TEXT_DISABLED, true);
            progress = animate(progress, getter.getAsBoolean());
            Glass.toggle(graphics, x + width - 26, y + (height - 10) / 2, progress, active);
        }

        @Override
        boolean press(double mouseX, int button) {
            return button == LEFT_BUTTON;
        }

        @Override
        void release(double mouseX, double mouseY) {
            if (contains(mouseX, mouseY)) {
                click();
                setter.accept(!getter.getAsBoolean());
                changed(look);
            }
        }
    }

    /** Scelta fra più valori: clic sinistro avanti, destro indietro. */
    private final class Cycle extends Control {
        private final String key;
        private final Enum<?>[] values;
        private final Supplier<Enum<?>> getter;
        private final Consumer<Enum<?>> setter;
        private int pressedWith = -1;

        Cycle(String key, Enum<?>[] values, Supplier<Enum<?>> getter, Consumer<Enum<?>> setter, BooleanSupplier active) {
            super(0, 0, 0, ROW_HEIGHT, active);
            this.key = key;
            this.values = values;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            boolean active = active();
            boolean down = isPressed() && hovered;
            Glass.button(graphics, x, y, width, height, hovered && active, down, active);
            int textY = y + (height - 8) / 2 + (down ? 1 : 0);
            String name = label(key).getString();
            graphics.text(font, name, x + 6, textY, active ? Glass.TEXT : Glass.TEXT_DISABLED, true);
            String value = label(key + "." + getter.get().name().toLowerCase(Locale.ROOT)).getString();
            int room = width - 18 - font.width(name) - 16;
            String shown = "‹ " + fit(value, Math.max(10, room)) + " ›";
            graphics.text(font, shown, x + width - 6 - font.width(shown), textY, active ? Glass.TEXT_ACCENT : Glass.TEXT_DISABLED, true);
        }

        @Override
        boolean press(double mouseX, int button) {
            if (button == LEFT_BUTTON || button == RIGHT_BUTTON) {
                pressedWith = button;
                return true;
            }
            return false;
        }

        @Override
        void release(double mouseX, double mouseY) {
            if (contains(mouseX, mouseY)) {
                click();
                // Tasto destro: indietro.
                int step = pressedWith == RIGHT_BUTTON ? -1 : 1;
                setter.accept(values[Math.floorMod(getter.get().ordinal() + step, values.length)]);
                changed(true);
            }
            pressedWith = -1;
        }
    }

    /** Cursore in stile Minecraft: tutta la riga è la guida, con la maniglia di vetro e il valore al centro. */
    private final class Slider extends Control {
        private final String key;
        private final double min;
        private final double max;
        private final double step;
        private final DoubleSupplier getter;
        private final DoubleConsumer setter;
        private final DoubleFunction<String> format;
        private final boolean look;

        Slider(String key, double min, double max, double step, DoubleSupplier getter, DoubleConsumer setter,
               DoubleFunction<String> format, BooleanSupplier active, boolean look) {
            super(0, 0, 0, ROW_HEIGHT, active);
            this.key = key;
            this.min = min;
            this.max = max;
            this.step = step;
            this.getter = getter;
            this.setter = setter;
            this.format = format;
            this.look = look;
        }

        private double fraction() {
            return Math.max(0, Math.min(1, (getter.getAsDouble() - min) / (max - min)));
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            boolean active = active();
            Glass.button(graphics, x, y, width, height, false, false, active);
            int knobWidth = 6;
            int travel = width - 4 - knobWidth;
            int knobX = x + 2 + (int) Math.round(travel * fraction());
            if (active && knobX > x + 2) {
                Glass.horizontalGradient(graphics, x + 2, y + 3, knobX + knobWidth / 2, y + height - 3,
                        0x706A2CF0, 0x70FF71CE);
            }
            boolean grabbed = isPressed();
            Glass.button(graphics, knobX, y + 1, knobWidth, height - 2, (hovered || grabbed) && active, false, active);
            String text = label(key).getString() + ": " + format.apply(getter.getAsDouble());
            graphics.centeredText(font, fit(text, width - 8), x + width / 2, y + (height - 8) / 2, active ? Glass.TEXT : Glass.TEXT_DISABLED);
            if (hovered && active && !grabbed) {
                Glass.ring(graphics, x, y, x + width, y + height, 0xFFFFFFFF);
            }
        }

        @Override
        boolean press(double mouseX, int button) {
            if (button != LEFT_BUTTON) {
                return false;
            }
            set(mouseX);
            return true;
        }

        @Override
        void drag(double mouseX) {
            set(mouseX);
        }

        @Override
        void release(double mouseX, double mouseY) {
            click();
        }

        private void set(double mouseX) {
            int knobWidth = 6;
            double t = (mouseX - (x + 2 + knobWidth / 2.0)) / (width - 4 - knobWidth);
            t = Math.max(0, Math.min(1, t));
            double value = Math.round((min + t * (max - min)) / step) * step;
            value = Math.max(min, Math.min(max, value));
            if (value != getter.getAsDouble()) {
                setter.accept(value);
                changed(look);
            }
        }
    }

    private final class Header extends Control {
        private final String key;

        Header(String key) {
            super(0, 0, 0, 12, null);
            this.key = key;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            String text = label("section." + key).getString().toUpperCase(Locale.ROOT);
            graphics.text(font, text, x + 2, y + 3, 0xFFB79CFF, false);
            int lineX = x + 6 + font.width(text);
            graphics.fill(lineX, y + 7, x + width, y + 8, 0x40B79CFF);
        }
    }

    /** Testo esplicativo su più righe. */
    private final class Info extends Control {
        private final String key;

        Info(String key) {
            super(0, 0, 0, infoHeight(key), null);
            this.key = key;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            int lineY = y + 2;
            for (var line : font.split(label(key), width - 4)) {
                graphics.text(font, line, x + 2, lineY, Glass.TEXT_DIM, false);
                lineY += font.lineHeight + 1;
            }
        }
    }

    private final class Action extends Control {
        private final String key;
        private final Runnable run;

        Action(String key, Runnable run) {
            super(0, 0, 0, ROW_HEIGHT, null);
            this.key = key;
            this.run = run;
        }

        @Override
        void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered) {
            boolean down = isPressed() && hovered;
            Glass.button(graphics, x, y, width, height, hovered, down, true);
            graphics.centeredText(font, label(key).getString(), x + width / 2, y + (height - 8) / 2 + (down ? 1 : 0), Glass.TEXT);
        }

        @Override
        boolean press(double mouseX, int button) {
            return button == LEFT_BUTTON;
        }

        @Override
        void release(double mouseX, double mouseY) {
            if (contains(mouseX, mouseY)) {
                click();
                run.run();
            }
        }
    }
}

package dev.numbfede.lyricsmod.ui;

import dev.numbfede.lyricsmod.LyricsConfig;
import dev.numbfede.lyricsmod.LyricsEngine;
import dev.numbfede.lyricsmod.compat.ScreenOpener;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** Il gioco resta visibile dietro al menu: ogni modifica si vede subito su testo vero o anteprima. */
public final class LyricsScreen extends Screen {
    private enum Page { LOOK, POSITION }

    private static final int COLUMN_WIDTH = 150;
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_GAP = 2;
    private static final int COLUMN_GAP = 8;
    private static final int TOP = 32;
    private static final int GUIDE_COLOR = 0xB0FFFFFF;

    private final LyricsEngine engine;
    private final LyricsConfig config;
    private final Page page;
    private final List<Runnable> refreshers = new ArrayList<>();

    public LyricsScreen(LyricsEngine engine, LyricsConfig config) {
        this(engine, config, Page.LOOK);
    }

    private LyricsScreen(LyricsEngine engine, LyricsConfig config, Page page) {
        super(Component.translatable("lyricsmod.menu.title"));
        this.engine = engine;
        this.config = config;
        this.page = page;
    }

    @Override
    protected void init() {
        refreshers.clear();
        int left = this.width / 2 - COLUMN_WIDTH - COLUMN_GAP / 2;
        int right = this.width / 2 + COLUMN_GAP / 2;

        addPageButton(left, TOP, Page.LOOK, "look");
        addPageButton(right, TOP, Page.POSITION, "position");

        int first = TOP + ROW_HEIGHT + 6;
        int rows = page == Page.LOOK ? addLookWidgets(left, right, first) : addPositionWidgets(left, right, first);

        addRenderableWidget(Button.builder(Component.translatable("lyricsmod.menu.done"), button -> onClose())
                .bounds(this.width / 2 - 100, first + rows * (ROW_HEIGHT + ROW_GAP) + 4, 200, ROW_HEIGHT)
                .build());
        refresh();
    }

    private void addPageButton(int x, int y, Page target, String key) {
        Button button = addRenderableWidget(Button.builder(Component.translatable("lyricsmod.menu.page." + key), pressed -> {
            config.save();
            ScreenOpener.open(new LyricsScreen(engine, config, target));
        }).bounds(x, y, COLUMN_WIDTH, ROW_HEIGHT).build());
        button.active = page != target;
    }

    private int addLookWidgets(int left, int right, int top) {
        int y = top;
        addToggle(left, y, "enabled", () -> config.enabled, value -> config.enabled = value);
        y += ROW_HEIGHT + ROW_GAP;
        addEnum(left, y, "mode", DisplayOptions.Mode.values(), () -> config.mode, value -> config.mode = value);
        y += ROW_HEIGHT + ROW_GAP;
        addEnum(left, y, "style", DisplayOptions.Style.values(), () -> config.style, value -> config.style = value);
        y += ROW_HEIGHT + ROW_GAP;
        Button palette = addEnum(left, y, "palette", DisplayOptions.Palette.values(), () -> config.palette, value -> config.palette = value);
        refreshers.add(() -> palette.active = config.style == DisplayOptions.Style.PUNCHY);
        y += ROW_HEIGHT + ROW_GAP;
        addEnum(left, y, "font", DisplayOptions.FontChoice.values(), () -> config.font, value -> config.font = value);
        y += ROW_HEIGHT + ROW_GAP;
        addToggle(left, y, "bold", () -> config.bold, value -> config.bold = value);

        y = top;
        addToggle(right, y, "outline", () -> config.outline, value -> config.outline = value);
        y += ROW_HEIGHT + ROW_GAP;
        addSlider(right, y, "size", 0.3, 4.0, 0.05, () -> config.scale, value -> config.scale = (float) value, LyricsScreen::multiplier);
        y += ROW_HEIGHT + ROW_GAP;
        ValueSlider tiltX = addSlider(right, y, "tilt_x", -60, 60, 1, () -> config.tiltX, value -> config.tiltX = (float) value, LyricsScreen::degrees);
        refreshers.add(() -> tiltX.active = worldMode());
        y += ROW_HEIGHT + ROW_GAP;
        ValueSlider tiltY = addSlider(right, y, "tilt_y", -60, 60, 1, () -> config.tiltY, value -> config.tiltY = (float) value, LyricsScreen::degrees);
        refreshers.add(() -> tiltY.active = worldMode());
        y += ROW_HEIGHT + ROW_GAP;
        addSlider(right, y, "tilt_z", -45, 45, 1, () -> config.tiltZ, value -> config.tiltZ = (float) value, LyricsScreen::degrees);
        y += ROW_HEIGHT + ROW_GAP;
        addSlider(right, y, "offset", -3000, 3000, 50, () -> config.offsetMs, value -> config.offsetMs = (int) value, value -> String.format(Locale.ROOT, "%+.0f ms", value));
        return 6;
    }

    private int addPositionWidgets(int left, int right, int top) {
        int y = top;
        Button layout = addEnum(left, y, "layout", DisplayOptions.Layout.values(), () -> config.layout, value -> config.layout = value);
        refreshers.add(() -> layout.active = worldMode());
        y += ROW_HEIGHT + ROW_GAP;
        addScatterSlider(left, y, "max_words", 3, 12, 1, () -> config.maxWords, value -> config.maxWords = (int) value, value -> String.format(Locale.ROOT, "%.0f", value));
        y += ROW_HEIGHT + ROW_GAP;
        ValueSlider distance = addSlider(left, y, "distance", 2, 32, 0.5, () -> config.distance, value -> config.distance = (float) value, LyricsScreen::blocks);
        refreshers.add(() -> distance.active = worldMode());
        y += ROW_HEIGHT + ROW_GAP;
        ValueSlider elevation = addSlider(left, y, "height", -5, 10, 0.1, () -> config.height, value -> config.height = (float) value, LyricsScreen::blocks);
        refreshers.add(() -> elevation.active = worldMode());
        y += ROW_HEIGHT + ROW_GAP;
        Button vertical = addToggle(left, y, "follow_vertical", () -> config.followVertical, value -> config.followVertical = value);
        refreshers.add(() -> vertical.active = worldMode());
        y += ROW_HEIGHT + ROW_GAP;
        addToggle(left, y, "show_in_cinematics", () -> config.showInCinematics, value -> config.showInCinematics = value);

        y = top;
        addScatterSlider(right, y, "spread_width", 0.2, 1.0, 0.01, () -> config.spreadWidth, value -> config.spreadWidth = (float) value, LyricsScreen::percent);
        y += ROW_HEIGHT + ROW_GAP;
        addScatterSlider(right, y, "spread_height", 0.1, 1.0, 0.01, () -> config.spreadHeight, value -> config.spreadHeight = (float) value, LyricsScreen::percent);
        y += ROW_HEIGHT + ROW_GAP;
        addScatterSlider(right, y, "spread_x", -0.4, 0.4, 0.01, () -> config.spreadX, value -> config.spreadX = (float) value, LyricsScreen::signedPercent);
        y += ROW_HEIGHT + ROW_GAP;
        addScatterSlider(right, y, "spread_y", -0.4, 0.4, 0.01, () -> config.spreadY, value -> config.spreadY = (float) value, LyricsScreen::signedPercent);
        y += ROW_HEIGHT + ROW_GAP;
        Button seeThrough = addToggle(right, y, "see_through", () -> config.seeThrough, value -> config.seeThrough = value);
        refreshers.add(() -> seeThrough.active = worldMode());
        return 6;
    }

    private void addScatterSlider(int x, int y, String key, double min, double max, double step,
                                  DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<String> format) {
        ValueSlider slider = addSlider(x, y, key, min, max, step, getter, setter, format);
        refreshers.add(() -> slider.active = scatterMode());
    }

    private boolean worldMode() {
        return config.mode == DisplayOptions.Mode.WORLD;
    }

    private boolean scatterMode() {
        return worldMode() && config.layout == DisplayOptions.Layout.SCATTER;
    }

    private void refresh() {
        for (Runnable refresher : refreshers) {
            refresher.run();
        }
    }

    private Button addToggle(int x, int y, String key, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return addRenderableWidget(Button.builder(toggleLabel(key, getter.get()), button -> {
            setter.accept(!getter.get());
            button.setMessage(toggleLabel(key, getter.get()));
            refresh();
        }).bounds(x, y, COLUMN_WIDTH, ROW_HEIGHT).build());
    }

    private static Component toggleLabel(String key, boolean value) {
        return Component.translatable("lyricsmod.menu." + key)
                .append(": ")
                .append(Component.translatable(value ? "lyricsmod.menu.on" : "lyricsmod.menu.off"));
    }

    private <E extends Enum<E>> Button addEnum(int x, int y, String key, E[] values, Supplier<E> getter, Consumer<E> setter) {
        return addRenderableWidget(Button.builder(enumLabel(key, getter.get()), button -> {
            setter.accept(values[(getter.get().ordinal() + 1) % values.length]);
            button.setMessage(enumLabel(key, getter.get()));
            refresh();
        }).bounds(x, y, COLUMN_WIDTH, ROW_HEIGHT).build());
    }

    private static <E extends Enum<E>> Component enumLabel(String key, E value) {
        return Component.translatable("lyricsmod.menu." + key)
                .append(": ")
                .append(Component.translatable("lyricsmod.menu." + key + "." + value.name().toLowerCase(Locale.ROOT)));
    }

    private ValueSlider addSlider(int x, int y, String key, double min, double max, double step,
                                  DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<String> format) {
        return addRenderableWidget(new ValueSlider(x, y, key, min, max, step, getter, setter, format));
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

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // Nessuno sfondo: serve vedere il risultato sul gioco.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        engine.requestPreview();
        if (page == Page.POSITION && scatterMode()) {
            drawSpreadGuide(graphics);
        }
        super.extractRenderState(graphics, mouseX, mouseY, a);
        graphics.centeredText(this.font, this.title, this.width / 2, 8, 0xFFFFFFFF);
        graphics.centeredText(this.font, engine.statusLine(), this.width / 2, 20, 0xFFB8B8B8);
    }

    /** Riquadro della zona in cui possono comparire le parole. */
    private void drawSpreadGuide(GuiGraphicsExtractor graphics) {
        float centerX = this.width * (0.5f + config.spreadX);
        float centerY = this.height * (0.5f - config.spreadY - verticalLift());
        int x0 = Math.round(centerX - this.width * config.spreadWidth / 2f);
        int x1 = Math.round(centerX + this.width * config.spreadWidth / 2f);
        int y0 = Math.round(centerY - this.height * config.spreadHeight / 2f);
        int y1 = Math.round(centerY + this.height * config.spreadHeight / 2f);
        graphics.fill(x0, y0, x1, y0 + 1, GUIDE_COLOR);
        graphics.fill(x0, y1 - 1, x1, y1, GUIDE_COLOR);
        graphics.fill(x0, y0, x0 + 1, y1, GUIDE_COLOR);
        graphics.fill(x1 - 1, y0, x1, y1, GUIDE_COLOR);
    }

    /** Lo spostamento di "Altezza" in blocchi, come frazione dello schermo (visuale standard alta 1,4 volte la distanza). */
    private float verticalLift() {
        return config.distance > 0 ? config.height / (config.distance * 1.4f) : 0f;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        config.save();
        super.onClose();
    }

    private static final class ValueSlider extends AbstractSliderButton {
        private final String key;
        private final double min;
        private final double max;
        private final double step;
        private final DoubleConsumer setter;
        private final DoubleFunction<String> format;
        private double current;

        ValueSlider(int x, int y, String key, double min, double max, double step,
                    DoubleSupplier getter, DoubleConsumer setter, DoubleFunction<String> format) {
            super(x, y, COLUMN_WIDTH, ROW_HEIGHT, Component.empty(), Math.max(0, Math.min(1, (getter.getAsDouble() - min) / (max - min))));
            this.key = key;
            this.min = min;
            this.max = max;
            this.step = step;
            this.setter = setter;
            this.format = format;
            this.current = getter.getAsDouble();
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("lyricsmod.menu." + key).append(": " + format.apply(current)));
        }

        @Override
        protected void applyValue() {
            current = Math.round((min + value * (max - min)) / step) * step;
            setter.accept(current);
        }
    }
}

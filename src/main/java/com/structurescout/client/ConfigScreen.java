package com.structurescout.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * In-game options menu, opened with /scout. Built only from plain buttons so it depends on
 * as little game API as possible. Every change is applied and saved immediately.
 */
final class ConfigScreen extends Screen {
    private static final String[] PAGES = {"Size & Position", "Style", "Colors", "Display", "Scan"};

    private static final String[] PALETTE = {"#FFFFFF", "#E8E8E8", "#8A8F98", "#202020", "#000000",
            "#FFD866", "#FFAA00", "#55FFFF", "#55FF55", "#FF5555", "#FF77FF", "#5599FF"};
    private static final String[] PALETTE_NAMES = {"White", "Light gray", "Gray", "Dark gray", "Black",
            "Gold", "Orange", "Aqua", "Green", "Red", "Pink", "Blue"};

    private static final int ROW_W = 276;
    private static final int ROW_H = 20;
    private static final int ROW_STEP = 24;

    private static int rememberedPage;

    private int page = rememberedPage;
    private final List<Runnable> refreshers = new ArrayList<>();

    ConfigScreen() {
        super(Component.literal("Trial Analyze"));
    }

    @Override
    protected void init() {
        refreshers.clear();
        int cx = this.width / 2;

        // header label (a disabled button, so no custom rendering is needed)
        Button title = Button.builder(Component.literal("Trial Analyze – HUD options"), b -> { })
                .bounds(cx - 110, 4, 220, 16).build();
        title.active = false;
        addRenderableWidget(title);

        // page tabs
        int tw = 88, gap = 4;
        int total = PAGES.length * tw + (PAGES.length - 1) * gap;
        int x0 = cx - total / 2;
        for (int i = 0; i < PAGES.length; i++) {
            final int idx = i;
            Button tab = Button.builder(Component.literal(PAGES[i]), b -> {
                rememberedPage = idx;
                page = idx;
                rebuildWidgets();
            }).bounds(x0 + i * (tw + gap), 24, tw, 18).build();
            tab.active = i != page;
            addRenderableWidget(tab);
        }

        int y = 52;
        switch (page) {
            case 0 -> {
                toggle(y, "HUD", () -> ScoutConfig.get().enabled, v -> ScoutConfig.get().enabled = v); y += ROW_STEP;
                stepper(y, "Size", () -> ScoutConfig.get().scale, v -> ScoutConfig.get().scale = (float) (Math.round(v * 100) / 100.0),
                        0.05, 0.25, false, "x"); y += ROW_STEP;
                cycle(y, "Anchor", ScoutConfig.Anchor.class, () -> ScoutConfig.get().anchor, v -> ScoutConfig.get().anchor = v); y += ROW_STEP;
                stepper(y, "Offset X", () -> ScoutConfig.get().offsetX, v -> ScoutConfig.get().offsetX = (int) v, 1, 10, true, ""); y += ROW_STEP;
                stepper(y, "Offset Y", () -> ScoutConfig.get().offsetY, v -> ScoutConfig.get().offsetY = (int) v, 1, 10, true, "");
            }
            case 1 -> {
                cycle(y, "Layout", ScoutConfig.Layout.class, () -> ScoutConfig.get().layout, v -> ScoutConfig.get().layout = v); y += ROW_STEP;
                cycle(y, "Accent", ScoutConfig.Accent.class, () -> ScoutConfig.get().accent, v -> ScoutConfig.get().accent = v); y += ROW_STEP;
                stepper(y, "Accent thickness", () -> ScoutConfig.get().accentThickness, v -> ScoutConfig.get().accentThickness = (int) v, 1, 1, true, ""); y += ROW_STEP;
                stepper(y, "Padding", () -> ScoutConfig.get().padding, v -> ScoutConfig.get().padding = (int) v, 1, 2, true, ""); y += ROW_STEP;
                stepper(y, "Line spacing", () -> ScoutConfig.get().lineSpacing, v -> ScoutConfig.get().lineSpacing = (int) v, 1, 2, true, ""); y += ROW_STEP;
                toggle(y, "Background", () -> ScoutConfig.get().showBackground, v -> ScoutConfig.get().showBackground = v); y += ROW_STEP;
                stepper(y, "Background opacity", () -> ScoutConfig.get().backgroundOpacity, v -> ScoutConfig.get().backgroundOpacity = (int) v, 5, 25, true, "%"); y += ROW_STEP;
                toggle(y, "Text shadow", () -> ScoutConfig.get().textShadow, v -> ScoutConfig.get().textShadow = v);
            }
            case 2 -> {
                color(y, "Structure names", () -> ScoutConfig.get().structureColor, v -> ScoutConfig.get().structureColor = v); y += ROW_STEP;
                color(y, "Spawner / vault text", () -> ScoutConfig.get().textColor, v -> ScoutConfig.get().textColor = v); y += ROW_STEP;
                color(y, "Info line", () -> ScoutConfig.get().infoColor, v -> ScoutConfig.get().infoColor = v); y += ROW_STEP;
                color(y, "Background", () -> ScoutConfig.get().backgroundColor, v -> ScoutConfig.get().backgroundColor = v); y += ROW_STEP;
                color(y, "Accent", () -> ScoutConfig.get().accentColor, v -> ScoutConfig.get().accentColor = v); y += ROW_STEP;
                Button hint = Button.builder(Component.literal("Exact color: /scout set <option> #RRGGBB"), b -> { })
                        .bounds(cx - ROW_W / 2, y + 4, ROW_W, ROW_H).build();
                hint.active = false;
                addRenderableWidget(hint);
            }
            case 3 -> {
                toggle(y, "Icons", () -> ScoutConfig.get().showIcons, v -> ScoutConfig.get().showIcons = v); y += ROW_STEP;
                stepper(y, "Icon size", () -> ScoutConfig.get().iconSize, v -> ScoutConfig.get().iconSize = (int) v, 1, 2, true, ""); y += ROW_STEP;
                toggle(y, "Show spawners", () -> ScoutConfig.get().showSpawners, v -> ScoutConfig.get().showSpawners = v); y += ROW_STEP;
                toggle(y, "Show vaults", () -> ScoutConfig.get().showVaults, v -> ScoutConfig.get().showVaults = v); y += ROW_STEP;
                toggle(y, "Show range line", () -> ScoutConfig.get().showRangeLine, v -> ScoutConfig.get().showRangeLine = v); y += ROW_STEP;
                toggle(y, "Show spawner mobs", () -> ScoutConfig.get().showMobs, v -> ScoutConfig.get().showMobs = v); y += ROW_STEP;
                toggle(y, "Group mobs by category", () -> ScoutConfig.get().mobsByCategory, v -> ScoutConfig.get().mobsByCategory = v);
            }
            default -> {
                stepper(y, "Scan radius (chunks)", () -> ScoutConfig.get().scanRadiusChunks, v -> ScoutConfig.get().scanRadiusChunks = (int) v, 1, 4, true, ""); y += ROW_STEP;
                stepper(y, "Link distance (blocks)", () -> ScoutConfig.get().linkDistance, v -> ScoutConfig.get().linkDistance = (int) v, 4, 16, true, ""); y += ROW_STEP;
                int half = (ROW_W - 4) / 2;
                addRenderableWidget(Button.builder(Component.literal("Forget scanned data"), b -> Scanner.reset())
                        .bounds(cx - ROW_W / 2, y, half, ROW_H).build());
                addRenderableWidget(Button.builder(Component.literal("Reset all options"), b -> {
                    ScoutConfig.resetToDefaults();
                    refreshAll();
                }).bounds(cx - ROW_W / 2 + half + 4, y, half, ROW_H).build());
            }
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(cx - 100, this.height - 28, 200, 20).build());
        refreshAll();
    }

    // ---- control builders ----

    private void toggle(int y, String label, Supplier<Boolean> get, Consumer<Boolean> set) {
        Button b = Button.builder(Component.empty(), btn -> {
            set.accept(!get.get());
            ScoutConfig.apply();
            refreshAll();
        }).bounds(this.width / 2 - ROW_W / 2, y, ROW_W, ROW_H).build();
        addRenderableWidget(b);
        refreshers.add(() -> b.setMessage(Component.literal(label + ": " + (get.get() ? "ON" : "OFF"))));
    }

    private <E extends Enum<E>> void cycle(int y, String label, Class<E> type, Supplier<E> get, Consumer<E> set) {
        Button b = Button.builder(Component.empty(), btn -> {
            E[] all = type.getEnumConstants();
            set.accept(all[(get.get().ordinal() + 1) % all.length]);
            ScoutConfig.apply();
            refreshAll();
        }).bounds(this.width / 2 - ROW_W / 2, y, ROW_W, ROW_H).build();
        addRenderableWidget(b);
        refreshers.add(() -> b.setMessage(Component.literal(label + ": " + get.get().name().toLowerCase(Locale.ROOT).replace('_', ' '))));
    }

    private void color(int y, String label, Supplier<String> get, Consumer<String> set) {
        Button b = Button.builder(Component.empty(), btn -> {
            int i = paletteIndex(get.get());
            set.accept(PALETTE[(i + 1) % PALETTE.length]);   // i = -1 (custom) -> first preset
            ScoutConfig.apply();
            refreshAll();
        }).bounds(this.width / 2 - ROW_W / 2, y, ROW_W, ROW_H).build();
        addRenderableWidget(b);
        refreshers.add(() -> {
            String v = get.get();
            int i = paletteIndex(v);
            b.setMessage(Component.literal(label + ": " + (i >= 0 ? PALETTE_NAMES[i] : "Custom") + " (" + v + ")"));
        });
    }

    private static int paletteIndex(String hex) {
        for (int i = 0; i < PALETTE.length; i++) if (PALETTE[i].equalsIgnoreCase(hex)) return i;
        return -1;
    }

    /** Row of [<<] [<] [label: value] [>] [>>]. */
    private void stepper(int y, String label, DoubleSupplier get, DoubleConsumer set,
                         double small, double big, boolean isInt, String suffix) {
        int x0 = this.width / 2 - ROW_W / 2;
        int bw = 30, gap = 4, mid = ROW_W - 4 * bw - 4 * gap;
        step(x0, y, bw, "<<", -big, get, set);
        step(x0 + bw + gap, y, bw, "<", -small, get, set);
        Button m = Button.builder(Component.empty(), b -> { }).bounds(x0 + 2 * (bw + gap), y, mid, ROW_H).build();
        m.active = false;
        addRenderableWidget(m);
        step(x0 + 2 * (bw + gap) + mid + gap, y, bw, ">", small, get, set);
        step(x0 + 3 * (bw + gap) + mid + gap, y, bw, ">>", big, get, set);
        refreshers.add(() -> {
            double v = get.getAsDouble();
            String s = isInt ? String.valueOf((long) Math.round(v)) : String.format(Locale.ROOT, "%.2f", v);
            m.setMessage(Component.literal(label + ": " + s + suffix));
        });
    }

    private void step(int x, int y, int w, String text, double delta, DoubleSupplier get, DoubleConsumer set) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> {
            set.accept(get.getAsDouble() + delta);
            ScoutConfig.apply();   // clamps to the valid range and saves
            refreshAll();
        }).bounds(x, y, w, ROW_H).build());
    }

    private void refreshAll() {
        for (Runnable r : refreshers) r.run();
    }

    // ---- opening the screen ----

    /** Opens the menu. Uses reflection because setScreen moved between Minecraft and Gui in recent versions. */
    static void open(Minecraft mc) {
        Screen screen = new ConfigScreen();
        try {
            if (invokeSetScreen(mc, screen)) return;
            Object gui = null;
            try {
                java.lang.reflect.Field f = Minecraft.class.getDeclaredField("gui");
                f.setAccessible(true);
                gui = f.get(mc);
            } catch (ReflectiveOperationException ignored) {}
            if (gui != null && invokeSetScreen(gui, screen)) return;
            StructureScoutClient.LOG.warn("Could not find setScreen; options menu not opened");
        } catch (Throwable t) {
            StructureScoutClient.LOG.warn("Could not open options menu", t);
        }
    }

    private static boolean invokeSetScreen(Object owner, Screen screen) throws ReflectiveOperationException {
        for (java.lang.reflect.Method m : owner.getClass().getMethods()) {
            if (!m.getName().equals("setScreen") || m.getParameterCount() != 1) continue;
            if (!m.getParameterTypes()[0].isAssignableFrom(screen.getClass())) continue;
            m.invoke(owner, screen);
            return true;
        }
        return false;
    }
}

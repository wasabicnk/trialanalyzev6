package com.structurescout.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

final class HudRenderer {
    private static boolean failed;

    private HudRenderer() {}

    private static final Identifier ICON_SPAWNER = StructureScoutClient.id("textures/gui/spawner.png");
    private static final Identifier ICON_VAULT = StructureScoutClient.id("textures/gui/vault.png");
    private static final Identifier ICON_OMINOUS = StructureScoutClient.id("textures/gui/ominous.png");
    private static final int ICON_TEX = 16;      // icon textures are 16x16
    private static final int ICON_GAP = 2;       // space between icon and its text
    private static final int SEG_GAP = 6;        // space between segments on one line

    /** One piece of a line: optional icon followed by text. */
    private record Seg(String text, Identifier icon, int color) {}

    private record Line(List<Seg> segs) {
        static Line of(Seg... s) { return new Line(new ArrayList<>(List.of(s))); }
    }

    private static void addMobLines(List<Line> lines, Info info, boolean byCategory, String ge, int color, int dim) {
        if (info.mobs.isEmpty() && info.unknownSpawners == 0) return;
        java.util.Map<String, List<Info.MobStat>> groups = new java.util.LinkedHashMap<>();
        for (Info.MobStat m : info.mobs) groups.computeIfAbsent(byCategory ? m.category() : m.name(), k -> new ArrayList<>()).add(m);
        for (java.util.Map.Entry<String, List<Info.MobStat>> e : groups.entrySet()) {
            int total = 0, om = 0;
            StringBuilder detail = new StringBuilder();
            for (Info.MobStat m : e.getValue()) {
                total += m.total(); om += m.ominous();
                if (byCategory) { if (detail.length() > 0) detail.append(", "); detail.append(m.name()).append(' ').append(m.total()); }
            }
            String t = " - " + e.getKey() + ": " + ge + total + (om > 0 ? " (" + om + " ominous)" : "")
                    + (byCategory ? " [" + detail + "]" : "");
            lines.add(Line.of(new Seg(t, null, color)));
        }
        if (info.unknownSpawners > 0)
            lines.add(Line.of(new Seg(" - Unknown: " + info.unknownSpawners + " (not seen yet)", null, dim)));
    }

    static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        if (failed) return;
        try {
            ScoutConfig cfg = ScoutConfig.get();
            Minecraft mc = Minecraft.getInstance();
            if (!cfg.enabled || mc.level == null) return;
            Info info = Scanner.info();
            if (info == null) return;

            int structureColor = ScoutConfig.color(cfg.structureColor, 0xFFFFD866);
            int textColor = ScoutConfig.color(cfg.textColor, 0xFFE8E8E8);
            int infoColor = ScoutConfig.color(cfg.infoColor, 0xFF8A8F98);

            boolean icons = cfg.showIcons;
            Font font = mc.font;
            List<Line> lines = new ArrayList<>();
            boolean compact = cfg.layout == ScoutConfig.Layout.COMPACT;

            if (compact) {
                lines.add(Line.of(new Seg(String.join(", ", info.structures), null, structureColor)));
            } else {
                for (String st : info.structures) lines.add(Line.of(new Seg(st, null, structureColor)));
            }

            if (info.trial) {
                String ge = info.complete ? "" : "\u2265 ";   // "\u2265 " when some chunks are not loaded yet
                Line spLine = null, vaLine = null;
                if (cfg.showSpawners) {
                    spLine = countLine("Trial Spawners: " + ge + info.spawners, ICON_SPAWNER,
                            info.ominousSpawners, icons, textColor);
                }
                if (cfg.showVaults) {
                    vaLine = countLine("Vaults: " + ge + info.vaults, ICON_VAULT,
                            info.ominousVaults, icons, textColor);
                }
                if (compact && spLine != null && vaLine != null) {
                    spLine.segs().addAll(vaLine.segs());
                    lines.add(spLine);
                } else {
                    if (spLine != null) lines.add(spLine);
                    if (vaLine != null) lines.add(vaLine);
                }
                if (cfg.showSpawners && cfg.showMobs) addMobLines(lines, info, cfg.mobsByCategory, ge, textColor, infoColor);
                if (cfg.showRangeLine && info.rangeX > 0) {
                    String r = "Range: " + (info.exact ? "" : "~") + info.rangeX + "x" + info.rangeY + "x" + info.rangeZ
                            + " blocks | Scan: " + info.scanChunks + " chunks"
                            + (info.complete ? "" : " (not fully loaded)");
                    lines.add(Line.of(new Seg(r, null, infoColor)));
                }
            }

            int iconSize = cfg.iconSize;
            int pad = cfg.padding;
            int w = 0, contentH = 0;
            int[] lineH = new int[lines.size()];
            for (int i = 0; i < lines.size(); i++) {
                Line l = lines.get(i);
                int lw = 0;
                boolean hasIcon = false;
                for (int k = 0; k < l.segs().size(); k++) {
                    Seg sg = l.segs().get(k);
                    if (k > 0) lw += SEG_GAP;
                    if (sg.icon() != null && icons) { lw += iconSize + ICON_GAP; hasIcon = true; }
                    lw += font.width(sg.text());
                }
                w = Math.max(w, lw);
                lineH[i] = hasIcon ? Math.max(9, iconSize) : 9;
                contentH += lineH[i] + (i > 0 ? cfg.lineSpacing : 0);
            }
            int bw = w + pad * 2;
            int bh = contentH + pad * 2;
            if (cfg.accent == ScoutConfig.Accent.LEFT) bw += cfg.accentThickness;
            if (cfg.accent == ScoutConfig.Accent.TOP || cfg.accent == ScoutConfig.Accent.BOTTOM) bh += cfg.accentThickness;

            float s = cfg.scale;
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            float pw = bw * s, ph = bh * s;   // size on screen after scaling

            float px, py;
            switch (cfg.anchor) {
                case TOP_LEFT, MIDDLE_LEFT, BOTTOM_LEFT -> px = cfg.offsetX;
                case TOP_CENTER, BOTTOM_CENTER -> px = (sw - pw) / 2f + cfg.offsetX;
                default -> px = sw - pw - cfg.offsetX;      // *_RIGHT
            }
            switch (cfg.anchor) {
                case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> py = cfg.offsetY;
                case MIDDLE_LEFT, MIDDLE_RIGHT -> py = (sh - ph) / 2f + cfg.offsetY;
                default -> py = sh - ph - cfg.offsetY;      // BOTTOM_*
            }

            g.pose().pushMatrix();
            try {
                g.pose().translate(px, py);
                g.pose().scale(s, s);

                // from here on, coordinates are local (0,0 = top-left of the box)
                if (cfg.showBackground) {
                    int alpha = Math.round(cfg.backgroundOpacity * 2.55f) & 0xFF;
                    int bg = (alpha << 24) | (ScoutConfig.color(cfg.backgroundColor, 0xFF000000) & 0x00FFFFFF);
                    g.fill(0, 0, bw, bh, bg);
                }

                int accentColor = ScoutConfig.color(cfg.accentColor, 0xFFFFD866);
                int t = cfg.accentThickness;
                switch (cfg.accent) {
                    case LEFT -> g.fill(0, 0, t, bh, accentColor);
                    case TOP -> g.fill(0, 0, bw, t, accentColor);
                    case BOTTOM -> g.fill(0, bh - t, bw, bh, accentColor);
                    case BORDER -> {
                        g.fill(0, 0, bw, t, accentColor);
                        g.fill(0, bh - t, bw, bh, accentColor);
                        g.fill(0, 0, t, bh, accentColor);
                        g.fill(bw - t, 0, bw, bh, accentColor);
                    }
                    default -> { }
                }

                int tx = pad + (cfg.accent == ScoutConfig.Accent.LEFT ? cfg.accentThickness : 0);
                int ty = pad + (cfg.accent == ScoutConfig.Accent.TOP ? cfg.accentThickness : 0);
                for (int i = 0; i < lines.size(); i++) {
                    Line l = lines.get(i);
                    int x = tx;
                    int h = lineH[i];
                    for (int k = 0; k < l.segs().size(); k++) {
                        Seg sg = l.segs().get(k);
                        if (k > 0) x += SEG_GAP;
                        if (sg.icon() != null && icons) {
                            drawIcon(g, sg.icon(), x, ty + (h - iconSize) / 2, iconSize);
                            x += iconSize + ICON_GAP;
                        }
                        g.text(font, sg.text(), x, ty + (h - 9) / 2, sg.color(), cfg.textShadow);
                        x += font.width(sg.text());
                    }
                    ty += h + cfg.lineSpacing;
                }
            } finally {
                g.pose().popMatrix();
            }
        } catch (Throwable t) {
            failed = true; // render error -> disable the HUD instead of crashing the game
            StructureScoutClient.LOG.error("HUD render failed, overlay disabled until restart", t);
        }
    }

    /** "<icon> text" plus, when there are ominous ones, "<ominous icon> N" (or "(Ominous: N)" without icons). */
    private static Line countLine(String text, Identifier icon, int ominous, boolean icons, int color) {
        if (ominous <= 0) return Line.of(new Seg(text, icon, color));
        if (!icons) return Line.of(new Seg(text + " (Ominous: " + ominous + ")", icon, color));
        return Line.of(new Seg(text, icon, color), new Seg(String.valueOf(ominous), ICON_OMINOUS, color));
    }

    /** Draws a 16x16 texture scaled to size x size at (x, y) in the current (already translated) space. */
    private static void drawIcon(GuiGraphicsExtractor g, Identifier tex, int x, int y, int size) {
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, y);
            float k = size / (float) ICON_TEX;
            g.pose().scale(k, k);
            g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0f, 0f, ICON_TEX, ICON_TEX, ICON_TEX, ICON_TEX);
        } finally {
            g.pose().popMatrix();
        }
    }
}

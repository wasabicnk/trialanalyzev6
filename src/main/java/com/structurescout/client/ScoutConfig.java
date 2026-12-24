package com.structurescout.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Config file: .minecraft/config/structurescout.json
 * The file is re-read automatically while the game is running, so edits apply live.
 */
public class ScoutConfig {
    public enum Anchor { TOP_LEFT, TOP_CENTER, TOP_RIGHT, MIDDLE_LEFT, MIDDLE_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT }
    public enum Layout { DETAILED, COMPACT }
    public enum Accent { NONE, LEFT, TOP, BOTTOM, BORDER }

    // ---- General ----
    public boolean enabled = true;

    // ---- Size & position ----
    public float scale = 1.0f;          // 0.25 - 6.0
    public Anchor anchor = Anchor.TOP_LEFT;
    public int offsetX = 6;             // distance from the anchored screen edge (GUI pixels)
    public int offsetY = 6;

    // ---- Style ----
    public Layout layout = Layout.DETAILED;   // DETAILED = one line per item, COMPACT = fewer lines
    public int padding = 4;                   // 0 - 16
    public int lineSpacing = 1;               // extra pixels between lines, 0 - 10
    public boolean showBackground = true;
    public int backgroundOpacity = 56;        // percent, 0 - 100
    public String backgroundColor = "#000000";
    public Accent accent = Accent.LEFT;
    public String accentColor = "#FFD866";
    public int accentThickness = 2;           // 1 - 6
    public boolean textShadow = true;
    public String structureColor = "#FFD866"; // structure names
    public String textColor = "#E8E8E8";      // spawner / vault lines
    public String infoColor = "#8A8F98";      // source / status line

    // ---- What to show ----
    public boolean showSpawners = true;
    public boolean showVaults = true;
    public boolean showRangeLine = true;      // "Range: 61x21x61 blocks" line
    public boolean showMobs = true;           // classify mobs of the trial spawners
    public boolean mobsByCategory = true;     // true = group by Ranged/Melee/..., false = one entry per mob
    public boolean showIcons = true;
    public int iconSize = 10;                 // 6 - 24 GUI pixels

    // ---- Scanning ----
    public int scanRadiusChunks = 8;    // 2 - 16
    public int linkDistance = 40;       // 16 - 96, used to group spawners/vaults into one chamber when estimating

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ScoutConfig inst = new ScoutConfig();
    private static long lastModified = -1;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("structurescout.json"); }

    public static ScoutConfig get() { return inst; }

    public static void load() {
        try {
            if (Files.exists(file())) {
                try (Reader r = Files.newBufferedReader(file())) {
                    ScoutConfig c = GSON.fromJson(r, ScoutConfig.class);
                    if (c != null) inst = c;
                }
            }
        } catch (Exception e) {
            StructureScoutClient.LOG.warn("Could not read config, using defaults: {}", e.toString());
            inst = new ScoutConfig();
        }
        inst.sanitize();
        save(); // rewrites the file so new options appear in it
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(file())) {
            GSON.toJson(inst, w);
        } catch (Exception ignored) {}
        lastModified = modifiedTime();
    }

    /** Called periodically: reloads the file if it was edited while the game is running. */
    public static void reloadIfChanged() {
        long m = modifiedTime();
        if (m == lastModified) return;
        lastModified = m;
        try {
            if (!Files.exists(file())) return;
            try (Reader r = Files.newBufferedReader(file())) {
                ScoutConfig c = GSON.fromJson(r, ScoutConfig.class);
                if (c != null) { c.sanitize(); inst = c; }
            }
        } catch (Exception e) {
            // half-saved or invalid JSON: keep the current settings
        }
    }

    private static long modifiedTime() {
        try { return Files.getLastModifiedTime(file()).toMillis(); } catch (Exception e) { return -1; }
    }

    /** Clamps all values into their valid range and saves the file. Used by the /scout command. */
    public static void apply() { inst.sanitize(); save(); }

    /** Restores every option to its default and saves. */
    public static void resetToDefaults() { inst = new ScoutConfig(); save(); }

    private void sanitize() {
        scale = clamp(scale, 0.25f, 6.0f);
        offsetX = clamp(offsetX, -2000, 2000);
        offsetY = clamp(offsetY, -2000, 2000);
        padding = clamp(padding, 0, 16);
        lineSpacing = clamp(lineSpacing, 0, 10);
        backgroundOpacity = clamp(backgroundOpacity, 0, 100);
        accentThickness = clamp(accentThickness, 1, 6);
        iconSize = clamp(iconSize, 6, 24);
        scanRadiusChunks = clamp(scanRadiusChunks, 2, 16);
        linkDistance = clamp(linkDistance, 16, 96);
        if (anchor == null) anchor = Anchor.TOP_LEFT;
        if (layout == null) layout = Layout.DETAILED;
        if (accent == null) accent = Accent.LEFT;
        if (backgroundColor == null) backgroundColor = "#000000";
        if (accentColor == null) accentColor = "#FFD866";
        if (structureColor == null) structureColor = "#FFD866";
        if (textColor == null) textColor = "#E8E8E8";
        if (infoColor == null) infoColor = "#8A8F98";
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static float clamp(float v, float lo, float hi) {
        if (Float.isNaN(v)) return lo;
        return Math.max(lo, Math.min(hi, v));
    }

    /** Parses "#RRGGBB" (or "RRGGBB") into an opaque ARGB int; returns fallback when invalid. */
    public static int color(String hex, int fallback) {
        try {
            String s = hex.trim();
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() != 6) return fallback;
            return 0xFF000000 | Integer.parseInt(s, 16);
        } catch (Exception e) {
            return fallback;
        }
    }
}

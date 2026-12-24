package com.structurescout.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handles the client-side "/scout" chat command. The command is intercepted before it is sent,
 * so it works on any server and in singleplayer. (No tab-completion.)
 */
final class ScoutCommand {
    private static final String P = "§6[Trial Analyze] §r";   // gold prefix

    /** Set when the menu should open; picked up on the next client tick (after the chat screen has closed). */
    static volatile boolean pendingOpen;

    private ScoutCommand() {}

    /** @return true if the chat input should still be sent to the server, false if we handled it. */
    static boolean allowSend(String command) {
        String c = command.trim();
        if (!c.equalsIgnoreCase("scout") && !c.toLowerCase(Locale.ROOT).startsWith("scout ")) return true;
        try {
            run(c.length() > 5 ? c.substring(5).trim() : "");
        } catch (Throwable t) {
            msg("§cCommand failed: " + t);
            StructureScoutClient.LOG.warn("Command error", t);
        }
        return false;
    }

    private static void run(String line) {
        String[] a = line.isEmpty() ? new String[0] : line.split("\\s+");
        String sub = a.length == 0 ? "menu" : a[0].toLowerCase(Locale.ROOT);
        ScoutConfig cfg = ScoutConfig.get();

        switch (sub) {
            case "menu", "gui", "config", "options", "settings" -> { pendingOpen = true; }
            case "help", "?" -> help();
            case "toggle" -> { cfg.enabled = !cfg.enabled; ScoutConfig.apply(); msg("HUD " + onOff(cfg.enabled)); }
            case "on" -> { cfg.enabled = true; ScoutConfig.apply(); msg("HUD " + onOff(true)); }
            case "off" -> { cfg.enabled = false; ScoutConfig.apply(); msg("HUD " + onOff(false)); }
            case "rescan" -> { Scanner.reset(); msg("Scanned data cleared."); }
            case "reset" -> { ScoutConfig.resetToDefaults(); msg("All options reset to defaults."); }
            case "size", "scale" -> size(a);
            case "pos", "position", "anchor" -> pos(a);
            case "offset" -> offset(a);
            case "list" -> list();
            case "get" -> {
                if (a.length < 2) { msg("Usage: /scout get <option>"); return; }
                Field f = find(a[1]);
                if (f == null) { msg("Unknown option '" + a[1] + "'. Use /scout list."); return; }
                msg(f.getName() + " = " + value(f));
            }
            case "set" -> {
                if (a.length < 3) { msg("Usage: /scout set <option> <value>"); return; }
                set(a[1], String.join(" ", java.util.Arrays.copyOfRange(a, 2, a.length)));
            }
            default -> {
                // shortcut: /scout <option> <value>  (e.g. /scout opacity 40)
                if (a.length >= 2 && find(a[0]) != null) set(a[0], String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)));
                else msg("Unknown command. Use /scout help.");
            }
        }
    }

    // ---- /scout size ----
    private static void size(String[] a) {
        ScoutConfig cfg = ScoutConfig.get();
        if (a.length < 2) {
            msg("Size: " + fmt(cfg.scale) + "x (" + Math.round(cfg.scale * 100) + "%)");
            msg("Usage: /scout size <number | 150% | +0.1 | -0.1 | preset>");
            msg("Presets: tiny(0.5) small(0.75) normal(1) medium(1.25) large(1.5) huge(2) giant(3) max(6)");
            return;
        }
        String v = a[1].toLowerCase(Locale.ROOT);
        float target;
        switch (v) {
            case "tiny" -> target = 0.5f;
            case "small" -> target = 0.75f;
            case "normal", "default" -> target = 1.0f;
            case "medium" -> target = 1.25f;
            case "large" -> target = 1.5f;
            case "huge" -> target = 2.0f;
            case "giant" -> target = 3.0f;
            case "max" -> target = 6.0f;
            default -> {
                try {
                    if (v.endsWith("%")) {
                        String num = v.substring(0, v.length() - 1);
                        float p = Float.parseFloat(num);
                        target = (num.startsWith("+") || num.startsWith("-")) ? cfg.scale * (1 + p / 100f) : p / 100f;
                    } else if (v.startsWith("+") || v.startsWith("-")) {
                        target = cfg.scale + Float.parseFloat(v);
                    } else {
                        target = Float.parseFloat(v);
                    }
                } catch (NumberFormatException e) {
                    msg("§cInvalid size '" + a[1] + "'. Try /scout size 1.5, 150%, +0.1 or a preset.");
                    return;
                }
            }
        }
        cfg.scale = target;
        ScoutConfig.apply();
        msg("Size set to " + fmt(ScoutConfig.get().scale) + "x (range 0.25 - 6).");
    }

    // ---- /scout pos ----
    private static void pos(String[] a) {
        ScoutConfig cfg = ScoutConfig.get();
        if (a.length < 2) {
            msg("Position: " + cfg.anchor + " offset " + cfg.offsetX + ", " + cfg.offsetY);
            msg("Usage: /scout pos <anchor> [x y]");
            msg("Anchors: " + anchors());
            return;
        }
        ScoutConfig.Anchor an = parseEnum(ScoutConfig.Anchor.class, a[1]);
        if (an == null) { msg("§cUnknown anchor '" + a[1] + "'. Anchors: " + anchors()); return; }
        cfg.anchor = an;
        if (a.length >= 4) {
            try { cfg.offsetX = Integer.parseInt(a[2]); cfg.offsetY = Integer.parseInt(a[3]); }
            catch (NumberFormatException e) { msg("§cOffsets must be whole numbers."); return; }
        }
        ScoutConfig.apply();
        msg("Position: " + cfg.anchor + " offset " + cfg.offsetX + ", " + cfg.offsetY);
    }

    private static void offset(String[] a) {
        if (a.length < 3) { msg("Usage: /scout offset <x> <y>"); return; }
        try {
            ScoutConfig cfg = ScoutConfig.get();
            cfg.offsetX = Integer.parseInt(a[1]);
            cfg.offsetY = Integer.parseInt(a[2]);
            ScoutConfig.apply();
            msg("Offset: " + cfg.offsetX + ", " + cfg.offsetY);
        } catch (NumberFormatException e) {
            msg("§cOffsets must be whole numbers.");
        }
    }

    // ---- generic set/get via reflection over ScoutConfig's public fields ----
    private static void set(String name, String raw) {
        Field f = find(name);
        if (f == null) { msg("§cUnknown option '" + name + "'. Use /scout list."); return; }
        ScoutConfig cfg = ScoutConfig.get();
        String v = raw.trim();
        try {
            Class<?> t = f.getType();
            if (t == boolean.class) {
                Boolean b = parseBool(v);
                if (b == null) { msg("§c" + f.getName() + " needs on/off."); return; }
                f.setBoolean(cfg, b);
            } else if (t == int.class) {
                f.setInt(cfg, Integer.parseInt(v));
            } else if (t == float.class) {
                f.setFloat(cfg, Float.parseFloat(v));
            } else if (t == String.class) {
                if (f.getName().endsWith("Color")) {
                    String hex = v.startsWith("#") ? v.substring(1) : v;
                    if (ScoutConfig.color("#" + hex, 0) == 0) { msg("§c" + f.getName() + " needs a color like #FFD866."); return; }
                    f.set(cfg, "#" + hex.toUpperCase(Locale.ROOT));
                } else f.set(cfg, v);
            } else if (t.isEnum()) {
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object e = parseEnum((Class) t, v);
                if (e == null) { msg("§c" + f.getName() + " must be one of: " + enumValues(t)); return; }
                f.set(cfg, e);
            } else {
                msg("§cCannot set " + f.getName());
                return;
            }
        } catch (NumberFormatException e) {
            msg("§c'" + v + "' is not a valid number for " + f.getName() + ".");
            return;
        } catch (IllegalAccessException e) {
            msg("§cCannot set " + f.getName());
            return;
        }
        ScoutConfig.apply();   // clamps to the valid range and saves
        msg(f.getName() + " = " + value(f));
    }

    private static void list() {
        msg("Options (use /scout set <option> <value>):");
        for (Field f : options()) {
            String extra = f.getType().isEnum() ? "  [" + enumValues(f.getType()) + "]" : "";
            msg(" §7" + f.getName() + " §f= " + value(f) + "§8" + extra);
        }
    }

    private static void help() {
        msg("Trial Analyze commands:");
        msg(" \u00a7e/scout \u00a77- open the options menu");
        msg(" §e/scout toggle|on|off §7- show or hide the HUD");
        msg(" §e/scout size <n|150%|+0.1|preset> §7- HUD size (0.25 - 6)");
        msg(" §e/scout pos <anchor> [x y] §7- move the HUD");
        msg(" §e/scout offset <x> <y> §7- fine-tune position");
        msg(" §e/scout set <option> <value> §7- change any option");
        msg(" §e/scout get <option> §7- show an option");
        msg(" §e/scout list §7- list all options");
        msg(" §e/scout rescan §7- forget scanned data");
        msg(" §e/scout reset §7- restore defaults");
        msg("Examples: /scout size 1.5 | /scout pos bottom_right 8 8 | /scout set layout compact");
    }

    // ---- helpers ----
    private static List<Field> options() {
        List<Field> out = new ArrayList<>();
        for (Field f : ScoutConfig.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            out.add(f);
        }
        return out;
    }

    private static Field find(String name) {
        String n = name.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
        for (Field f : options()) if (f.getName().toLowerCase(Locale.ROOT).equals(n)) return f;
        return null;
    }

    private static String value(Field f) {
        try {
            Object o = f.get(ScoutConfig.get());
            return o instanceof Float fl ? fmt(fl) : String.valueOf(o);
        } catch (IllegalAccessException e) { return "?"; }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String s) {
        String n = s.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (E e : cls.getEnumConstants()) if (e.name().equals(n)) return e;
        return null;
    }

    private static String enumValues(Class<?> cls) {
        StringBuilder sb = new StringBuilder();
        for (Object o : cls.getEnumConstants()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(((Enum<?>) o).name().toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    private static String anchors() { return enumValues(ScoutConfig.Anchor.class); }

    private static Boolean parseBool(String s) {
        String v = s.toLowerCase(Locale.ROOT);
        if (v.equals("on") || v.equals("true") || v.equals("yes") || v.equals("1") || v.equals("show")) return Boolean.TRUE;
        if (v.equals("off") || v.equals("false") || v.equals("no") || v.equals("0") || v.equals("hide")) return Boolean.FALSE;
        return null;
    }

    private static String onOff(boolean b) { return b ? "§aenabled" : "§cdisabled"; }

    private static String fmt(float f) {
        String s = String.format(Locale.ROOT, "%.2f", f);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    /** Prints a line in the local chat. Reflection is used because the message method was renamed in recent versions. */
    private static void msg(String text) {
        Minecraft mc = Minecraft.getInstance();
        Component c = Component.literal(P + text);
        try {
            Object[] owners = {mc.player, chatOf(mc)};
            for (Object owner : owners) {
                if (owner == null) continue;
                for (java.lang.reflect.Method m : owner.getClass().getMethods()) {
                    int n = m.getParameterCount();
                    Class<?>[] t = m.getParameterTypes();
                    String name = m.getName();
                    if (n == 1 && t[0].isAssignableFrom(Component.class)
                            && (name.equals("sendSystemMessage") || name.equals("addMessage"))) {
                        m.invoke(owner, c);
                        return;
                    }
                    if (n == 2 && name.equals("displayClientMessage") && t[0].isAssignableFrom(Component.class) && t[1] == boolean.class) {
                        m.invoke(owner, c, false);
                        return;
                    }
                }
            }
            StructureScoutClient.LOG.info("[chat] {}", text);
        } catch (Throwable t) {
            StructureScoutClient.LOG.warn("Could not print chat message: {}", t.toString());
        }
    }

    private static Object chatOf(Minecraft mc) {
        try {
            java.lang.reflect.Field f = Minecraft.class.getDeclaredField("gui");
            f.setAccessible(true);
            Object gui = f.get(mc);
            if (gui == null) return null;
            return gui.getClass().getMethod("getChat").invoke(gui);
        } catch (Throwable t) {
            return null;
        }
    }
}

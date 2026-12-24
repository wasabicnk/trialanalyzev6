package com.structurescout.client;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the mob a Trial Spawner is about to spawn from the data the server syncs to the client (via reflection, API-safe). */
final class MobReader {
    private static final Pattern ID = Pattern.compile("id\\s*:\\s*\"?([a-z0-9_.-]+:)?([a-z0-9_./-]+)\"?");
    private static final String[] NAMES = {"getUpdateTag", "saveCustomOnly", "saveWithoutMetadata", "saveWithFullMetadata"};
    private static boolean warned;

    private MobReader() {}

    /** Returns the mob path (e.g. "skeleton") or null when the client has no mob data for this spawner. */
    static String read(Level level, BlockEntity be) {
        try {
            Object tag = null;
            for (String n : NAMES) {
                for (Method m : be.getClass().getMethods()) {
                    if (!m.getName().equals(n) || m.getParameterCount() != 1) continue;
                    if (!m.getParameterTypes()[0].isInstance(level.registryAccess())) continue;
                    tag = m.invoke(be, level.registryAccess());
                    if (tag != null) break;
                }
                if (tag != null) break;
            }
            if (tag == null) return null;
            String s = tag.toString();
            int i = s.indexOf("spawn_data");
            if (i < 0) return null;
            Matcher m = ID.matcher(s.substring(i));
            while (m.find()) {
                String path = m.group(2);
                if (path.contains("spawner") || path.equals("entity")) continue;
                return path;
            }
        } catch (Throwable t) {
            if (!warned) { warned = true; StructureScoutClient.LOG.warn("Trial Analyze: cannot read spawner mob", t); }
        }
        return null;
    }

    static String category(String mob) {
        return switch (mob) {
            case "skeleton", "stray", "bogged" -> "Ranged";
            case "zombie", "husk", "zombie_villager", "drowned" -> "Melee";
            case "spider", "cave_spider", "silverfish", "slime" -> "Small melee";
            case "breeze" -> "Breeze";
            default -> "Other";
        };
    }
}

package com.structurescout.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.List;

/**
 * Singleplayer only: asks the integrated server (on the server thread) which structures the
 * player is standing in. Remote servers do not send this data to the client.
 */
final class StructureProbe {
    record Hit(String id, BoundingBox box) {}

    private static volatile List<Hit> latest = null;
    private static volatile boolean busy = false;

    private StructureProbe() {}

    static List<Hit> latest() { return latest; }

    static void clear() { latest = null; }

    static void request(Minecraft mc, ResourceKey<Level> dim, BlockPos pos) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) { latest = null; return; }
        if (busy) return;
        busy = true;
        server.execute(() -> {
            try {
                ServerLevel sl = server.getLevel(dim);
                if (sl == null) { latest = null; return; }
                Registry<Structure> reg = sl.registryAccess().lookupOrThrow(Registries.STRUCTURE);
                List<Hit> hits = new ArrayList<>();
                for (Structure s : reg) {
                    StructureStart start = sl.structureManager().getStructureWithPieceAt(pos, holder -> holder.value() == s);
                    if (start != null && start.isValid()) {
                        hits.add(new Hit(String.valueOf(reg.getKey(s)), start.getBoundingBox()));
                    }
                }
                latest = hits;
            } catch (Throwable t) {
                StructureScoutClient.LOG.warn("Structure probe failed: {}", t.toString());
                latest = null;
            } finally {
                busy = false;
            }
        });
    }
}

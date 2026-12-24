package com.structurescout.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.*;

final class Scanner {
    private record Mark(int x, int y, int z, boolean spawner, boolean ominous) {}

    /** chunkKey -> marks in that chunk. Kept after a chunk unloads so counts accumulate while you explore. */
    private static final Map<Long, List<Mark>> chunks = new HashMap<>();
    /** spawner position -> mob id seen on it. Persists across the per-second rebuild of marks. */
    private static final Map<Long, String> seenMob = new HashMap<>();
    private static ClientLevel lastLevel;
    private static int timer;
    private static volatile Info info;

    private Scanner() {}

    static Info info() { return info; }

    static void reset() { chunks.clear(); seenMob.clear(); info = null; StructureProbe.clear(); }

    static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) { if (lastLevel != null) { lastLevel = null; reset(); } return; }
        if (level != lastLevel) { reset(); lastLevel = level; }
        if (++timer % 20 != 0) return;

        BlockPos pos = mc.player.blockPosition();
        scan(level, pos);
        List<StructureProbe.Hit> hits = StructureProbe.latest();
        StructureProbe.request(mc, level.dimension(), pos);
        info = build(level, pos, hits);
    }

    private static void scan(ClientLevel level, BlockPos center) {
        int r = ScoutConfig.get().scanRadiusChunks;
        int pcx = center.getX() >> 4, pcz = center.getZ() >> 4;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = pcx + dx, cz = pcz + dz;
                LevelChunk ch = level.getChunk(cx, cz);
                if (ch == null || ch instanceof EmptyLevelChunk) continue; // not loaded -> keep old data
                List<Mark> found = null;
                for (BlockEntity be : ch.getBlockEntities().values()) {
                    BlockState st = be.getBlockState();
                    boolean spawner = st.is(Blocks.TRIAL_SPAWNER);
                    if (!spawner && !st.is(Blocks.VAULT)) continue;
                    boolean om = st.hasProperty(BlockStateProperties.OMINOUS) && st.getValue(BlockStateProperties.OMINOUS);
                    BlockPos p = be.getBlockPos();
                    if (found == null) found = new ArrayList<>();
                    if (spawner) {
                        String mob = MobReader.read(level, be);
                        if (mob != null) seenMob.put(p.asLong(), mob);
                    }
                    found.add(new Mark(p.getX(), p.getY(), p.getZ(), spawner, om));
                }
                long key = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
                if (found == null) chunks.remove(key); else chunks.put(key, found);
            }
        }
    }

    private static Info build(ClientLevel level, BlockPos p, List<StructureProbe.Hit> hits) {
        List<String> names = new ArrayList<>();
        BoundingBox trialBox = null;
        boolean exact = hits != null;

        if (hits != null) {
            for (StructureProbe.Hit h : hits) {
                names.add(pretty(h.id()));
                if (h.id().contains("trial_chambers")) trialBox = h.box();
            }
        }

        boolean trial = trialBox != null;
        if (!trial && !exact) {          // multiplayer: estimate from spawner/vault clusters
            trialBox = estimateChamber(p);
            if (trialBox != null) { trial = true; names.add("Trial Chambers (estimated)"); }
        }
        if (names.isEmpty()) return null;

        int sp = 0, osp = 0, va = 0, ova = 0, unknown = 0;
        Map<String, int[]> tally = new TreeMap<>();   // mob -> {total, ominous}
        boolean complete = true;
        int rx = 0, ry = 0, rz = 0;
        if (trial) {
            BoundingBox b = trialBox;
            rx = b.maxX() - b.minX() + 1; ry = b.maxY() - b.minY() + 1; rz = b.maxZ() - b.minZ() + 1;
            for (List<Mark> list : chunks.values()) for (Mark m : list) {
                if (m.x < b.minX() || m.x > b.maxX() || m.y < b.minY() || m.y > b.maxY() || m.z < b.minZ() || m.z > b.maxZ()) continue;
                if (m.spawner) {
                    sp++; if (m.ominous) osp++;
                    String mob = seenMob.get(BlockPos.asLong(m.x, m.y, m.z));
                    if (mob == null) unknown++;
                    else { int[] c = tally.computeIfAbsent(mob, k -> new int[2]); c[0]++; if (m.ominous) c[1]++; }
                } else { va++; if (m.ominous) ova++; }
            }
            complete = allLoaded(level, b);
        }
        return new Info(names, exact, trial, sp, osp, va, ova, rx, ry, rz, ScoutConfig.get().scanRadiusChunks, complete, stats(tally), unknown);
    }

    /** Groups spawners/vaults into clusters (single-linkage) and returns the padded bounding box of the cluster containing the player. */
    private static BoundingBox estimateChamber(BlockPos p) {
        List<Mark> all = new ArrayList<>();
        for (List<Mark> l : chunks.values()) all.addAll(l);
        int n = all.size();
        if (n == 0) return null;
        int link = ScoutConfig.get().linkDistance;
        int[] par = new int[n];
        for (int i = 0; i < n; i++) par[i] = i;
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
            Mark a = all.get(i), b = all.get(j);
            if (Math.abs(a.x - b.x) <= link && Math.abs(a.z - b.z) <= link && Math.abs(a.y - b.y) <= link) {
                int ra = find(par, i), rb = find(par, j);
                if (ra != rb) par[ra] = rb;
            }
        }
        Map<Integer, int[]> boxes = new HashMap<>();   // root -> {minX,minY,minZ,maxX,maxY,maxZ}
        for (int i = 0; i < n; i++) {
            Mark m = all.get(i);
            int[] b = boxes.computeIfAbsent(find(par, i),
                    k -> new int[]{m.x, m.y, m.z, m.x, m.y, m.z});
            b[0] = Math.min(b[0], m.x); b[1] = Math.min(b[1], m.y); b[2] = Math.min(b[2], m.z);
            b[3] = Math.max(b[3], m.x); b[4] = Math.max(b[4], m.y); b[5] = Math.max(b[5], m.z);
        }
        final int padH = 20, padV = 14;
        for (int[] b : boxes.values()) {
            if (p.getX() >= b[0] - padH && p.getX() <= b[3] + padH
                    && p.getY() >= b[1] - padV && p.getY() <= b[4] + padV
                    && p.getZ() >= b[2] - padH && p.getZ() <= b[5] + padH) {
                return new BoundingBox(b[0] - padH, b[1] - padV, b[2] - padH, b[3] + padH, b[4] + padV, b[5] + padH);
            }
        }
        return null;
    }

    private static int find(int[] par, int i) {
        while (par[i] != i) { par[i] = par[par[i]]; i = par[i]; }
        return i;
    }

    private static boolean allLoaded(ClientLevel level, BoundingBox b) {
        for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++)
            for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++)
                if (level.getChunk(cx, cz) instanceof EmptyLevelChunk) return false;
        return true;
    }

    private static List<Info.MobStat> stats(Map<String, int[]> tally) {
        List<Info.MobStat> out = new ArrayList<>();
        for (Map.Entry<String, int[]> e : tally.entrySet())
            out.add(new Info.MobStat(MobReader.category(e.getKey()), pretty(e.getKey()), e.getValue()[0], e.getValue()[1]));
        return out;
    }

    private static String pretty(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("[_/]")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}

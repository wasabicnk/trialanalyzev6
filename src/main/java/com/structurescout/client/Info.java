package com.structurescout.client;

import java.util.List;

/** Data shown on the HUD. */
public final class Info {
    public final List<String> structures;   // names of the structures the player is standing in
    public final boolean exact;             // true = taken from the integrated server (singleplayer)
    public final boolean trial;             // whether a trial chamber is present
    public final int spawners, ominousSpawners, vaults, ominousVaults;
    public final int rangeX, rangeY, rangeZ; // size in blocks of the area the counts are taken from (0 = none)
    public final int scanChunks;             // scan radius in chunks
    public final boolean complete;
    public final List<MobStat> mobs;        // mobs found in trial spawners (empty = none known)
    public final int unknownSpawners;       // spawners whose mob the client has not received yet

    /** One kind of mob: category, display name, total spawners, how many of those are ominous. */
    public record MobStat(String category, String name, int total, int ominous) {}          // false = some chunks are not loaded, counts may be incomplete

    public Info(List<String> structures, boolean exact, boolean trial,
                int spawners, int ominousSpawners, int vaults, int ominousVaults,
                int rangeX, int rangeY, int rangeZ, int scanChunks, boolean complete,
                List<MobStat> mobs, int unknownSpawners) {
        this.mobs = mobs; this.unknownSpawners = unknownSpawners;
        this.structures = structures; this.exact = exact; this.trial = trial;
        this.spawners = spawners; this.ominousSpawners = ominousSpawners;
        this.vaults = vaults; this.ominousVaults = ominousVaults; this.rangeX = rangeX; this.rangeY = rangeY; this.rangeZ = rangeZ;
        this.scanChunks = scanChunks; this.complete = complete;
    }
}

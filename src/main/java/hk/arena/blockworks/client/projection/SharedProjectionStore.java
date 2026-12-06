package hk.arena.blockworks.client.projection;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import hk.arena.blockworks.shared.ProjectionPermissions;
import net.minecraft.core.BlockPos;

/**
 * Client-side mirror of the server's projections. Everyone in the world shares one instance, so a
 * projection another player made appears here too.
 */
public final class SharedProjectionStore {

    /** Mirrors {@link hk.arena.blockworks.shared.SharedProjection} without the server-only bits. */
    public static final class Entry {
        public final UUID id;
        public final UUID owner;
        public String name;
        public int originX, originY, originZ;
        public ProjectionPermissions.Mode mode = ProjectionPermissions.Mode.EVERYONE;
        public final java.util.Set<UUID> members = new java.util.LinkedHashSet<>();
        public final Map<BlockPos, String> blocks = new LinkedHashMap<>();

        public Entry(UUID id, UUID owner, String name, int originX, int originY, int originZ) {
            this.id = id;
            this.owner = owner;
            this.name = name;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
        }
    }

    private static final Map<UUID, Entry> ENTRIES = new LinkedHashMap<>();

    private SharedProjectionStore() {}

    public static Map<UUID, Entry> all() { return ENTRIES; }
    public static Entry get(UUID id) { return ENTRIES.get(id); }
    public static boolean isEmpty() { return ENTRIES.isEmpty(); }

    public static void put(Entry entry) {
        ENTRIES.put(entry.id, entry);
    }

    public static void remove(UUID id) {
        ENTRIES.remove(id);
    }

    public static void clear() {
        ENTRIES.clear();
    }

    /** Applies one cell from a remote edit batch. Unknown projections are ignored: the snapshot may still be in flight. */
    public static void applySet(UUID id, int x, int y, int z, String state) {
        Entry entry = ENTRIES.get(id);
        if (entry == null) return;
        entry.blocks.put(new BlockPos(x, y, z).immutable(), state);
    }

    public static void applyClear(UUID id, int x, int y, int z) {
        Entry entry = ENTRIES.get(id);
        if (entry == null) return;
        entry.blocks.remove(new BlockPos(x, y, z));
    }

    /** Total cell count across every projection, for the HUD and the draw budget. */
    public static int totalCells() {
        int total = 0;
        for (Entry entry : ENTRIES.values()) total += entry.blocks.size();
        return total;
    }
}

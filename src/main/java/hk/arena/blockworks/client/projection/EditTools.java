package hk.arena.blockworks.client.projection;

import java.util.ArrayList;
import java.util.List;

/**
 * The edit tools of the planning view, expressed as pure functions over cell lists so they can be
 * asserted in CI without a client.
 *
 * <p>Coordinates are absolute world positions. Every tool returns the cells to set and the cells to
 * clear; the caller turns that into a network batch.</p>
 */
public final class EditTools {

    /** One cell change. A null state means "remove". */
    public record Change(int x, int y, int z, String state) {
        public static Change set(int x, int y, int z, String state) { return new Change(x, y, z, state); }
        public static Change clear(int x, int y, int z) { return new Change(x, y, z, null); }
    }

    /** The outcome of one tool application. */
    public record Result(List<Change> changes, boolean truncated) {
        public boolean isEmpty() { return changes.isEmpty(); }
    }

    /** Guard against a single drag filling an unbounded volume. */
    public static final int MAX_CELLS = 20_000;

    private EditTools() {}

    /** A single cell gets the state: the brush's first dab. */
    public static Result place(int x, int y, int z, String state) {
        return new Result(List.of(Change.set(x, y, z, state)), false);
    }

    /** One cell is removed: the eraser's first dab. */
    public static Result erase(int x, int y, int z) {
        return new Result(List.of(Change.clear(x, y, z)), false);
    }

    /**
     * The brush: every cell the cursor swept over since the last dab gets the state.
     * Duplicates are dropped, so dragging back and forth does not flood the batch.
     */
    public static Result brush(List<int[]> swept, String state) {
        List<Change> changes = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int[] cell : swept) {
            long key = key(cell[0], cell[1], cell[2]);
            if (!seen.add(key)) continue;
            if (changes.size() >= MAX_CELLS) return new Result(changes, true);
            changes.add(Change.set(cell[0], cell[1], cell[2], state));
        }
        return new Result(changes, false);
    }

    /** Fills the box between two corners. The drag direction never matters. */
    public static Result fillBox(int ax, int ay, int az, int bx, int by, int bz, String state) {
        return box(ax, ay, az, bx, by, bz, state);
    }

    /** Clears the box between two corners. */
    public static Result eraseBox(int ax, int ay, int az, int bx, int by, int bz) {
        return box(ax, ay, az, bx, by, bz, null);
    }

    private static Result box(int ax, int ay, int az, int bx, int by, int bz, String state) {
        long size = VoxelRay.boxSize(ax, ay, az, bx, by, bz);
        if (size > MAX_CELLS) return new Result(List.of(), true);
        List<Change> changes = new ArrayList<>((int) size);
        for (int[] cell : VoxelRay.box(ax, ay, az, bx, by, bz)) {
            changes.add(state == null
                ? Change.clear(cell[0], cell[1], cell[2])
                : Change.set(cell[0], cell[1], cell[2], state));
        }
        return new Result(changes, false);
    }

    /** Replaces the state of one existing cell, keeping its position. */
    public static Result replace(int x, int y, int z, String state) {
        return new Result(List.of(Change.set(x, y, z, state)), false);
    }

    /**
     * Rotates a state string's facing properties by a quarter turn.
     *
     * <p>Only the properties that describe a horizontal facing are cycled; everything else is left
     * alone, because a stair's shape and a fence's connections are not ours to invent.</p>
     */
    public static String rotate(String encoded, int quarterTurns) {
        if (encoded == null || encoded.isEmpty()) return encoded;
        int open = encoded.indexOf('[');
        if (open < 0 || !encoded.endsWith("]")) return encoded;
        String id = encoded.substring(0, open);
        String body = encoded.substring(open + 1, encoded.length() - 1);
        if (body.isEmpty()) return encoded;
        StringBuilder out = new StringBuilder(id).append('[');
        boolean first = true;
        for (String pair : body.split(",")) {
            int equals = pair.indexOf('=');
            if (equals <= 0) {
                if (!first) out.append(',');
                out.append(pair);
                first = false;
                continue;
            }
            String name = pair.substring(0, equals);
            String value = pair.substring(equals + 1);
            out.append(first ? "" : ",").append(name).append('=').append(rotateValue(name, value, quarterTurns));
            first = false;
        }
        return out.append(']').toString();
    }

    private static String rotateValue(String name, String value, int quarterTurns) {
        int steps = ((quarterTurns % 4) + 4) % 4;
        if (steps == 0) return value;
        return switch (name) {
            case "facing" -> cycle(value, new String[] { "north", "east", "south", "west" }, steps);
            case "horizontal_facing" -> cycle(value, new String[] { "north", "east", "south", "west" }, steps);
            // An axis flips between x and z on a quarter turn; the second half turn restores it.
            case "axis" -> steps % 2 == 0 ? value : (value.equals("x") ? "z" : value.equals("z") ? "x" : value);
            default -> value;
        };
    }

    private static String cycle(String value, String[] ring, int steps) {
        for (int i = 0; i < ring.length; i++) {
            if (ring[i].equals(value)) return ring[(i + steps) % ring.length];
        }
        return value;
    }

    /** Packs a cell into one long so a set can deduplicate without allocating a BlockPos. */
    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }
}

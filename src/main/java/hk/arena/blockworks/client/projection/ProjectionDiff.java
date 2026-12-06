package hk.arena.blockworks.client.projection;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import hk.arena.blockworks.blueprint.Blueprint;

/**
 * Compares a blueprint against the world and decides what still has to be built. Free of Minecraft
 * types so the whole contract can be asserted without a running client.
 *
 * <p>A cell is never guessed: when the world is not loaded at that position the cell is reported as
 * {@link Status#UNLOADED} rather than as missing.
 */
public final class ProjectionDiff {
    public enum Status {
        /** The world already holds exactly the planned block. */
        MATCH,
        /** The planned block is not there yet. */
        MISSING,
        /** Something else occupies the position. */
        WRONG,
        /** The position is outside the loaded area, so nothing can be said about it. */
        UNLOADED
    }

    /** Reads the world. Returns null when the position is not loaded. */
    public interface WorldStates {
        Blueprint.State stateAt(int x, int y, int z);
    }

    /** One planned block placed in the world, with the outcome of the last comparison. */
    public record Cell(int x, int y, int z, int layer, Blueprint.State expected, Status status) {
        public Cell withStatus(Status next) {
            return new Cell(x, y, z, layer, expected, next);
        }
    }

    private ProjectionDiff() {}

    public static Status classify(Blueprint.State expected, Blueprint.State actual) {
        if (actual == null) return Status.UNLOADED;
        if (expected == null) return Status.MATCH;
        if (expected.equals(actual)) return Status.MATCH;
        if (actual.air()) return Status.MISSING;
        return Status.WRONG;
    }

    /** Projects every planned block of a blueprint onto world coordinates. Every cell starts unloaded. */
    public static List<Cell> cellsOf(Blueprint blueprint, int originX, int originY, int originZ) {
        List<Cell> cells = new ArrayList<>();
        for (Map.Entry<Blueprint.Pos, Blueprint.State> entry : blueprint.snapshot().entrySet()) {
            Blueprint.Pos p = entry.getKey();
            cells.add(new Cell(originX + p.x(), originY + p.y(), originZ + p.z(), p.y(),
                entry.getValue(), Status.UNLOADED));
        }
        return cells;
    }

    /**
     * Re-reads at most {@code budget} cells starting at {@code cursor} and returns the updated list
     * together with the next cursor. A budget of zero or less re-reads everything.
     */
    public static Scan scan(List<Cell> cells, WorldStates world, int cursor, int budget) {
        int total = cells.size();
        if (total == 0) return new Scan(cells, 0);
        List<Cell> updated = new ArrayList<>(cells);
        if (budget <= 0) budget = total;
        int start = ((cursor % total) + total) % total;
        int done = 0;
        for (int i = 0; i < total && done < budget; i++) {
            int index = (start + i) % total;
            Cell cell = updated.get(index);
            updated.set(index, cell.withStatus(classify(cell.expected(), world.stateAt(cell.x(), cell.y(), cell.z()))));
            done++;
        }
        return new Scan(updated, (start + done) % total);
    }

    public record Scan(List<Cell> cells, int nextCursor) {}

    public static Map<Status, Integer> countByStatus(List<Cell> cells) {
        Map<Status, Integer> counts = new EnumMap<>(Status.class);
        for (Status status : Status.values()) counts.put(status, 0);
        for (Cell cell : cells) counts.merge(cell.status(), 1, Integer::sum);
        return counts;
    }

    /** How many planned blocks still need work, ignoring cells the client cannot see. */
    public static int remaining(List<Cell> cells) {
        int remaining = 0;
        for (Cell cell : cells) {
            if (cell.status() == Status.MISSING || cell.status() == Status.WRONG) remaining++;
        }
        return remaining;
    }

    /**
     * The cells a projection should draw. Finished blocks are hidden unless asked for, and the layer
     * window keeps the view readable while a tall building is being worked on from the bottom up.
     */
    public static List<Cell> visible(List<Cell> cells, int layerMin, int layerMax, boolean showFinished) {
        List<Cell> visible = new ArrayList<>();
        for (Cell cell : cells) {
            if (cell.status() == Status.UNLOADED) continue;
            if (cell.layer() < layerMin || cell.layer() > layerMax) continue;
            if (cell.status() == Status.MATCH && !showFinished) continue;
            visible.add(cell);
        }
        return visible;
    }

    /** The lowest layer that still has work, or empty when everything visible is done. */
    public static OptionalInt firstIncompleteLayer(List<Cell> cells) {
        int lowest = Integer.MAX_VALUE;
        for (Cell cell : cells) {
            if (cell.status() != Status.MISSING && cell.status() != Status.WRONG) continue;
            if (cell.layer() < lowest) lowest = cell.layer();
        }
        return lowest == Integer.MAX_VALUE ? OptionalInt.empty() : OptionalInt.of(lowest);
    }
}

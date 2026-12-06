package hk.arena.blockworks.client.projection;

import java.util.List;
import java.util.Optional;

/**
 * Pure voxel ray traversal for the planning view. No game types, so it can be asserted in CI.
 *
 * <p>The planning camera is not a real entity, so the vanilla ray cast cannot be reused: it walks
 * the world's collision shapes and assumes the camera is a player. Here we walk the integer grid
 * directly and stop at the first position the caller considers solid.</p>
 */
public final class VoxelRay {

    /** Which face of the hit cell the ray entered through, as a normal. */
    public record Hit(int x, int y, int z, int faceX, int faceY, int faceZ, double distance) {
        /** The cell adjacent to the hit face: where a new block would be placed. */
        public int adjacentX() { return x + faceX; }
        public int adjacentY() { return y + faceY; }
        public int adjacentZ() { return z + faceZ; }
    }

    private VoxelRay() {}

    /**
     * Walks the grid from the origin along the direction until {@code solid} accepts a cell.
     *
     * @param maxDistance how far to look, in blocks
     * @return the hit, or empty when nothing solid was reached within the distance
     */
    public static Optional<Hit> cast(double ox, double oy, double oz,
                                     double dx, double dy, double dz,
                                     double maxDistance, Solid solid) {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-9D) return Optional.empty();
        dx /= length;
        dy /= length;
        dz /= length;

        int x = floor(ox), y = floor(oy), z = floor(oz);
        int stepX = dx > 0 ? 1 : -1;
        int stepY = dy > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;

        // Distance along the ray to the next grid plane on each axis.
        double tDeltaX = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dx);
        double tDeltaY = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dy);
        double tDeltaZ = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dz);
        double tMaxX = dx == 0 ? Double.POSITIVE_INFINITY : ((dx > 0 ? (x + 1 - ox) : (ox - x)) * tDeltaX);
        double tMaxY = dy == 0 ? Double.POSITIVE_INFINITY : ((dy > 0 ? (y + 1 - oy) : (oy - y)) * tDeltaY);
        double tMaxZ = dz == 0 ? Double.POSITIVE_INFINITY : ((dz > 0 ? (z + 1 - oz) : (oz - z)) * tDeltaZ);

        // The first cell is the one the origin sits in; it has no entry face yet.
        if (solid.solid(x, y, z)) return Optional.of(new Hit(x, y, z, 0, 0, 0, 0.0D));

        int faceX = 0, faceY = 0, faceZ = 0;
        double travelled = 0.0D;
        // A generous guard: a diagonal ray crosses at most three planes per unit of distance.
        int limit = (int) Math.ceil(maxDistance * 3.0D) + 8;
        for (int i = 0; i < limit; i++) {
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                travelled = tMaxX;
                tMaxX += tDeltaX;
                x += stepX;
                faceX = -stepX; faceY = 0; faceZ = 0;
            } else if (tMaxY <= tMaxZ) {
                travelled = tMaxY;
                tMaxY += tDeltaY;
                y += stepY;
                faceX = 0; faceY = -stepY; faceZ = 0;
            } else {
                travelled = tMaxZ;
                tMaxZ += tDeltaZ;
                z += stepZ;
                faceX = 0; faceY = 0; faceZ = -stepZ;
            }
            if (travelled > maxDistance) return Optional.empty();
            if (solid.solid(x, y, z)) return Optional.of(new Hit(x, y, z, faceX, faceY, faceZ, travelled));
        }
        return Optional.empty();
    }

    private static int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    /** A cell predicate: the first accepted cell ends the walk. */
    public interface Solid {
        boolean solid(int x, int y, int z);
    }

    /**
     * The inclusive box between two cells, normalised so the corners are ordered. Used by the
     * drag tools, so the order the player dragged in never matters.
     */
    public static List<int[]> box(int ax, int ay, int az, int bx, int by, int bz) {
        int minX = Math.min(ax, bx), maxX = Math.max(ax, bx);
        int minY = Math.min(ay, by), maxY = Math.max(ay, by);
        int minZ = Math.min(az, bz), maxZ = Math.max(az, bz);
        List<int[]> cells = new java.util.ArrayList<>();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) cells.add(new int[] { x, y, z });
            }
        }
        return cells;
    }

    /** How many cells a box covers, without allocating the list. */
    public static long boxSize(int ax, int ay, int az, int bx, int by, int bz) {
        long sx = Math.abs((long) ax - bx) + 1L;
        long sy = Math.abs((long) ay - by) + 1L;
        long sz = Math.abs((long) az - bz) + 1L;
        return sx * sy * sz;
    }
}

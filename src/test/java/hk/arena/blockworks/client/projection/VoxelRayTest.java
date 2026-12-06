package hk.arena.blockworks.client.projection;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import hk.arena.blockworks.client.projection.EditTools.Change;

/** Assertions for the planning view's ray casting and edit tools. No game types, so it runs headless. */
public final class VoxelRayTest {

    private static int passed;

    public static void main(String[] args) {
        castHitsFirstSolidCell();
        castReportsEntryFace();
        castStopsAtDistance();
        castHandlesNegativeDirections();
        castHandlesAxisParallelRays();
        castReturnsEmptyForZeroDirection();
        boxIsInclusiveAndOrdered();
        boxSizeMatchesBox();
        brushDeduplicates();
        brushRespectsCellLimit();
        fillBoxFillsEveryCell();
        fillBoxRejectsOversizedVolume();
        eraseBoxClearsEveryCell();
        rotateCyclesFacing();
        rotateFlipsAxis();
        rotateLeavesUnknownPropertiesAlone();
        rotateIgnoresStatesWithoutProperties();
        System.out.println("PASS: VoxelRayTest " + passed + " assertions");
    }

    private static void castHitsFirstSolidCell() {
        // Looking straight down from above a floor at y=10: the first solid cell is the floor itself.
        // The ray starts at y=20.5 and enters the floor cell through its top face at y=11.
        Optional<VoxelRay.Hit> hit = VoxelRay.cast(0.5D, 20.5D, 0.5D, 0.0D, -1.0D, 0.0D, 64.0D,
            (x, y, z) -> y == 10);
        check(hit.isPresent());
        check(hit.get().y() == 10);
        check(near(hit.get().distance(), 9.5D));
    }

    private static void castReportsEntryFace() {
        // Coming from above, the entry face is the top: the normal points up, so the neighbour is y+1.
        Optional<VoxelRay.Hit> hit = VoxelRay.cast(0.5D, 20.5D, 0.5D, 0.0D, -1.0D, 0.0D, 64.0D,
            (x, y, z) -> y == 10);
        check(hit.get().faceY() == 1);
        check(hit.get().faceX() == 0 && hit.get().faceZ() == 0);
        check(hit.get().adjacentY() == 11);
    }

    private static void castStopsAtDistance() {
        // The floor is 30 blocks away but the ray only reaches 20.
        Optional<VoxelRay.Hit> hit = VoxelRay.cast(0.5D, 40.5D, 0.5D, 0.0D, -1.0D, 0.0D, 20.0D,
            (x, y, z) -> y == 10);
        check(hit.isEmpty());
    }

    private static void castHandlesNegativeDirections() {
        // Travelling towards negative x: the entry face normal points to +x.
        Optional<VoxelRay.Hit> hit = VoxelRay.cast(10.5D, 0.5D, 0.5D, -1.0D, 0.0D, 0.0D, 64.0D,
            (x, y, z) -> x == 0);
        check(hit.isPresent());
        check(hit.get().x() == 0);
        check(hit.get().faceX() == 1);
    }

    private static void castHandlesAxisParallelRays() {
        // A ray with no x or z component must not divide by zero or loop forever.
        Optional<VoxelRay.Hit> hit = VoxelRay.cast(0.5D, 0.5D, 0.5D, 0.0D, 1.0D, 0.0D, 8.0D,
            (x, y, z) -> y == 5);
        check(hit.isPresent());
        check(hit.get().y() == 5);
    }

    private static void castReturnsEmptyForZeroDirection() {
        check(VoxelRay.cast(0, 0, 0, 0, 0, 0, 64.0D, (x, y, z) -> true).isEmpty());
    }

    private static void boxIsInclusiveAndOrdered() {
        // Dragging from the far corner to the near one must give the same cells.
        List<int[]> forward = VoxelRay.box(0, 0, 0, 1, 1, 1);
        List<int[]> backward = VoxelRay.box(1, 1, 1, 0, 0, 0);
        check(forward.size() == 8);
        check(backward.size() == 8);
        check(sameCells(forward, backward));
    }

    private static void boxSizeMatchesBox() {
        check(VoxelRay.boxSize(0, 0, 0, 2, 3, 4) == 3L * 4L * 5L);
        check(VoxelRay.boxSize(5, 5, 5, 5, 5, 5) == 1L);
        // A degenerate but legal drag still counts one cell.
        check(VoxelRay.boxSize(-3, 0, 0, -3, 0, 0) == 1L);
    }

    private static void brushDeduplicates() {
        List<int[]> swept = new ArrayList<>();
        swept.add(new int[] { 0, 0, 0 });
        swept.add(new int[] { 0, 0, 0 });
        swept.add(new int[] { 1, 0, 0 });
        EditTools.Result result = EditTools.brush(swept, "minecraft:stone");
        check(result.changes().size() == 2);
        check(!result.truncated());
    }

    private static void brushRespectsCellLimit() {
        List<int[]> swept = new ArrayList<>();
        for (int i = 0; i < EditTools.MAX_CELLS + 10; i++) swept.add(new int[] { i, 0, 0 });
        EditTools.Result result = EditTools.brush(swept, "minecraft:stone");
        check(result.truncated());
        check(result.changes().size() == EditTools.MAX_CELLS);
    }

    private static void fillBoxFillsEveryCell() {
        EditTools.Result result = EditTools.fillBox(0, 0, 0, 2, 1, 0, "minecraft:stone");
        check(result.changes().size() == 6);
        check(!result.truncated());
        check(result.changes().stream().allMatch(change -> "minecraft:stone".equals(change.state())));
    }

    private static void fillBoxRejectsOversizedVolume() {
        EditTools.Result result = EditTools.fillBox(0, 0, 0, 99, 99, 99, "minecraft:stone");
        check(result.truncated());
        check(result.isEmpty());
    }

    private static void eraseBoxClearsEveryCell() {
        EditTools.Result result = EditTools.eraseBox(0, 0, 0, 1, 1, 1);
        check(result.changes().size() == 8);
        check(result.changes().stream().allMatch(change -> change.state() == null));
    }

    private static void rotateCyclesFacing() {
        // One quarter turn clockwise from north is east.
        check("minecraft:oak_stairs[facing=east,half=bottom]".equals(
            EditTools.rotate("minecraft:oak_stairs[facing=north,half=bottom]", 1)));
        // Four quarter turns return to the start.
        check("minecraft:oak_stairs[facing=north,half=bottom]".equals(
            EditTools.rotate("minecraft:oak_stairs[facing=north,half=bottom]", 4)));
        // A negative turn goes the other way.
        check("minecraft:oak_stairs[facing=west,half=bottom]".equals(
            EditTools.rotate("minecraft:oak_stairs[facing=north,half=bottom]", -1)));
    }

    private static void rotateFlipsAxis() {
        check("minecraft:oak_log[axis=z]".equals(EditTools.rotate("minecraft:oak_log[axis=x]", 1)));
        // Two quarter turns restore the axis.
        check("minecraft:oak_log[axis=x]".equals(EditTools.rotate("minecraft:oak_log[axis=x]", 2)));
        // A vertical log stays vertical.
        check("minecraft:oak_log[axis=y]".equals(EditTools.rotate("minecraft:oak_log[axis=y]", 1)));
    }

    private static void rotateLeavesUnknownPropertiesAlone() {
        check("minecraft:oak_slab[type=top,waterlogged=false]".equals(
            EditTools.rotate("minecraft:oak_slab[type=top,waterlogged=false]", 1)));
    }

    private static void rotateIgnoresStatesWithoutProperties() {
        check("minecraft:stone".equals(EditTools.rotate("minecraft:stone", 1)));
        check("minecraft:stone[]".equals(EditTools.rotate("minecraft:stone[]", 1)));
    }

    private static boolean sameCells(List<int[]> a, List<int[]> b) {
        for (int[] cell : a) {
            boolean found = false;
            for (int[] other : b) {
                if (cell[0] == other[0] && cell[1] == other[1] && cell[2] == other[2]) { found = true; break; }
            }
            if (!found) return false;
        }
        return true;
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("assertion " + (passed + 1) + " failed");
        passed++;
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 1.0E-6D;
    }
}

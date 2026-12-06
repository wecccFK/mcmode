package hk.arena.blockworks.client.projection;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import hk.arena.blockworks.blueprint.Blueprint;

public final class ProjectionDiffTest {
    private static int count;
    private static void check(boolean value) { count++; if (!value) throw new AssertionError("Check " + count); }

    private static Blueprint.State stone() { return Blueprint.State.of("minecraft:stone"); }
    private static Blueprint.State air() { return Blueprint.State.of("minecraft:air"); }

    /** A world that answers from a fixed table and reports everything else as unloaded. */
    private static ProjectionDiff.WorldStates world(Map<String, Blueprint.State> table) {
        return (x, y, z) -> table.get(x + "," + y + "," + z);
    }

    private static Blueprint small() {
        Blueprint blueprint = new Blueprint(4, 4, 4, 64);
        blueprint.set(new Blueprint.Pos(0, 0, 0), stone());
        blueprint.set(new Blueprint.Pos(1, 0, 0), stone());
        blueprint.set(new Blueprint.Pos(0, 1, 0), stone());
        return blueprint;
    }

    public static void main(String[] args) {
        // Classification: never guess when the world is not loaded.
        check(ProjectionDiff.classify(stone(), null) == ProjectionDiff.Status.UNLOADED);
        check(ProjectionDiff.classify(stone(), stone()) == ProjectionDiff.Status.MATCH);
        check(ProjectionDiff.classify(stone(), air()) == ProjectionDiff.Status.MISSING);
        check(ProjectionDiff.classify(stone(), Blueprint.State.of("minecraft:dirt")) == ProjectionDiff.Status.WRONG);
        check(ProjectionDiff.classify(null, stone()) == ProjectionDiff.Status.MATCH);
        check(ProjectionDiff.classify(null, null) == ProjectionDiff.Status.UNLOADED);

        // Properties matter: the right block facing the wrong way is still wrong.
        Blueprint.State northStairs = new Blueprint.State("minecraft:oak_stairs", Map.of("facing", "north"));
        Blueprint.State southStairs = new Blueprint.State("minecraft:oak_stairs", Map.of("facing", "south"));
        check(ProjectionDiff.classify(northStairs, northStairs) == ProjectionDiff.Status.MATCH);
        check(ProjectionDiff.classify(northStairs, southStairs) == ProjectionDiff.Status.WRONG);
        check(ProjectionDiff.classify(northStairs, air()) == ProjectionDiff.Status.MISSING);

        // Projection onto world coordinates, with the blueprint height as the layer index.
        List<ProjectionDiff.Cell> cells = ProjectionDiff.cellsOf(small(), 100, 64, -20);
        check(cells.size() == 3);
        check(cells.stream().anyMatch(c -> c.x() == 100 && c.y() == 64 && c.z() == -20 && c.layer() == 0));
        check(cells.stream().anyMatch(c -> c.x() == 101 && c.y() == 64 && c.z() == -20 && c.layer() == 0));
        check(cells.stream().anyMatch(c -> c.x() == 100 && c.y() == 65 && c.z() == -20 && c.layer() == 1));
        check(cells.stream().allMatch(c -> c.status() == ProjectionDiff.Status.UNLOADED));

        // An empty blueprint projects to nothing and scanning it is a no-op.
        check(ProjectionDiff.cellsOf(new Blueprint(4, 4, 4, 64), 0, 0, 0).isEmpty());
        check(ProjectionDiff.scan(List.of(), world(Map.of()), 0, 10).cells().isEmpty());
        check(ProjectionDiff.scan(List.of(), world(Map.of()), 0, 10).nextCursor() == 0);

        // A full scan classifies everything and leaves the cursor where it started.
        Map<String, Blueprint.State> table = new HashMap<>();
        table.put("100,64,-20", stone());
        table.put("101,64,-20", air());
        ProjectionDiff.Scan full = ProjectionDiff.scan(cells, world(table), 0, 0);
        Map<ProjectionDiff.Status, Integer> counts = ProjectionDiff.countByStatus(full.cells());
        check(counts.get(ProjectionDiff.Status.MATCH) == 1);
        check(counts.get(ProjectionDiff.Status.MISSING) == 1);
        check(counts.get(ProjectionDiff.Status.UNLOADED) == 1);
        check(counts.get(ProjectionDiff.Status.WRONG) == 0);
        check(ProjectionDiff.remaining(full.cells()) == 1);
        check(full.nextCursor() == 0);

        // A budgeted scan touches only its share and hands back a wrapped cursor. The list is built by
        // hand because a blueprint snapshot has no defined order.
        List<ProjectionDiff.Cell> ordered = List.of(
            new ProjectionDiff.Cell(100, 64, -20, 0, stone(), ProjectionDiff.Status.UNLOADED),
            new ProjectionDiff.Cell(101, 64, -20, 0, stone(), ProjectionDiff.Status.UNLOADED),
            new ProjectionDiff.Cell(100, 65, -20, 1, stone(), ProjectionDiff.Status.UNLOADED));
        ProjectionDiff.Scan first = ProjectionDiff.scan(ordered, world(table), 0, 1);
        check(countStatuses(first.cells(), ProjectionDiff.Status.UNLOADED) == 2);
        check(countStatuses(first.cells(), ProjectionDiff.Status.MATCH) == 1);
        check(first.nextCursor() == 1);
        ProjectionDiff.Scan second = ProjectionDiff.scan(first.cells(), world(table), first.nextCursor(), 1);
        check(second.nextCursor() == 2);
        check(countStatuses(second.cells(), ProjectionDiff.Status.MISSING) == 1);
        ProjectionDiff.Scan third = ProjectionDiff.scan(second.cells(), world(table), second.nextCursor(), 1);
        check(third.nextCursor() == 0);
        check(countStatuses(third.cells(), ProjectionDiff.Status.UNLOADED) == 1);

        // A cursor past the end or below zero wraps instead of throwing.
        check(ProjectionDiff.scan(cells, world(table), 99, 1).nextCursor() == 1);
        check(ProjectionDiff.scan(cells, world(table), -5, 1).nextCursor() == 2);

        // Counts cover every status, even the ones that never occur.
        Map<ProjectionDiff.Status, Integer> all = ProjectionDiff.countByStatus(List.of());
        check(all.size() == ProjectionDiff.Status.values().length);
        check(all.get(ProjectionDiff.Status.WRONG) == 0);

        // Visibility: unloaded cells are never drawn, finished ones only on request, layers are a window.
        check(ProjectionDiff.visible(full.cells(), 0, 3, false).size() == 1);
        check(ProjectionDiff.visible(full.cells(), 0, 3, true).size() == 2);
        check(ProjectionDiff.visible(full.cells(), 0, 0, true).size() == 2);
        check(ProjectionDiff.visible(full.cells(), 1, 1, true).isEmpty());
        check(ProjectionDiff.visible(full.cells(), 2, 9, true).isEmpty());
        check(ProjectionDiff.visible(full.cells(), -5, 9, true).size() == 2);

        // The lowest layer that still needs work drives the layer navigation.
        OptionalInt lowest = ProjectionDiff.firstIncompleteLayer(full.cells());
        check(lowest.isPresent());
        check(lowest.getAsInt() == 0);
        check(ProjectionDiff.firstIncompleteLayer(cells).isEmpty());
        check(ProjectionDiff.firstIncompleteLayer(List.of()).isEmpty());

        // A cell keeps its identity when only the status changes.
        ProjectionDiff.Cell before = cells.get(0);
        ProjectionDiff.Cell after = before.withStatus(ProjectionDiff.Status.MATCH);
        check(before.x() == after.x() && before.y() == after.y() && before.z() == after.z());
        check(before.layer() == after.layer());
        check(before.expected().equals(after.expected()));
        check(before.status() == ProjectionDiff.Status.UNLOADED);
        check(after.status() == ProjectionDiff.Status.MATCH);

        System.out.println("PASS: " + count + " projection diff assertions");
    }

    private static int countStatuses(List<ProjectionDiff.Cell> cells, ProjectionDiff.Status status) {
        int total = 0;
        for (ProjectionDiff.Cell cell : cells) {
            if (cell.status() == status) total++;
        }
        return total;
    }
}

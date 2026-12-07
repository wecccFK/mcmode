package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.core.BlockPos;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

final class EditHistory {
    private static final int MAX_STEPS = 200, MAX_CHANGES = 262144;

    private record Change(WorkshopClient.Cell before, WorkshopClient.Cell after) {}

    private final ArrayDeque<Map<BlockPos, Change>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private Map<BlockPos, Change> pending = new LinkedHashMap<>();
    private int undoChanges;

    void record(BlockPos pos, WorkshopClient.Cell before, WorkshopClient.Cell after) {
        var previous = pending.get(pos);
        var original = previous == null ? before : previous.before();
        if (Objects.equals(original, after)) pending.remove(pos);
        else pending.put(pos, new Change(original, after));
    }

    boolean commit() {
        if (pending.isEmpty()) return false;
        redo.clear();
        undo.addLast(pending);
        undoChanges += pending.size();
        pending = new LinkedHashMap<>();
        while (undo.size() > MAX_STEPS || undoChanges > MAX_CHANGES) undoChanges -= undo.removeFirst().size();
        return true;
    }

    void apply(boolean forwards) {
        var step = (forwards ? redo : undo).pollLast();
        if (step == null) return;
        step.forEach((p, c) -> WorkshopClient.putCell(p, forwards ? c.after() : c.before()));
        (forwards ? undo : redo).addLast(step);
        undoChanges += forwards ? step.size() : -step.size();
    }

    void clear() {
        pending.clear();
        undo.clear();
        redo.clear();
        undoChanges = 0;
    }
}

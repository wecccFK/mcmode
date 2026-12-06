package hk.arena.blockworks.blueprint;

import java.util.*;

/** Engine-independent sparse blueprint. No world mutation or asset inventories. */
public final class Blueprint {
    public record Pos(int x, int y, int z) {}
    public record State(String id, Map<String, String> properties) {
        public State {
            if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                throw new IllegalArgumentException("Invalid block identifier");
            properties = Map.copyOf(properties);
        }
        public static State of(String id) { return new State(id, Map.of()); }
        public boolean air() { return id.equals("minecraft:air"); }
    }
    private record Change(Map<Pos, State> before, Map<Pos, State> after) {}
    private static final State AIR = State.of("minecraft:air");
    private final int width, height, depth, limit;
    private final Map<Pos, State> blocks = new HashMap<>();
    private final Deque<Change> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private static final int HISTORY_LIMIT = 64;

    public Blueprint(int width, int height, int depth, int limit) {
        if (width < 1 || height < 1 || depth < 1 || width > 256 || height > 384 || depth > 256 || limit < 1)
            throw new IllegalArgumentException("Invalid size or block budget");
        this.width = width; this.height = height; this.depth = depth; this.limit = limit;
    }
    public int blockCount() { return blocks.size(); }
    public int width() { return width; }
    public int height() { return height; }
    public int depth() { return depth; }
    public void clearHistory() { undo.clear(); redo.clear(); }
    private void validate(Pos p) {
        Objects.requireNonNull(p);
        if (p.x < 0 || p.x >= width || p.y < 0 || p.y >= height || p.z < 0 || p.z >= depth)
            throw new IllegalArgumentException("Position outside blueprint");
    }
    public State get(Pos p) { validate(p); return blocks.getOrDefault(p, AIR); }
    public Map<Pos, State> snapshot() { return Map.copyOf(blocks); }
    public void set(Pos p, State state) { edit(Map.of(p, state)); }

    /** Validates the whole command before changing anything. AIR explicitly removes a block. */
    public void edit(Map<Pos, State> proposed) {
        Map<Pos, State> before = new HashMap<>(), after = new HashMap<>();
        int count = blocks.size();
        for (var entry : proposed.entrySet()) {
            Pos p = entry.getKey(); State next = Objects.requireNonNull(entry.getValue());
            validate(p); State previous = get(p);
            if (previous.equals(next)) continue;
            before.put(p, previous); after.put(p, next);
            if (previous.air() && !next.air()) count++;
            if (!previous.air() && next.air()) count--;
        }
        if (count > limit) throw new IllegalArgumentException("Blueprint block budget exceeded");
        if (after.isEmpty()) return;
        apply(after); undo.addLast(new Change(Map.copyOf(before), Map.copyOf(after)));
        while (undo.size() > HISTORY_LIMIT) undo.removeFirst();
        redo.clear();
    }
    private void apply(Map<Pos, State> change) {
        change.forEach((p, s) -> { if (s.air()) blocks.remove(p); else blocks.put(p, s); });
    }
    public boolean undo() {
        if (undo.isEmpty()) return false;
        Change c = undo.removeLast(); apply(c.before); redo.addLast(c); return true;
    }
    public boolean redo() {
        if (redo.isEmpty()) return false;
        Change c = redo.removeLast(); apply(c.after); undo.addLast(c); return true;
    }
    /** Preview only: counts planned blocks, not item costs of special modded blocks. */
    public Map<String, Long> blockCounts() {
        Map<String, Long> result = new TreeMap<>();
        blocks.values().forEach(s -> result.merge(s.id, 1L, Long::sum));
        return Map.copyOf(result);
    }
}

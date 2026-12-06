package hk.arena.blockworks.blueprint;
import java.util.*;
import hk.arena.blockworks.blueprint.Blueprint.*;
public final class BlueprintTest {
    private static int count;
    private static void check(boolean value) { count++; if (!value) throw new AssertionError("Check " + count); }
    private static void rejects(Runnable r) {
        boolean failed = false;
        try { r.run(); } catch (IllegalArgumentException e) { failed = true; }
        check(failed);
    }
    public static void main(String[] args) {
        Blueprint b = new Blueprint(8, 8, 8, 2);
        Pos a = new Pos(0,0,0), c = new Pos(1,0,0), d = new Pos(2,0,0);
        State stone = State.of("minecraft:stone"), air = State.of("minecraft:air");
        b.set(a, stone); check(b.snapshot().size() == 1);
        check(b.undo()); check(b.snapshot().isEmpty());
        check(b.redo()); check(b.get(a).equals(stone));
        b.edit(Map.of(a, air, c, stone)); check(b.get(a).air()); check(b.get(c).equals(stone));
        check(b.undo()); check(b.get(a).equals(stone)); check(b.get(c).air());
        b.set(d, stone); check(!b.redo());
        rejects(() -> b.set(c, stone)); check(b.snapshot().size() == 2);
        rejects(() -> b.edit(Map.of(a, air, new Pos(-1,0,0), stone))); check(b.get(a).equals(stone));
        rejects(() -> State.of("BAD ID"));
        check(b.blockCounts().get("minecraft:stone") == 2);
        Blueprint unlimited = new Blueprint(8,8,8,512);
        for (int i=0;i<70;i++) unlimited.set(a, State.of(i%2==0?"minecraft:stone":"minecraft:dirt"));
        int history=0; while(unlimited.undo()) history++; check(history == 64);
        Map<String,String> props = new HashMap<>(); props.put("facing","north");
        State stairs = new State("minecraft:oak_stairs", props); props.put("facing","south");
        check(stairs.properties().get("facing").equals("north"));
        System.out.println("PASS: " + count + " blueprint core assertions");
    }
}

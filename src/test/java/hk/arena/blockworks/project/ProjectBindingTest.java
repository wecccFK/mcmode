package hk.arena.blockworks.project;

import java.util.UUID;

public final class ProjectBindingTest {
    private static int count;
    private static void check(boolean value) { count++; if (!value) throw new AssertionError("Check " + count); }
    private static void near(double actual, double expected) { check(Math.abs(actual - expected) < 1.0E-6D); }

    public static void main(String[] args) {
        UUID alice = UUID.fromString("11111111-2222-3333-4444-555555555555");
        UUID bob = UUID.fromString("66666666-7777-8888-9999-aaaaaaaaaaaa");

        // Name sanitising: control characters, collapsed whitespace, edges and the length cap.
        check(ProjectBinding.sanitizeName(null).isEmpty());
        check(ProjectBinding.sanitizeName("   ").isEmpty());
        check(ProjectBinding.sanitizeName("\u0000\u0007").isEmpty());
        check(ProjectBinding.sanitizeName("  河岸塔楼  ").equals("河岸塔楼"));
        check(ProjectBinding.sanitizeName("河岸   塔楼").equals("河岸 塔楼"));
        check(ProjectBinding.sanitizeName("a\tb\nc").equals("a b c"));
        check(ProjectBinding.sanitizeName("塔\u0000楼").equals("塔楼"));
        check(ProjectBinding.sanitizeName("x".repeat(100)).length() == ProjectBinding.MAX_NAME_LENGTH);
        check(ProjectBinding.sanitizeName("x".repeat(100) + "   ").length() == ProjectBinding.MAX_NAME_LENGTH);
        check(ProjectBinding.sanitizeName("ab  ").equals("ab"));

        // Project ids: lowercase, digits, dash and underscore only, bounded length.
        check(ProjectBinding.isValidProjectId("p-abc-1f"));
        check(ProjectBinding.isValidProjectId("p_abc_1f"));
        check(!ProjectBinding.isValidProjectId(null));
        check(!ProjectBinding.isValidProjectId(""));
        check(!ProjectBinding.isValidProjectId("P-ABC"));
        check(!ProjectBinding.isValidProjectId("p abc"));
        check(!ProjectBinding.isValidProjectId("p/abc"));
        check(!ProjectBinding.isValidProjectId("p.abc"));
        check(!ProjectBinding.isValidProjectId("x".repeat(ProjectBinding.MAX_ID_LENGTH + 1)));
        check(ProjectBinding.isValidProjectId("x".repeat(ProjectBinding.MAX_ID_LENGTH)));

        // Generated ids are always valid and distinct per owner and per claim time.
        String first = ProjectBinding.projectIdFor(alice, 0L);
        String second = ProjectBinding.projectIdFor(alice, 1L);
        String other = ProjectBinding.projectIdFor(bob, 0L);
        check(ProjectBinding.isValidProjectId(first));
        check(ProjectBinding.isValidProjectId(second));
        check(ProjectBinding.isValidProjectId(other));
        check(!first.equals(second));
        check(!first.equals(other));
        check(ProjectBinding.isValidProjectId(ProjectBinding.projectIdFor(alice, -50L)));
        check(ProjectBinding.projectIdFor(alice, -50L).endsWith("0"));

        // A binding is only bound when it has both an owner and a valid id.
        check(new ProjectBinding(alice, first, "塔楼").isBound());
        check(!new ProjectBinding(null, first, "塔楼").isBound());
        check(!new ProjectBinding(alice, "BAD ID", "塔楼").isBound());
        check(!new ProjectBinding(alice, null, "塔楼").isBound());

        // Claiming and modifying.
        check(ProjectBinding.canClaim(false));
        check(!ProjectBinding.canClaim(true));
        check(ProjectBinding.canModify(alice, alice, false));
        check(!ProjectBinding.canModify(alice, bob, false));
        check(ProjectBinding.canModify(alice, bob, true));
        check(!ProjectBinding.canModify(null, alice, true));
        check(!ProjectBinding.canModify(alice, null, true));

        // Reach is a box around the board, and the edges are inside it.
        check(ProjectBinding.withinReach(0, 0, 0));
        check(ProjectBinding.withinReach(48, 0, 48));
        check(ProjectBinding.withinReach(-48, -64, -48));
        check(!ProjectBinding.withinReach(49, 0, 0));
        check(!ProjectBinding.withinReach(0, 0, -49));
        check(!ProjectBinding.withinReach(0, 65, 0));
        check(!ProjectBinding.withinReach(0, -65, 0));
        check(ProjectBinding.MAX_HORIZONTAL_REACH == 48);
        check(ProjectBinding.MAX_VERTICAL_REACH == 64);

        // Release needs a second click inside the window; a stale arm releases nothing.
        check(!ProjectBinding.releaseConfirmed(-1L, 100L));
        check(ProjectBinding.releaseConfirmed(100L, 100L));
        check(ProjectBinding.releaseConfirmed(100L, 150L));
        check(ProjectBinding.releaseConfirmed(100L, 200L));
        check(!ProjectBinding.releaseConfirmed(100L, 201L));
        check(!ProjectBinding.releaseConfirmed(100L, 99L));
        check(!ProjectBinding.releaseConfirmed(100L, 0L));
        near(ProjectBinding.RELEASE_CONFIRM_TICKS, 100.0D);

        System.out.println("PASS: " + count + " project binding assertions");
    }
}

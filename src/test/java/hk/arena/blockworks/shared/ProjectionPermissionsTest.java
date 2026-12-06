package hk.arena.blockworks.shared;

import java.util.Set;
import java.util.UUID;

/** Assertions for the projection permission rules. No game types, so it runs headless. */
public final class ProjectionPermissionsTest {

    private static int passed;

    public static void main(String[] args) {
        defaultIsOpen();
        ownerAlwaysWins();
        operatorAlwaysWins();
        ownerOnlyBlocksStrangers();
        membersOnlyHidesFromStrangers();
        membersOnlyAllowsListed();
        manageIsOwnerOrOperator();
        parseFallsBackToEveryone();
        writeRoundTrips();
        System.out.println("PASS: ProjectionPermissionsTest " + passed + " assertions");
    }

    private static void defaultIsOpen() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        check(ProjectionPermissions.canView(ProjectionPermissions.Mode.EVERYONE, owner, stranger, false, Set.of()));
        check(ProjectionPermissions.canEdit(ProjectionPermissions.Mode.EVERYONE, owner, stranger, false, Set.of()));
    }

    private static void ownerAlwaysWins() {
        UUID owner = UUID.randomUUID();
        for (ProjectionPermissions.Mode mode : ProjectionPermissions.Mode.values()) {
            check(ProjectionPermissions.canView(mode, owner, owner, false, Set.of()));
            check(ProjectionPermissions.canEdit(mode, owner, owner, false, Set.of()));
        }
    }

    private static void operatorAlwaysWins() {
        UUID owner = UUID.randomUUID();
        UUID operator = UUID.randomUUID();
        for (ProjectionPermissions.Mode mode : ProjectionPermissions.Mode.values()) {
            check(ProjectionPermissions.canView(mode, owner, operator, true, Set.of()));
            check(ProjectionPermissions.canEdit(mode, owner, operator, true, Set.of()));
            check(ProjectionPermissions.canManage(mode, owner, operator, true));
        }
    }

    private static void ownerOnlyBlocksStrangers() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        // Everyone still sees it; only the owner edits.
        check(ProjectionPermissions.canView(ProjectionPermissions.Mode.OWNER_ONLY, owner, stranger, false, Set.of()));
        check(!ProjectionPermissions.canEdit(ProjectionPermissions.Mode.OWNER_ONLY, owner, stranger, false, Set.of()));
    }

    private static void membersOnlyHidesFromStrangers() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        check(!ProjectionPermissions.canView(ProjectionPermissions.Mode.MEMBERS_ONLY, owner, stranger, false, Set.of()));
        check(!ProjectionPermissions.canEdit(ProjectionPermissions.Mode.MEMBERS_ONLY, owner, stranger, false, Set.of()));
    }

    private static void membersOnlyAllowsListed() {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Set<UUID> members = Set.of(member);
        check(ProjectionPermissions.canView(ProjectionPermissions.Mode.MEMBERS_ONLY, owner, member, false, members));
        check(ProjectionPermissions.canEdit(ProjectionPermissions.Mode.MEMBERS_ONLY, owner, member, false, members));
    }

    private static void manageIsOwnerOrOperator() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        check(ProjectionPermissions.canManage(ProjectionPermissions.Mode.EVERYONE, owner, owner, false));
        check(!ProjectionPermissions.canManage(ProjectionPermissions.Mode.EVERYONE, owner, stranger, false));
        // A null actor must never be allowed, whatever the mode.
        check(!ProjectionPermissions.canManage(ProjectionPermissions.Mode.EVERYONE, owner, null, false));
        check(!ProjectionPermissions.canEdit(ProjectionPermissions.Mode.EVERYONE, owner, null, false, Set.of()));
    }

    private static void parseFallsBackToEveryone() {
        check(ProjectionPermissions.parse("OWNER_ONLY") == ProjectionPermissions.Mode.OWNER_ONLY);
        check(ProjectionPermissions.parse("members_only") == ProjectionPermissions.Mode.MEMBERS_ONLY);
        check(ProjectionPermissions.parse("nonsense") == ProjectionPermissions.Mode.EVERYONE);
        check(ProjectionPermissions.parse(null) == ProjectionPermissions.Mode.EVERYONE);
    }

    private static void writeRoundTrips() {
        for (ProjectionPermissions.Mode mode : ProjectionPermissions.Mode.values()) {
            check(ProjectionPermissions.parse(ProjectionPermissions.write(mode)) == mode);
        }
        check(ProjectionPermissions.write(null).equals("EVERYONE"));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("assertion " + (passed + 1) + " failed");
        passed++;
    }
}

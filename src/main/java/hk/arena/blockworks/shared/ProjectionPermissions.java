package hk.arena.blockworks.shared;

import java.util.UUID;

/**
 * Who may see and edit a projection. Rules only, no game types, so they can be asserted in CI.
 *
 * <p>Server-side decisions: the client is never trusted. The default is deliberately open, so a
 * small server can build together without configuring anything.</p>
 */
public final class ProjectionPermissions {

    public enum Mode {
        /** Everyone sees it and everyone may edit. The default. */
        EVERYONE,
        /** Everyone sees it, only the owner and operators may edit. */
        OWNER_ONLY,
        /** Only the owner, operators and listed members see it or edit it. */
        MEMBERS_ONLY
    }

    private ProjectionPermissions() {}

    public static Mode parse(String raw) {
        if (raw == null) return Mode.EVERYONE;
        return switch (raw.toUpperCase(java.util.Locale.ROOT)) {
            case "OWNER_ONLY" -> Mode.OWNER_ONLY;
            case "MEMBERS_ONLY" -> Mode.MEMBERS_ONLY;
            default -> Mode.EVERYONE;
        };
    }

    public static String write(Mode mode) {
        return mode == null ? Mode.EVERYONE.name() : mode.name();
    }

    /** Whether a player may see the projection at all. */
    public static boolean canView(Mode mode, UUID owner, UUID viewer, boolean operator,
                                   java.util.Set<UUID> members) {
        if (operator) return true;
        return switch (mode) {
            case EVERYONE, OWNER_ONLY -> true;
            case MEMBERS_ONLY -> viewer != null && (viewer.equals(owner) || (members != null && members.contains(viewer)));
        };
    }

    /** Whether a player may change the projection's blocks. */
    public static boolean canEdit(Mode mode, UUID owner, UUID editor, boolean operator,
                                   java.util.Set<UUID> members) {
        if (operator) return true;
        if (editor == null) return false;
        if (editor.equals(owner)) return true;
        return switch (mode) {
            case EVERYONE -> true;
            case OWNER_ONLY -> false;
            case MEMBERS_ONLY -> members != null && members.contains(editor);
        };
    }

    /** Only the owner or an operator may change the permission mode or the member list. */
    public static boolean canManage(Mode mode, UUID owner, UUID actor, boolean operator) {
        return operator || (actor != null && actor.equals(owner));
    }
}

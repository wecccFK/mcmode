package hk.arena.blockworks.project;

import java.util.Locale;
import java.util.UUID;

/**
 * Ownership and scope rules for a notice board project. Free of Minecraft types so the whole contract
 * can be asserted without a running game.
 *
 * <p>A notice board is the anchor of a project: it names the owner and it bounds how far the project
 * may reach. Nothing here writes to the world; the block entity applies these decisions.
 */
public final class ProjectBinding {
    public static final int MAX_NAME_LENGTH = 32;
    public static final int MAX_ID_LENGTH = 48;
    /** Blocks a project may reach horizontally from its notice board. Matches the planning camera radius. */
    public static final int MAX_HORIZONTAL_REACH = 48;
    /** Blocks a project may reach vertically from its notice board. */
    public static final int MAX_VERTICAL_REACH = 64;
    /** Releasing a board is destructive, so it takes a second sneak click inside this window. */
    public static final long RELEASE_CONFIRM_TICKS = 100L;

    private final UUID owner;
    private final String projectId;
    private final String name;

    public ProjectBinding(UUID owner, String projectId, String name) {
        this.owner = owner;
        this.projectId = projectId;
        this.name = name;
    }

    public UUID owner() { return owner; }
    public String projectId() { return projectId; }
    public String name() { return name; }

    public boolean isBound() { return owner != null && isValidProjectId(projectId); }

    /**
     * Trims control characters, collapses runs of whitespace, drops leading and trailing spaces and
     * caps the length. Returns an empty string when nothing usable is left.
     *
     * <p>Whitespace is tested before the control check on purpose: tab and newline are C0 control
     * characters, and they must collapse into a space rather than vanish.
     */
    public static String sanitizeName(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder();
        boolean pendingSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c)) {
                pendingSpace = !out.isEmpty();
                continue;
            }
            if (Character.isISOControl(c)) continue;
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.append(c);
        }
        String result = out.toString();
        if (result.length() > MAX_NAME_LENGTH) result = result.substring(0, MAX_NAME_LENGTH);
        return result.trim();
    }

    /** Project ids are lowercase so they are safe as file names and as NBT string values. */
    public static boolean isValidProjectId(String id) {
        if (id == null || id.isEmpty() || id.length() > MAX_ID_LENGTH) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!allowed) return false;
        }
        return true;
    }

    /** A fresh id for a board claimed at a given game time. Always passes {@link #isValidProjectId}. */
    public static String projectIdFor(UUID owner, long gameTime) {
        String hex = owner.toString().replace("-", "").substring(0, 12);
        return "p-" + hex + "-" + Long.toHexString(Math.max(0L, gameTime)).toLowerCase(Locale.ROOT);
    }

    /** An unbound board may be claimed by anyone; a bound one may not be taken over. */
    public static boolean canClaim(boolean bound) {
        return !bound;
    }

    /** Only the owner edits a project. Operators may act on any board so a server can clean up. */
    public static boolean canModify(UUID owner, UUID requester, boolean operator) {
        if (owner == null || requester == null) return false;
        return operator || owner.equals(requester);
    }

    /** Offsets are relative to the notice board. A project never reaches outside this box. */
    public static boolean withinReach(int dx, int dy, int dz) {
        return Math.abs(dx) <= MAX_HORIZONTAL_REACH
            && Math.abs(dz) <= MAX_HORIZONTAL_REACH
            && Math.abs(dy) <= MAX_VERTICAL_REACH;
    }

    /** True while a pending release is still armed. A stale arm never releases anything. */
    public static boolean releaseConfirmed(long armedAt, long now) {
        return armedAt >= 0L && now >= armedAt && now - armedAt <= RELEASE_CONFIRM_TICKS;
    }
}

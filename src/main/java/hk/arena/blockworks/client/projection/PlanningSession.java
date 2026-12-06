package hk.arena.blockworks.client.projection;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import hk.arena.blockworks.client.rts.RtsCameraController;
import hk.arena.blockworks.network.ProjectionPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The planning view's editor: turns mouse input into projection edits and sends them to the server.
 *
 * <p>Everything here is client side. The server re-checks permissions, so a client that lies about
 * what it may edit simply gets its packets dropped.</p>
 */
public final class PlanningSession {

    /** What a left drag does. */
    public enum Tool {
        /** Dabs the brush state on every cell the cursor sweeps. */
        BRUSH,
        /** Drags out a box and fills it. */
        FILL,
        /** Drags out a box and clears it. */
        ERASE
    }

    /** How far the pick ray reaches, in blocks. */
    private static final double REACH = 160.0D;

    private static Tool tool = Tool.BRUSH;
    private static UUID projectionId;
    private static String brushState = "minecraft:stone";
    private static boolean dragging;
    private static int dragStartX, dragStartY, dragStartZ;
    private static final List<int[]> SWEPT = new ArrayList<>();
    private static int hoverX, hoverY, hoverZ;
    private static boolean hovering;

    private PlanningSession() {}

    public static Tool tool() { return tool; }
    public static void setTool(Tool value) { tool = value == null ? Tool.BRUSH : value; }
    public static void cycleTool() {
        tool = switch (tool) {
            case BRUSH -> Tool.FILL;
            case FILL -> Tool.ERASE;
            case ERASE -> Tool.BRUSH;
        };
    }

    public static String brushState() { return brushState; }
    public static void setBrushState(String value) {
        if (value != null && !value.isEmpty()) brushState = value;
    }

    public static UUID projectionId() { return projectionId; }
    public static void setProjectionId(UUID id) { projectionId = id; }
    public static boolean isDragging() { return dragging; }
    public static boolean isHovering() { return hovering; }
    public static int hoverX() { return hoverX; }
    public static int hoverY() { return hoverY; }
    public static int hoverZ() { return hoverZ; }
    public static int dragStartX() { return dragStartX; }
    public static int dragStartY() { return dragStartY; }
    public static int dragStartZ() { return dragStartZ; }

    /**
     * Picks the cell under the cursor. The ray is cast against the projection first, so the player
     * can build on top of their own design, then against the world.
     */
    public static Optional<VoxelRay.Hit> pick(Minecraft mc) {
        if (!RtsCameraController.isActive()) return Optional.empty();
        double[] direction = rayDirection(mc);
        if (direction == null) return Optional.empty();
        double ox = RtsCameraController.publicCameraX();
        double oy = RtsCameraController.publicCameraY();
        double oz = RtsCameraController.publicCameraZ();

        Optional<VoxelRay.Hit> onProjection = VoxelRay.cast(ox, oy, oz,
            direction[0], direction[1], direction[2], REACH, PlanningSession::inProjection);
        if (onProjection.isPresent()) return onProjection;

        return VoxelRay.cast(ox, oy, oz, direction[0], direction[1], direction[2], REACH,
            (x, y, z) -> mc.level != null && mc.level.hasChunkAt(new BlockPos(x, y, z))
                && !mc.level.getBlockState(new BlockPos(x, y, z)).isAir());
    }

    private static boolean inProjection(int x, int y, int z) {
        if (projectionId == null) return false;
        SharedProjectionStore.Entry entry = SharedProjectionStore.get(projectionId);
        if (entry == null) return false;
        String state = entry.blocks.get(new BlockPos(x, y, z));
        return state != null && !ProjectionStates.parse(state).isAir();
    }

    /**
     * The ray direction through the cursor. The camera looks along its yaw and pitch, and the
     * cursor's offset from the screen centre bends that ray, so the pick follows the mouse.
     */
    private static double[] rayDirection(Minecraft mc) {
        double[] cursor = cursorNormalized(mc);
        if (cursor == null) return null;
        float yaw = (float) Math.toRadians(RtsCameraController.publicYaw());
        float pitch = (float) Math.toRadians(RtsCameraController.publicPitch());
        // Vanilla: yaw 0 looks towards -z, positive yaw turns left.
        double forwardX = -Math.sin(yaw) * Math.cos(pitch);
        double forwardY = -Math.sin(pitch);
        double forwardZ = Math.cos(yaw) * Math.cos(pitch);
        // Right and up vectors for the camera's own frame.
        double rightX = Math.cos(yaw);
        double rightZ = Math.sin(yaw);
        double upX = Math.sin(yaw) * Math.sin(pitch);
        double upY = Math.cos(pitch);
        double upZ = -Math.cos(yaw) * Math.sin(pitch);

        double halfFov = Math.toRadians(mc.options.fov().get() / 2.0D);
        double tan = Math.tan(halfFov);
        double offsetX = cursor[0] * tan;
        double offsetY = cursor[1] * tan;

        double dx = forwardX + rightX * offsetX + upX * offsetY;
        double dy = forwardY + upY * offsetY;
        double dz = forwardZ + rightZ * offsetX + upZ * offsetY;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-9D) return null;
        return new double[] { dx / length, dy / length, dz / length };
    }

    /** Cursor position as a -1..1 offset from the screen centre, y up. Null when unavailable. */
    private static double[] cursorNormalized(Minecraft mc) {
        double width = mc.getWindow().getWidth();
        double height = mc.getWindow().getHeight();
        if (width <= 0 || height <= 0) return null;
        double[] cursorX = new double[1];
        double[] cursorY = new double[1];
        org.lwjgl.glfw.GLFW.glfwGetCursorPos(mc.getWindow().getWindow(), cursorX, cursorY);
        double x = (cursorX[0] / width) * 2.0D - 1.0D;
        double y = 1.0D - (cursorY[0] / height) * 2.0D;
        // The vertical extent is narrower, so scale it by the aspect ratio to stay isotropic.
        return new double[] { x * (width / height), y };
    }

    /** Refreshes the hover cell. Called once per client tick while planning. */
    public static void tick(Minecraft mc) {
        if (!RtsCameraController.isActive()) {
            hovering = false;
            dragging = false;
            SWEPT.clear();
            return;
        }
        Optional<VoxelRay.Hit> hit = pick(mc);
        hovering = hit.isPresent();
        if (hit.isEmpty()) {
            dragging = false;
            SWEPT.clear();
            return;
        }
        hoverX = hit.get().adjacentX();
        hoverY = hit.get().adjacentY();
        hoverZ = hit.get().adjacentZ();
        if (dragging && tool == Tool.BRUSH) {
            SWEPT.add(new int[] { hoverX, hoverY, hoverZ });
        }
    }

    public static void beginDrag(Minecraft mc) {
        if (!hovering || projectionId == null) return;
        dragging = true;
        dragStartX = hoverX;
        dragStartY = hoverY;
        dragStartZ = hoverZ;
        SWEPT.clear();
        SWEPT.add(new int[] { hoverX, hoverY, hoverZ });
    }

    /** Ends a drag and sends the resulting edit batch. */
    public static void endDrag(Minecraft mc) {
        if (!dragging) return;
        dragging = false;
        if (projectionId == null) {
            SWEPT.clear();
            return;
        }
        EditTools.Result result = switch (tool) {
            case BRUSH -> EditTools.brush(SWEPT, brushState);
            case FILL -> EditTools.fillBox(dragStartX, dragStartY, dragStartZ, hoverX, hoverY, hoverZ, brushState);
            case ERASE -> EditTools.eraseBox(dragStartX, dragStartY, dragStartZ, hoverX, hoverY, hoverZ);
        };
        SWEPT.clear();
        send(projectionId, result);
    }

    /** Applies a tool result locally and to the server, so the player sees it without a round trip. */
    public static void send(UUID id, EditTools.Result result) {
        if (result == null || result.isEmpty()) return;
        List<ProjectionPayloads.Cell> set = new ArrayList<>();
        List<ProjectionPayloads.Cell> clear = new ArrayList<>();
        for (EditTools.Change change : result.changes()) {
            if (change.state() == null) {
                SharedProjectionStore.applyClear(id, change.x(), change.y(), change.z());
                clear.add(new ProjectionPayloads.Cell(change.x(), change.y(), change.z(), ""));
            } else {
                SharedProjectionStore.applySet(id, change.x(), change.y(), change.z(), change.state());
                set.add(new ProjectionPayloads.Cell(change.x(), change.y(), change.z(), change.state()));
            }
        }
        PacketDistributor.sendToServer(new ProjectionPayloads.Edit(id, set, clear));
    }

    /** Rotates the block under the cursor, or the brush when nothing is under it. */
    public static void rotateAt(Minecraft mc, int quarterTurns) {
        if (projectionId == null) return;
        if (!hovering) {
            setBrushState(EditTools.rotate(brushState, quarterTurns));
            return;
        }
        SharedProjectionStore.Entry entry = SharedProjectionStore.get(projectionId);
        if (entry == null) return;
        String current = entry.blocks.get(new BlockPos(hoverX, hoverY, hoverZ));
        if (current == null) {
            setBrushState(EditTools.rotate(brushState, quarterTurns));
            return;
        }
        send(projectionId, EditTools.replace(hoverX, hoverY, hoverZ, EditTools.rotate(current, quarterTurns)));
    }

    /** Takes the brush from the player's held item, the way a palette pick works. */
    public static void pickFromHand(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) return;
        if (player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem item) {
            setBrushState(ProjectionStates.encode(item.getBlock().defaultBlockState()));
        }
    }

    /** Starts a new shared projection at the hovered cell, so other players see it too. */
    public static void createAt(Minecraft mc) {
        if (!hovering) return;
        projectionId = null;
        PacketDistributor.sendToServer(new ProjectionPayloads.Create(
            new BlockPos(hoverX, hoverY, hoverZ), "projection"));
    }

    public static void clear() {
        dragging = false;
        hovering = false;
        SWEPT.clear();
        projectionId = null;
    }
}

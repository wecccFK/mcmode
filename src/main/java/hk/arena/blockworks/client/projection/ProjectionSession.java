package hk.arena.blockworks.client.projection;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import hk.arena.blockworks.blueprint.Blueprint;
import hk.arena.blockworks.client.BlueprintWorkspace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Reads the client world for the projection. A position outside the loaded area reports null, so the
 * diff reports it as unloaded instead of guessing.
 */
final class ClientWorldStates implements ProjectionDiff.WorldStates {
    private final ClientLevel level;

    ClientWorldStates(ClientLevel level) {
        this.level = level;
    }

    @Override
    public Blueprint.State stateAt(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.hasChunkAt(pos)) return null;
        return toState(level.getBlockState(pos));
    }

    /** Mirrors the blueprint state model: an identifier plus the property values by name. */
    static Blueprint.State toState(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        Map<String, String> properties = new java.util.TreeMap<>();
        for (Property<?> property : state.getProperties()) {
            properties.put(property.getName(), valueName(property, state));
        }
        return new Blueprint.State(id.toString(), properties);
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static String valueName(Property property, BlockState state) {
        return property.getName(state.getValue(property));
    }
}

/** Client-only projection state: where the blueprint sits, what is still missing and which layer is shown. */
public final class ProjectionSession {
    /** Cells re-read from the world each tick. A large blueprint therefore refreshes over several seconds. */
    public static final int SCAN_PER_TICK = 512;
    /** Upper bound on cells drawn in one frame, so a huge blueprint cannot stall the renderer. */
    public static final int DRAW_BUDGET = 6000;

    private static boolean active;
    private static int originX, originY, originZ;
    private static int height;
    private static int layerMin, layerMax;
    private static boolean allLayers = true;
    private static boolean showFinished;
    private static int cursor;
    private static List<ProjectionDiff.Cell> cells = List.of();

    private ProjectionSession() {}

    public static boolean isActive() { return active; }
    public static int originX() { return originX; }
    public static int originY() { return originY; }
    public static int originZ() { return originZ; }
    public static int layerMin() { return layerMin; }
    public static int layerMax() { return layerMax; }
    public static boolean allLayers() { return allLayers; }
    public static boolean showFinished() { return showFinished; }
    public static List<ProjectionDiff.Cell> cells() { return cells; }

    public static void start(Blueprint blueprint, BlockPos origin) {
        originX = origin.getX();
        originY = origin.getY();
        originZ = origin.getZ();
        height = blueprint.height();
        cells = ProjectionDiff.cellsOf(blueprint, originX, originY, originZ);
        cursor = 0;
        allLayers = true;
        showFinished = false;
        applyLayerWindow();
        active = true;
    }

    public static void stop() {
        active = false;
        cells = List.of();
        cursor = 0;
    }

    /** Rebuilds the projection from the current design document, keeping the origin and the layer choice. */
    public static void reload() {
        if (!active) return;
        start(BlueprintWorkspace.document, new BlockPos(originX, originY, originZ));
    }

    public static void toggleAllLayers() {
        allLayers = !allLayers;
        applyLayerWindow();
    }

    public static void toggleShowFinished() {
        showFinished = !showFinished;
    }

    public static void shiftLayer(int delta) {
        if (allLayers) {
            // Stepping a layer means the player wants a single layer, not the whole building.
            allLayers = false;
            layerMin = 0;
            layerMax = 0;
        }
        int span = layerMax - layerMin;
        int next = layerMin + delta;
        if (next < 0) next = 0;
        if (next + span > height - 1) next = Math.max(0, height - 1 - span);
        layerMin = next;
        layerMax = next + span;
    }

    /** Jumps the layer window to the lowest layer that still needs work. Returns false when nothing does. */
    public static boolean jumpToIncompleteLayer() {
        OptionalInt lowest = ProjectionDiff.firstIncompleteLayer(cells);
        if (lowest.isEmpty()) return false;
        int span = layerMax - layerMin;
        layerMin = lowest.getAsInt();
        layerMax = Math.min(height - 1, layerMin + span);
        return true;
    }

    private static void applyLayerWindow() {
        if (allLayers) {
            layerMin = 0;
            layerMax = Math.max(0, height - 1);
        } else {
            layerMin = 0;
            layerMax = 0;
        }
    }

    /** Advances the incremental comparison. Called once per client tick. */
    public static void tick() {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            stop();
            return;
        }
        ProjectionDiff.Scan scan = ProjectionDiff.scan(cells, new ClientWorldStates(mc.level), cursor, SCAN_PER_TICK);
        cells = scan.cells();
        cursor = scan.nextCursor();
    }

    public static List<ProjectionDiff.Cell> visibleCells() {
        return ProjectionDiff.visible(cells, layerMin, layerMax, showFinished);
    }
}

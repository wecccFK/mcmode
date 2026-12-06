package hk.arena.blockworks.shared;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * The server's projection registry, persisted per level. Every projection in the world lives here;
 * clients receive a copy and never write to it directly.
 */
public final class ProjectionRegistry extends SavedData {

    private static final String FILE_NAME = "blockworks_projections";

    private final Map<UUID, SharedProjection> projections = new LinkedHashMap<>();

    public ProjectionRegistry() {}

    /** Server-side lookup. Creates an empty registry the first time it is asked for. */
    public static ProjectionRegistry of(ServerLevel level) {
        DimensionDataStorage storage = level.getDataStorage();
        // The third argument is the data-fix type; this data has no fixes, so null is correct.
        return storage.computeIfAbsent(new SavedData.Factory<>(ProjectionRegistry::new,
            ProjectionRegistry::load, null), FILE_NAME);
    }

    public static ProjectionRegistry load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ProjectionRegistry registry = new ProjectionRegistry();
        ListTag list = tag.getList("projections", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            SharedProjection projection = SharedProjection.load(list.getCompound(i));
            registry.projections.put(projection.id(), projection);
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (SharedProjection projection : projections.values()) list.add(projection.save());
        tag.put("projections", list);
        return tag;
    }

    public Collection<SharedProjection> all() { return projections.values(); }

    public SharedProjection get(UUID id) { return projections.get(id); }

    public SharedProjection create(UUID owner, String name, BlockPos origin) {
        SharedProjection projection = new SharedProjection(UUID.randomUUID(), owner, name,
            origin.getX(), origin.getY(), origin.getZ());
        projections.put(projection.id(), projection);
        setDirty();
        return projection;
    }

    public void remove(UUID id) {
        if (projections.remove(id) != null) setDirty();
    }

    /** Applies one cell edit. Returns false when the projection is full or unknown. */
    public boolean put(UUID id, BlockPos pos, String encoded) {
        SharedProjection projection = projections.get(id);
        if (projection == null) return false;
        boolean ok = projection.put(pos, encoded);
        if (ok) setDirty();
        return ok;
    }

    public boolean removeCell(UUID id, BlockPos pos) {
        SharedProjection projection = projections.get(id);
        if (projection == null) return false;
        projection.remove(pos);
        setDirty();
        return true;
    }

    /** Moves the whole projection. Returns false when the projection is unknown. */
    public boolean move(UUID id, int x, int y, int z) {
        SharedProjection projection = projections.get(id);
        if (projection == null) return false;
        projection.setOrigin(x, y, z);
        setDirty();
        return true;
    }

    public boolean setMode(UUID id, ProjectionPermissions.Mode mode) {
        SharedProjection projection = projections.get(id);
        if (projection == null) return false;
        projection.setMode(mode);
        setDirty();
        return true;
    }

    public boolean setMembers(UUID id, List<UUID> members) {
        SharedProjection projection = projections.get(id);
        if (projection == null) return false;
        projection.members().clear();
        projection.members().addAll(members);
        setDirty();
        return true;
    }

    public List<SharedProjection> visibleTo(UUID viewer, boolean operator) {
        List<SharedProjection> out = new ArrayList<>();
        for (SharedProjection projection : projections.values()) {
            if (ProjectionPermissions.canView(projection.mode(), projection.owner(), viewer, operator,
                projection.members())) out.add(projection);
        }
        return out;
    }
}

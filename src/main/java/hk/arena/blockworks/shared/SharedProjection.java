package hk.arena.blockworks.shared;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One shared projection: the blocks a player has designed, placed in the world. The server owns
 * this; every client renders it, so other players see the same thing.
 *
 * <p>Blocks are keyed by absolute world position. The state is stored as an identifier plus the
 * property values by name, never as a raw integer, so a blueprint survives a registry remap.</p>
 */
public final class SharedProjection {

    /** Upper bound on cells in one projection, so a hostile client cannot exhaust server memory. */
    public static final int MAX_CELLS = 200_000;

    private final UUID id;
    private final UUID owner;
    private String name;
    private int originX, originY, originZ;
    private ProjectionPermissions.Mode mode = ProjectionPermissions.Mode.EVERYONE;
    private final java.util.Set<UUID> members = new java.util.LinkedHashSet<>();
    private final Map<BlockPos, String> blocks = new LinkedHashMap<>();

    public SharedProjection(UUID id, UUID owner, String name, int originX, int originY, int originZ) {
        this.id = id;
        this.owner = owner;
        this.name = name == null ? "projection" : name;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
    }

    public UUID id() { return id; }
    public UUID owner() { return owner; }
    public String name() { return name; }
    public void setName(String value) { name = value == null ? "projection" : value; }
    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public void setOrigin(int x, int y, int z) { originX = x; originY = y; originZ = z; }
    public ProjectionPermissions.Mode mode() { return mode; }
    public void setMode(ProjectionPermissions.Mode value) { mode = value == null ? ProjectionPermissions.Mode.EVERYONE : value; }
    public java.util.Set<UUID> members() { return members; }
    public int size() { return blocks.size(); }
    public Map<BlockPos, String> blocks() { return blocks; }

    /** Serialises a block state the same way the blueprint model does: id plus named properties. */
    public static String encodeState(BlockState state) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        StringBuilder out = new StringBuilder(key.toString());
        boolean first = true;
        for (net.minecraft.world.level.block.state.properties.Property<?> property : state.getProperties()) {
            out.append(first ? '[' : ',').append(property.getName()).append('=')
                .append(nameOf(property, state));
            first = false;
        }
        if (!first) out.append(']');
        return out.toString();
    }
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static String nameOf(net.minecraft.world.level.block.state.properties.Property property, BlockState state) {
        return property.getName(state.getValue(property));
    }

    /** Puts one cell. Returns false when the projection is already full. */
    public boolean put(BlockPos pos, String encoded) {
        if (!blocks.containsKey(pos) && blocks.size() >= MAX_CELLS) return false;
        blocks.put(pos.immutable(), encoded);
        return true;
    }

    public void remove(BlockPos pos) {
        blocks.remove(pos);
    }

    public void clearBlocks() {
        blocks.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putUUID("owner", owner);
        tag.putString("name", name);
        tag.putInt("originX", originX);
        tag.putInt("originY", originY);
        tag.putInt("originZ", originZ);
        tag.putString("mode", ProjectionPermissions.write(mode));
        ListTag memberList = new ListTag();
        for (UUID member : members) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("uuid", member);
            memberList.add(entry);
        }
        tag.put("members", memberList);
        ListTag blockList = new ListTag();
        for (Map.Entry<BlockPos, String> entry : blocks.entrySet()) {
            CompoundTag cell = new CompoundTag();
            cell.putInt("x", entry.getKey().getX());
            cell.putInt("y", entry.getKey().getY());
            cell.putInt("z", entry.getKey().getZ());
            cell.putString("state", entry.getValue());
            blockList.add(cell);
        }
        tag.put("blocks", blockList);
        return tag;
    }

    public static SharedProjection load(CompoundTag tag) {
        UUID id = tag.hasUUID("id") ? tag.getUUID("id") : UUID.randomUUID();
        UUID owner = tag.hasUUID("owner") ? tag.getUUID("owner") : new UUID(0L, 0L);
        SharedProjection projection = new SharedProjection(id, owner,
            tag.getString("name"),
            tag.getInt("originX"), tag.getInt("originY"), tag.getInt("originZ"));
        projection.mode = ProjectionPermissions.parse(tag.getString("mode"));
        ListTag memberList = tag.getList("members", Tag.TAG_COMPOUND);
        for (int i = 0; i < memberList.size(); i++) {
            CompoundTag entry = memberList.getCompound(i);
            if (entry.hasUUID("uuid")) projection.members.add(entry.getUUID("uuid"));
        }
        ListTag blockList = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blockList.size(); i++) {
            CompoundTag cell = blockList.getCompound(i);
            projection.blocks.put(new BlockPos(cell.getInt("x"), cell.getInt("y"), cell.getInt("z")).immutable(),
                cell.getString("state"));
        }
        return projection;
    }

    /** Copy used when sending to a client, so the network handler never mutates server state. */
    public SharedProjection copy() {
        SharedProjection clone = new SharedProjection(id, owner, name, originX, originY, originZ);
        clone.mode = mode;
        clone.members.addAll(members);
        clone.blocks.putAll(blocks);
        return clone;
    }

    @Override
    public String toString() {
        return "SharedProjection[" + name + " " + blocks.size() + " cells, mode=" + mode + "]";
    }
}

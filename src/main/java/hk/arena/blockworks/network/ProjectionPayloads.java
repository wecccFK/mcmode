package hk.arena.blockworks.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import hk.arena.blockworks.Blockworks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Payload types and codecs for the shared projection.
 *
 * <p>Hand-written rather than composed: the wire format stays explicit, and a projection can carry
 * tens of thousands of cells, so the encoding must be predictable.</p>
 */
public final class ProjectionPayloads {

    public static final ResourceLocation SYNC_ID = ResourceLocation.fromNamespaceAndPath(Blockworks.ID, "projection_sync");
    public static final ResourceLocation EDIT_ID = ResourceLocation.fromNamespaceAndPath(Blockworks.ID, "projection_edit");
    public static final ResourceLocation REMOVE_ID = ResourceLocation.fromNamespaceAndPath(Blockworks.ID, "projection_remove");
    public static final ResourceLocation MANAGE_ID = ResourceLocation.fromNamespaceAndPath(Blockworks.ID, "projection_manage");
    public static final ResourceLocation CREATE_ID = ResourceLocation.fromNamespaceAndPath(Blockworks.ID, "projection_create");

    /** Longest state string accepted, so a malformed packet cannot allocate unbounded memory. */
    private static final int MAX_STATE_LENGTH = 512;
    /** Most cells one packet may carry. A drag is batched into several packets when it exceeds this. */
    public static final int MAX_CELLS_PER_PACKET = 20_000;

    private ProjectionPayloads() {}

    /** One cell as it travels over the wire. */
    public record Cell(int x, int y, int z, String state) {

        public static final StreamCodec<RegistryFriendlyByteBuf, Cell> CODEC = StreamCodec.of(
            (buf, cell) -> {
                buf.writeInt(cell.x());
                buf.writeInt(cell.y());
                buf.writeInt(cell.z());
                buf.writeUtf(cell.state(), MAX_STATE_LENGTH);
            },
            buf -> new Cell(buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readUtf(MAX_STATE_LENGTH)));

        public BlockPos pos() { return new BlockPos(x, y, z); }
    }

    /** A full projection snapshot: sent when a player joins, and whenever the structure is replaced. */
    public record Sync(UUID id, UUID owner, String name, int originX, int originY, int originZ,
                       String mode, List<UUID> members, List<Cell> cells) implements CustomPacketPayload {

        public static final Type<Sync> TYPE = new Type<>(SYNC_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUUID(value.id());
                buf.writeUUID(value.owner());
                buf.writeUtf(value.name(), 64);
                buf.writeInt(value.originX());
                buf.writeInt(value.originY());
                buf.writeInt(value.originZ());
                buf.writeUtf(value.mode(), 32);
                buf.writeVarInt(value.members().size());
                for (UUID member : value.members()) buf.writeUUID(member);
                buf.writeVarInt(value.cells().size());
                for (Cell cell : value.cells()) Cell.CODEC.encode(buf, cell);
            },
            buf -> {
                UUID id = buf.readUUID();
                UUID owner = buf.readUUID();
                String name = buf.readUtf(64);
                int ox = buf.readInt(), oy = buf.readInt(), oz = buf.readInt();
                String mode = buf.readUtf(32);
                int memberCount = buf.readVarInt();
                List<UUID> members = new ArrayList<>(Math.min(memberCount, 1024));
                for (int i = 0; i < memberCount; i++) members.add(buf.readUUID());
                int cellCount = buf.readVarInt();
                List<Cell> cells = new ArrayList<>(Math.min(cellCount, MAX_CELLS_PER_PACKET));
                for (int i = 0; i < cellCount; i++) cells.add(Cell.CODEC.decode(buf));
                return new Sync(id, owner, name, ox, oy, oz, mode, members, cells);
            });

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A batch of cell edits from one drag. Batching keeps a fast drag from flooding the connection. */
    public record Edit(UUID id, List<Cell> set, List<Cell> clear) implements CustomPacketPayload {

        public static final Type<Edit> TYPE = new Type<>(EDIT_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUUID(value.id());
                buf.writeVarInt(value.set().size());
                for (Cell cell : value.set()) Cell.CODEC.encode(buf, cell);
                buf.writeVarInt(value.clear().size());
                for (Cell cell : value.clear()) Cell.CODEC.encode(buf, cell);
            },
            buf -> {
                UUID id = buf.readUUID();
                int setCount = buf.readVarInt();
                List<Cell> set = new ArrayList<>(Math.min(setCount, MAX_CELLS_PER_PACKET));
                for (int i = 0; i < setCount; i++) set.add(Cell.CODEC.decode(buf));
                int clearCount = buf.readVarInt();
                List<Cell> clear = new ArrayList<>(Math.min(clearCount, MAX_CELLS_PER_PACKET));
                for (int i = 0; i < clearCount; i++) clear.add(Cell.CODEC.decode(buf));
                return new Edit(id, set, clear);
            });

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Removes a whole projection. */
    public record Remove(UUID id) implements CustomPacketPayload {

        public static final Type<Remove> TYPE = new Type<>(REMOVE_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeUUID(value.id()),
            buf -> new Remove(buf.readUUID()));

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Permission changes. Only the owner or an operator is accepted server-side. */
    public record Manage(UUID id, String mode, List<UUID> members, boolean remove) implements CustomPacketPayload {

        public static final Type<Manage> TYPE = new Type<>(MANAGE_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, Manage> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUUID(value.id());
                buf.writeUtf(value.mode(), 32);
                buf.writeBoolean(value.remove());
                buf.writeVarInt(value.members().size());
                for (UUID member : value.members()) buf.writeUUID(member);
            },
            buf -> {
                UUID id = buf.readUUID();
                String mode = buf.readUtf(32);
                boolean remove = buf.readBoolean();
                int count = buf.readVarInt();
                List<UUID> members = new ArrayList<>(Math.min(count, 1024));
                for (int i = 0; i < count; i++) members.add(buf.readUUID());
                return new Manage(id, mode, members, remove);
            });

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Asks the server for a new projection at a position. The server assigns the id and the owner. */
    public record Create(BlockPos origin, String name) implements CustomPacketPayload {

        public static final Type<Create> TYPE = new Type<>(CREATE_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, Create> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeBlockPos(value.origin());
                buf.writeUtf(value.name(), 64);
            },
            buf -> new Create(buf.readBlockPos(), buf.readUtf(64)));

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}

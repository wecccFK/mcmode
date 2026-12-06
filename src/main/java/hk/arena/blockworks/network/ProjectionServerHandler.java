package hk.arena.blockworks.network;

import java.util.List;
import java.util.UUID;

import hk.arena.blockworks.shared.ProjectionPermissions;
import hk.arena.blockworks.shared.ProjectionRegistry;
import hk.arena.blockworks.shared.SharedProjection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server side of the shared projection. Every permission decision happens here; the client is
 * never trusted, because a projection is visible to everyone by default.
 */
public final class ProjectionServerHandler {

    private ProjectionServerHandler() {}

    /** Sends every projection the player may see. Called on login and after a respawn. */
    public static void sendAllTo(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ProjectionRegistry registry = ProjectionRegistry.of(level);
        for (SharedProjection projection : registry.visibleTo(player.getUUID(), player.hasPermissions(2))) {
            PacketDistributor.sendToPlayer(player, toSync(projection));
        }
    }

    public static ProjectionPayloads.Sync toSync(SharedProjection projection) {
        List<ProjectionPayloads.Cell> cells = new java.util.ArrayList<>(projection.blocks().size());
        for (java.util.Map.Entry<BlockPos, String> entry : projection.blocks().entrySet()) {
            cells.add(new ProjectionPayloads.Cell(entry.getKey().getX(), entry.getKey().getY(),
                entry.getKey().getZ(), entry.getValue()));
        }
        return new ProjectionPayloads.Sync(projection.id(), projection.owner(), projection.name(),
            projection.originX(), projection.originY(), projection.originZ(),
            ProjectionPermissions.write(projection.mode()), List.copyOf(projection.members()), cells);
    }

    public static void onEdit(ProjectionPayloads.Edit payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        ProjectionRegistry registry = ProjectionRegistry.of(level);
        SharedProjection projection = registry.get(payload.id());
        if (projection == null) return;
        if (!ProjectionPermissions.canEdit(projection.mode(), projection.owner(), player.getUUID(),
            player.hasPermissions(2), projection.members())) return;

        boolean changed = false;
        for (ProjectionPayloads.Cell cell : payload.clear()) {
            registry.removeCell(payload.id(), cell.pos());
            changed = true;
        }
        for (ProjectionPayloads.Cell cell : payload.set()) {
            if (registry.put(payload.id(), cell.pos(), cell.state())) changed = true;
        }
        if (!changed) return;
        // Everyone nearby sees the edit immediately; the snapshot is only re-sent on join.
        PacketDistributor.sendToPlayersNear(level, player, 128.0D, player.getY(), player.getZ(), 128.0D, payload);
    }

    public static void onManage(ProjectionPayloads.Manage payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        ProjectionRegistry registry = ProjectionRegistry.of(level);
        SharedProjection projection = registry.get(payload.id());
        if (projection == null) return;
        if (!ProjectionPermissions.canManage(projection.mode(), projection.owner(),
            player.getUUID(), player.hasPermissions(2))) return;

        if (payload.remove()) {
            registry.remove(payload.id());
            PacketDistributor.sendToAllPlayers(new ProjectionPayloads.Remove(payload.id()));
            return;
        }
        registry.setMode(payload.id(), ProjectionPermissions.parse(payload.mode()));
        registry.setMembers(payload.id(), payload.members());
        // A permission change can reveal or hide a projection, so every client gets a fresh snapshot.
        PacketDistributor.sendToAllPlayers(toSync(projection));
    }

    public static void onRemove(ProjectionPayloads.Remove payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        ProjectionRegistry registry = ProjectionRegistry.of(level);
        SharedProjection projection = registry.get(payload.id());
        if (projection == null) return;
        if (!ProjectionPermissions.canManage(projection.mode(), projection.owner(),
            player.getUUID(), player.hasPermissions(2))) return;
        registry.remove(payload.id());
        PacketDistributor.sendToAllPlayers(payload);
    }

    /** Creates a projection owned by the player and tells everyone. */
    public static void onCreate(ProjectionPayloads.Create payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        create(player, payload.name(), payload.origin());
    }

    /** Creates a projection owned by the player and tells everyone. */
    public static UUID create(ServerPlayer player, String name, BlockPos origin) {
        ProjectionRegistry registry = ProjectionRegistry.of(player.serverLevel());
        SharedProjection projection = registry.create(player.getUUID(), name, origin);
        PacketDistributor.sendToAllPlayers(toSync(projection));
        return projection.id();
    }
}

package hk.arena.blockworks.network;

import hk.arena.blockworks.client.projection.PlanningSession;
import hk.arena.blockworks.client.projection.SharedProjectionStore;
import hk.arena.blockworks.shared.ProjectionPermissions;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client side of the shared projection: keeps the local mirror in step with the server. */
public final class ProjectionClientHandler {

    private ProjectionClientHandler() {}

    public static void onSync(ProjectionPayloads.Sync payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            SharedProjectionStore.Entry entry = new SharedProjectionStore.Entry(payload.id(), payload.owner(),
                payload.name(), payload.originX(), payload.originY(), payload.originZ());
            entry.mode = ProjectionPermissions.parse(payload.mode());
            entry.members.addAll(payload.members());
            for (ProjectionPayloads.Cell cell : payload.cells()) {
                entry.blocks.put(cell.pos().immutable(), cell.state());
            }
            SharedProjectionStore.put(entry);
            // A projection the player just created becomes the one they are editing.
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player != null && payload.owner().equals(mc.player.getUUID())
                && PlanningSession.projectionId() == null) {
                PlanningSession.setProjectionId(payload.id());
            }
        });
    }

    public static void onEdit(ProjectionPayloads.Edit payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            for (ProjectionPayloads.Cell cell : payload.clear()) {
                SharedProjectionStore.applyClear(payload.id(), cell.x(), cell.y(), cell.z());
            }
            for (ProjectionPayloads.Cell cell : payload.set()) {
                SharedProjectionStore.applySet(payload.id(), cell.x(), cell.y(), cell.z(), cell.state());
            }
        });
    }

    public static void onRemove(ProjectionPayloads.Remove payload, IPayloadContext context) {
        context.enqueueWork(() -> SharedProjectionStore.remove(payload.id()));
    }
}

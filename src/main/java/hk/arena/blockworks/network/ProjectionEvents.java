package hk.arena.blockworks.network;

import hk.arena.blockworks.Blockworks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the projection payloads and keeps joining players in sync. */
@EventBusSubscriber(modid = Blockworks.ID)
public final class ProjectionEvents {

    private ProjectionEvents() {}

    /** Mod bus: payload registration. */
    @EventBusSubscriber(modid = Blockworks.ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Mod {
        private Mod() {}

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar registrar = event.registrar(Blockworks.ID).versioned("1");
            registrar.playToServer(ProjectionPayloads.Edit.TYPE, ProjectionPayloads.Edit.CODEC,
                ProjectionServerHandler::onEdit);
            registrar.playToServer(ProjectionPayloads.Manage.TYPE, ProjectionPayloads.Manage.CODEC,
                ProjectionServerHandler::onManage);
            registrar.playToServer(ProjectionPayloads.Remove.TYPE, ProjectionPayloads.Remove.CODEC,
                ProjectionServerHandler::onRemove);
            registrar.playToServer(ProjectionPayloads.Create.TYPE, ProjectionPayloads.Create.CODEC,
                ProjectionServerHandler::onCreate);
            registrar.playToClient(ProjectionPayloads.Sync.TYPE, ProjectionPayloads.Sync.CODEC,
                ProjectionClientHandler::onSync);
            registrar.playToClient(ProjectionPayloads.Edit.TYPE, ProjectionPayloads.Edit.CODEC,
                ProjectionClientHandler::onEdit);
            registrar.playToClient(ProjectionPayloads.Remove.TYPE, ProjectionPayloads.Remove.CODEC,
                ProjectionClientHandler::onRemove);
        }
    }

    /** Game bus: a joining player needs the current projections, otherwise they see nothing. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            ProjectionServerHandler.sendAllTo(player);
        }
    }

    /** After a respawn the client has a fresh world, so the snapshots must go out again. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            ProjectionServerHandler.sendAllTo(player);
        }
    }

    /** Changing dimension drops the client world, so the new dimension's projections are sent. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            ProjectionServerHandler.sendAllTo(player);
        }
    }
}

package hk.arena.blockworks.project;

import hk.arena.blockworks.Blockworks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Server side handling of a notice board. The client never decides ownership: every claim, refusal
 * and release happens here against the block entity.
 */
@EventBusSubscriber(modid = Blockworks.ID)
public final class NoticeBoardEvents {
    private NoticeBoardEvents() {}

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (level.isClientSide()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(level.getBlockState(event.getPos()).getBlock() instanceof NoticeBoardBlock)) return;
        if (!(level.getBlockEntity(event.getPos()) instanceof NoticeBoardBlockEntity board)) return;

        // The board handles the click itself; nothing else may act on it.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        long now = level.getGameTime();
        boolean operator = player.hasPermissions(2);

        if (!board.isBound()) {
            if (!ProjectBinding.canClaim(false)) return;
            String projectId = ProjectBinding.projectIdFor(player.getUUID(), now);
            board.bind(player.getUUID(), projectId, player.getGameProfile().getName(), now);
            player.sendSystemMessage(Component.translatable("blockworks.board.bound",
                board.getName(), board.getProjectId()));
            return;
        }

        if (!ProjectBinding.canModify(board.getOwner(), player.getUUID(), operator)) {
            player.sendSystemMessage(Component.translatable("blockworks.board.not_owner"));
            return;
        }

        if (!player.isShiftKeyDown()) {
            // Any ordinary click clears a pending release, so a stray click never frees a board later.
            board.clearArmedRelease();
            player.sendSystemMessage(Component.translatable("blockworks.board.info",
                board.getName(), board.getProjectId(),
                ProjectBinding.MAX_HORIZONTAL_REACH, ProjectBinding.MAX_VERTICAL_REACH));
            return;
        }

        if (ProjectBinding.releaseConfirmed(board.getReleaseArmedAt(), now)) {
            String name = board.getName();
            board.release();
            player.sendSystemMessage(Component.translatable("blockworks.board.released", name));
            return;
        }

        board.armRelease(now);
        player.sendSystemMessage(Component.translatable("blockworks.board.release_armed",
            ProjectBinding.RELEASE_CONFIRM_TICKS / 20L));
    }
}

package hk.arena.blockworks.client.projection;

import java.util.Map;

import hk.arena.blockworks.Blockworks;
import hk.arena.blockworks.client.BlueprintWorkspace;
import hk.arena.blockworks.client.ClientRegistration;
import hk.arena.blockworks.client.rts.RtsCameraController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Key handling and the status read-out for the projection. */
@EventBusSubscriber(modid = Blockworks.ID, value = Dist.CLIENT)
public final class ProjectionEvents {
    private static final int PANEL = 0xCC0E2233;
    private static final int GOLD = 0xFFE7C98B;
    private static final int WHITE = 0xFFF2F5F7;
    private static final int TEAL = 0xFF5FD3B6;
    private static final int RED = 0xFFE04F4F;

    private ProjectionEvents() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ClientRegistration.PROJECTION_ANCHOR.consumeClick()) anchor(mc);
        while (ClientRegistration.PROJECTION_CLEAR.consumeClick()) {
            ProjectionSession.stop();
            say(mc, "blockworks.projection.cleared");
        }
        while (ClientRegistration.PROJECTION_RELOAD.consumeClick()) {
            ProjectionSession.reload();
            say(mc, "blockworks.projection.reloaded");
        }
        while (ClientRegistration.PROJECTION_LAYER_UP.consumeClick()) ProjectionSession.shiftLayer(1);
        while (ClientRegistration.PROJECTION_LAYER_DOWN.consumeClick()) ProjectionSession.shiftLayer(-1);
        while (ClientRegistration.PROJECTION_ALL_LAYERS.consumeClick()) ProjectionSession.toggleAllLayers();
        while (ClientRegistration.PROJECTION_SHOW_FINISHED.consumeClick()) ProjectionSession.toggleShowFinished();
        while (ClientRegistration.PROJECTION_NEXT_INCOMPLETE.consumeClick()) {
            if (!ProjectionSession.jumpToIncompleteLayer()) say(mc, "blockworks.projection.nothing_left");
        }
        ProjectionSession.tick();
    }

    private static void anchor(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        if (!(mc.hitResult instanceof BlockHitResult hit)) {
            say(mc, "blockworks.projection.need_block");
            return;
        }
        // The blueprint starts against the face the player is looking at.
        BlockPos origin = hit.getBlockPos().relative(hit.getDirection());
        ProjectionSession.start(BlueprintWorkspace.document, origin);
        say(mc, "blockworks.projection.anchored");
    }

    private static void say(Minecraft mc, String key) {
        if (mc.player != null) mc.player.displayClientMessage(Component.translatable(key), false);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!ProjectionSession.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics graphics = event.getGuiGraphics();
        Map<ProjectionDiff.Status, Integer> counts = ProjectionDiff.countByStatus(ProjectionSession.cells());
        // The planning camera owns the top corner; the projection panel sits below it.
        int x = 8, y = RtsCameraController.isActive() ? 76 : 8;
        graphics.fill(x - 4, y - 4, x + 268, y + 56, PANEL);
        graphics.drawString(mc.font, Component.translatable("blockworks.projection.title"), x, y, GOLD);
        graphics.drawString(mc.font, Component.literal(String.format("原点 %d, %d, %d  方块 %d",
            ProjectionSession.originX(), ProjectionSession.originY(), ProjectionSession.originZ(),
            ProjectionSession.cells().size())), x, y + 12, WHITE);
        graphics.drawString(mc.font, Component.literal(String.format("层 %d–%d%s  已建 %d  缺 %d  错 %d  未加载 %d",
            ProjectionSession.layerMin(), ProjectionSession.layerMax(),
            ProjectionSession.allLayers() ? "（全部）" : "",
            counts.get(ProjectionDiff.Status.MATCH),
            counts.get(ProjectionDiff.Status.MISSING),
            counts.get(ProjectionDiff.Status.WRONG),
            counts.get(ProjectionDiff.Status.UNLOADED))), x, y + 24,
            counts.get(ProjectionDiff.Status.WRONG) > 0 ? RED : TEAL);
        graphics.drawString(mc.font, Component.translatable("blockworks.projection.hint"), x, y + 36, WHITE);
    }
}

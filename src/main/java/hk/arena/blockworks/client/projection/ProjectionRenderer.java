package hk.arena.blockworks.client.projection;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hk.arena.blockworks.Blockworks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws the projection as outline boxes. Boxes rather than block models on purpose: they need no
 * model baking, no custom render type and no GL state, so they survive Sodium, Iris and shader packs
 * unchanged. Coloured by status so the player can read what is still missing at a glance.
 */
@EventBusSubscriber(modid = Blockworks.ID, value = Dist.CLIENT)
public final class ProjectionRenderer {
    private static final AABB UNIT = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
    // Teal for work to do, red for a wrong block, soft green for something already finished.
    private static final float[] MISSING = { 0x5F / 255.0F, 0xD3 / 255.0F, 0xB6 / 255.0F };
    private static final float[] WRONG = { 0xE0 / 255.0F, 0x4F / 255.0F, 0x4F / 255.0F };
    private static final float[] MATCH = { 0x7A / 255.0F, 0xC0 / 255.0F, 0x7A / 255.0F };

    private ProjectionRenderer() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (!ProjectionSession.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        List<ProjectionDiff.Cell> visible = ProjectionSession.visibleCells();
        if (visible.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        Frustum frustum = event.getFrustum();

        int drawn = 0;
        for (ProjectionDiff.Cell cell : visible) {
            if (drawn >= ProjectionSession.DRAW_BUDGET) break;
            if (!frustum.isVisible(new AABB(cell.x(), cell.y(), cell.z(),
                cell.x() + 1.0D, cell.y() + 1.0D, cell.z() + 1.0D))) continue;
            float[] color = colorOf(cell.status());
            pose.pushPose();
            pose.translate(cell.x() - camera.x, cell.y() - camera.y, cell.z() - camera.z);
            LevelRenderer.renderLineBox(pose, consumer, UNIT, color[0], color[1], color[2], 1.0F);
            pose.popPose();
            drawn++;
        }
        buffers.endBatch(RenderType.lines());
    }

    private static float[] colorOf(ProjectionDiff.Status status) {
        return switch (status) {
            case MISSING -> MISSING;
            case WRONG -> WRONG;
            default -> MATCH;
        };
    }
}

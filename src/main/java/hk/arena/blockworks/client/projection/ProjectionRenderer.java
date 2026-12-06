package hk.arena.blockworks.client.projection;

import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hk.arena.blockworks.Blockworks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws shared projections as translucent baked block models, the way a projection mod does: a
 * staircase reads as a staircase, a door reads as a door.
 *
 * <p>The quads are written by hand rather than through {@code renderModel}, because that path
 * hardcodes an opaque vertex colour. Writing them directly gives the hologram its alpha and its
 * status tint while still using only the public vertex API: a vanilla {@link RenderType}, the baked
 * model, and the standard {@link VertexConsumer}. No GL state is touched and no custom render type
 * is installed, so Sodium and Iris keep working.</p>
 */
@EventBusSubscriber(modid = Blockworks.ID, value = Dist.CLIENT)
public final class ProjectionRenderer {

    /** Cells drawn in one frame. A huge projection is clipped rather than stalling the frame. */
    public static final int DRAW_BUDGET = 8_000;
    /** How far from the camera a cell is still drawn, in blocks. */
    private static final double DRAW_DISTANCE = 192.0D;
    /** Ints per vertex in the baked quad format: position, colour, uv, overlay, light, normal. */
    private static final int VERTEX_INTS = 8;
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final float[] MISSING = { 1.0F, 1.0F, 1.0F };
    private static final float[] MATCH = { 0.55F, 1.0F, 0.6F };
    private static final float[] UNLOADED = { 0.6F, 0.6F, 0.9F };

    /** Hologram alpha. Low enough to see the world behind, high enough to read the shape. */
    private static final float ALPHA = 0.62F;

    private static final RandomSource RANDOM = RandomSource.create();

    private ProjectionRenderer() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // After translucent blocks, so holograms blend over water and glass rather than under them.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (SharedProjectionStore.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        Frustum frustum = event.getFrustum();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.translucent();
        VertexConsumer consumer = buffers.getBuffer(type);
        BlockRenderDispatcher dispatcher = mc.getBlockRenderer();

        int drawn = 0;
        double limitSquared = DRAW_DISTANCE * DRAW_DISTANCE;
        for (SharedProjectionStore.Entry entry : SharedProjectionStore.all().values()) {
            for (Map.Entry<BlockPos, String> cell : entry.blocks.entrySet()) {
                if (drawn >= DRAW_BUDGET) break;
                BlockPos pos = cell.getKey();
                double dx = pos.getX() + 0.5D - camera.x;
                double dy = pos.getY() + 0.5D - camera.y;
                double dz = pos.getZ() + 0.5D - camera.z;
                if (dx * dx + dy * dy + dz * dz > limitSquared) continue;
                if (!frustum.isVisible(new AABB(pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1.0D, pos.getY() + 1.0D, pos.getZ() + 1.0D))) continue;

                BlockState state = ProjectionStates.parse(cell.getValue());
                if (state.isAir()) continue;
                BakedModel model = dispatcher.getBlockModel(state);
                float[] tint = tintFor(mc, pos);

                pose.pushPose();
                pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                drawModel(pose, consumer, model, state, tint);
                pose.popPose();
                drawn++;
            }
        }
        buffers.endBatch(type);
    }

    /** Writes every quad of the model, once per direction, plus the unculled pass. */
    private static void drawModel(PoseStack pose, VertexConsumer consumer, BakedModel model,
                                  BlockState state, float[] tint) {
        PoseStack.Pose last = pose.last();
        RANDOM.setSeed(42L);
        for (Direction direction : Direction.values()) {
            writeQuads(last, consumer, model.getQuads(state, direction, RANDOM), tint);
        }
        writeQuads(last, consumer, model.getQuads(state, null, RANDOM), tint);
    }

    private static void writeQuads(PoseStack.Pose pose, VertexConsumer consumer, List<BakedQuad> quads,
                                   float[] tint) {
        int red = toByte(tint[0]);
        int green = toByte(tint[1]);
        int blue = toByte(tint[2]);
        int alpha = toByte(ALPHA);
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            // A malformed quad would desynchronise every later vertex, so skip it whole.
            if (data.length < VERTEX_INTS * 4) continue;
            for (int vertex = 0; vertex < 4; vertex++) {
                int base = vertex * VERTEX_INTS;
                consumer.addVertex(pose, data[base] / 16.0F, data[base + 1] / 16.0F, data[base + 2] / 16.0F)
                    .setColor(red, green, blue, alpha)
                    .setUv(data[base + 4] / 16.0F, data[base + 5] / 16.0F)
                    .setOverlay(0)
                    .setLight(FULL_BRIGHT)
                    .setNormal(pose, quad.getDirection().getStepX(),
                        quad.getDirection().getStepY(), quad.getDirection().getStepZ());
            }
        }
    }

    /**
     * Whether the world already holds the block this cell asks for. A cell that is still air is
     * work to do; anything else is either finished or in the way.
     */
    private static float[] tintFor(Minecraft mc, BlockPos pos) {
        if (mc.level == null || !mc.level.hasChunkAt(pos)) return UNLOADED;
        return mc.level.getBlockState(pos).isAir() ? MISSING : MATCH;
    }

    private static int toByte(float value) {
        int v = (int) (value * 255.0F);
        return v < 0 ? 0 : Math.min(v, 255);
    }
}

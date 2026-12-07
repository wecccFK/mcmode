package cn.blockforge.generated.rtsrtsg326464161;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.*;

final class GhostRenderer {
    private static final double DISTANCE_SQ=96*96;
    private static final int MODEL_LIMIT=4096, ITEM_LIMIT=384, OUTLINE_LIMIT=1024;
    private static final Map<SectionPos,Set<BlockPos>> SECTIONS=new HashMap<>();
    private static final List<NavigableMap<Integer,Integer>> AXES=List.of(new TreeMap<>(),new TreeMap<>(),new TreeMap<>());
    private static final RandomSource RANDOM=RandomSource.create();
    private static final RenderType GHOST=Layers.ghost();
    private record Sample(BlockPos pos,int kind,double distance) {}
    private static final int BLOCK=0, ITEM=1, OCCUPIED=2, DONE=3;

    private abstract static class Layers extends RenderType {
        private Layers() { super("workshop_unused",DefaultVertexFormat.BLOCK,VertexFormat.Mode.QUADS,0,false,false,()->{},()->{}); }
        static RenderType ghost() {
            return create("workshop_ghost",DefaultVertexFormat.BLOCK,VertexFormat.Mode.QUADS,1536,false,true,
                    CompositeState.builder().setShaderState(RENDERTYPE_TRANSLUCENT_SHADER).setTextureState(BLOCK_SHEET_MIPPED)
                            .setLightmapState(LIGHTMAP).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                            .setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    static void clear() { SECTIONS.clear(); AXES.forEach(Map::clear); }
    static void update(BlockPos pos,WorkshopClient.Cell value) {
        var section=SectionPos.of(pos);
        if (value==null) {
            var cells=SECTIONS.get(section);
            if (cells==null||!cells.remove(pos)) return;
            if (cells.isEmpty()) SECTIONS.remove(section);
            axisUpdate(pos,-1);
        } else if (SECTIONS.computeIfAbsent(section,key->new LinkedHashSet<>()).add(pos)) axisUpdate(pos,1);
    }
    private static void axisUpdate(BlockPos p,int delta) {
        count(AXES.get(0),p.getX(),delta);
        count(AXES.get(1),p.getY(),delta);
        count(AXES.get(2),p.getZ(),delta);
    }
    private static void count(Map<Integer,Integer> axis,int coordinate,int delta) {
        int total=axis.getOrDefault(coordinate,0)+delta;
        if (total==0) axis.remove(coordinate); else axis.put(coordinate,total);
    }
    static boolean fits(BlockPos p) {
        return fits(AXES.get(0),p.getX())&&fits(AXES.get(1),p.getY())&&fits(AXES.get(2),p.getZ());
    }
    private static boolean fits(NavigableMap<Integer,Integer> axis,int value) {
        return axis.isEmpty()||Math.max(axis.lastKey(),value)-Math.min(axis.firstKey(),value)<64;
    }

    static void render(RenderLevelStageEvent e,Minecraft mc,PoseStack pose,MultiBufferSource.BufferSource buffers,Vec3 camera) {
        if (SECTIONS.isEmpty()) return;
        var level=mc.level;
        var candidates=new ArrayList<Sample>();
        for (var section:SECTIONS.entrySet()) {
            var sec=section.getKey();
            if (sec.center().distToCenterSqr(camera.x,camera.y,camera.z)>112*112) continue;
            var box=new AABB(sec.minBlockX(),sec.minBlockY(),sec.minBlockZ(),sec.maxBlockX()+1,sec.maxBlockY()+1,sec.maxBlockZ()+1).inflate(1);
            if (e.getFrustum()!=null&&!e.getFrustum().isVisible(box)) continue;
            for (var p:section.getValue()) {
                double d=p.distToCenterSqr(camera.x,camera.y,camera.z);
                if (d>DISTANCE_SQ||!level.isLoaded(p)) continue;
                if (e.getFrustum()!=null&&!e.getFrustum().isVisible(new AABB(p).inflate(.5))) continue;
                var expected=WorkshopClient.plan.get(p); var actual=level.getBlockState(p);
                int kind=expected==null?ITEM:actual==expected?DONE:(actual.isAir()||(actual.canBeReplaced()&&actual.getFluidState().isEmpty()))?BLOCK:OCCUPIED;
                if (kind!=DONE||WorkshopClient.showDone) candidates.add(new Sample(p,kind,d));
            }
        }
        candidates.sort(Comparator.comparingInt((Sample s)->WorkshopClient.flying&&s.pos().getY()==WorkshopClient.layer?0:1)
                .thenComparingDouble(Sample::distance));
        var dispatcher=mc.getBlockRenderer();
        var outlines=new ArrayList<Sample>();
        var itemModels=new ArrayList<Sample>();
        var ghosts=new ArrayList<Sample>();
        for (var s:candidates) {
            var expected=WorkshopClient.plan.get(s.pos());
            if (s.kind()==DONE||s.kind()==OCCUPIED||expected!=null&&expected.getRenderShape()!=RenderShape.MODEL) {
                if (outlines.size()<OUTLINE_LIMIT) outlines.add(s);
            }
            if (s.kind()==ITEM) { if (itemModels.size()<ITEM_LIMIT) itemModels.add(s); }
            else if (s.kind()!=DONE&&expected.getRenderShape()==RenderShape.MODEL&&ghosts.size()<MODEL_LIMIT) ghosts.add(s);
        }
        var target=buffers.getBuffer(GHOST);
        // Emit the nearest slice first for budgeting, then send geometry far to near.
        ghosts.sort(Comparator.comparingDouble(Sample::distance).reversed());
        for (var s:ghosts) {
            var p=s.pos(); var state=WorkshopClient.plan.get(p);
            var model=dispatcher.getBlockModel(state);
            var data=model.getModelData(level,p,state,ModelData.EMPTY);
            RANDOM.setSeed(state.getSeed(p));
            float alpha=!WorkshopClient.flying||p.getY()==WorkshopClient.layer?.78f:.16f;
            var tinted=new Tinted(target,s.kind()==OCCUPIED,alpha);
            pose.pushPose(); pose.translate(p.getX(),p.getY(),p.getZ());
            try {
                for (var type:model.getRenderTypes(state,RANDOM,data)) {
                    dispatcher.renderBatched(state,p,level,pose,tinted,false,RANDOM,data,type);
                }
            } finally { pose.popPose(); }
        }
        buffers.endBatch(GHOST);
        for (var s:itemModels) renderItem(mc,pose,buffers,s.pos(),WorkshopClient.items.get(s.pos()));
        // Models that have no baked block geometry can still show their inventory model when one exists.
        int specials=0;
        for (var s:outlines) {
            var state=WorkshopClient.plan.get(s.pos());
            if (s.kind()==DONE||state.getRenderShape()==RenderShape.MODEL||specials>=64) continue;
            var item=new ItemStack(state.getBlock());
            if (!item.isEmpty()) { renderItem(mc,pose,buffers,s.pos(),item); specials++; }
        }
        if (!itemModels.isEmpty()||specials>0) buffers.endBatch();
        var lines=buffers.getBuffer(RenderType.lines());
        for (var s:outlines) {
            boolean wrong=s.kind()==OCCUPIED, done=s.kind()==DONE;
            LevelRenderer.renderLineBox(pose,lines,new AABB(s.pos()).inflate(.016),wrong?1f:.21f,wrong?.21f:.94f,wrong?.22f:done?.47f:.9f,.78f);
        }
        buffers.endBatch(RenderType.lines());
    }

    private static void renderItem(Minecraft mc,PoseStack pose,MultiBufferSource.BufferSource buffers,BlockPos p,ItemStack item) {
        pose.pushPose(); pose.translate(p.getX()+.5,p.getY()+.47,p.getZ()+.5);
        pose.scale(.85f,.85f,.85f);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-mc.gameRenderer.getMainCamera().getYRot()));
        int light=LevelRenderer.getLightColor(mc.level,p);
        try {
            mc.getItemRenderer().renderStatic(item,ItemDisplayContext.GROUND,LightTexture.pack(Math.max(8,LightTexture.block(light)),LightTexture.sky(light)),
                    OverlayTexture.NO_OVERLAY,pose,buffers,mc.level,p.hashCode());
        } finally { pose.popPose(); }
    }

    private record Tinted(VertexConsumer out,boolean wrong,float alpha) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x,float y,float z) { out.addVertex(x,y,z); return this; }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {
            out.setColor(wrong?Math.max(165,r):r,wrong?Math.round(g*.36f):g,wrong?Math.round(b*.36f):b,Math.round(a*alpha)); return this;
        }
        @Override public VertexConsumer setUv(float u,float v) { out.setUv(u,v); return this; }
        @Override public VertexConsumer setUv1(int u,int v) { return this; }
        @Override public VertexConsumer setUv2(int u,int v) { out.setUv2(Math.max(128,u),v); return this; }
        @Override public VertexConsumer setNormal(float x,float y,float z) { out.setNormal(x,y,z); return this; }
    }
}

package hk.arena.blockworks.client;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.Property;
import org.lwjgl.glfw.GLFW;
import hk.arena.blockworks.blueprint.Blueprint;
import hk.arena.blockworks.blueprint.Blueprint.*;
import hk.arena.blockworks.blueprint.StructureCodec;

/** Layer-based blueprint editor. This is a local design canvas, not an RTS world camera. */
public final class BlueprintScreen extends CrispScreen {
    private static final int BG=0xFF101B29,PANEL=0xFF172638,TEXT=0xFFE7EDEB,GOLD=0xFFE1BD7C,CYAN=0xFF82D9CD;
    private static final String[] MATERIALS={"minecraft:stone_bricks","minecraft:oak_planks","minecraft:glass","minecraft:bricks","minecraft:cobblestone","minecraft:oak_log","minecraft:stone_slab","minecraft:oak_stairs"};
    private int left,top,w,h,gx,gy,gw,gh,layer,cell=12,material;
    private double panX,panZ;
    private EditBox filename,blockId;
    private String selectedId=MATERIALS[0],status="左键绘制 / 右键擦除 / 中键拖动画布 / 滚轮缩放";
    private boolean rectangle,dragging,erase;
    private Pos start,last;
    private State strokeState, sampled;
    private final Map<Pos,State> stroke=new HashMap<>();
    public BlueprintScreen() { super(Component.literal("营造局 · 蓝图设计室")); }
    private Blueprint doc() { return BlueprintWorkspace.document; }
    private void button(String name,int x,int y,int width,Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(name),b->{finishStroke();action.run();})
            .bounds(x,y,width,18).build());
    }
    @Override protected void init() {
        w=Math.min(920,width-12);h=Math.min(560,height-12);left=(width-w)/2;top=(height-h)/2;
        gx=left+144;gy=top+98;gw=w-156;gh=h-137;
        int x=left+12,y=top+42;
        button("返回",x,y,42,this::onClose);
        button("新建",x+46,y,42,()->confirmReplace(()->{BlueprintWorkspace.document=new Blueprint(32,32,32,StructureCodec.MAX_BLOCKS);BlueprintWorkspace.dirty=false;layer=0;panX=panZ=0;status="新工程 32×32×32；尚未保存";}));
        button("撤销",x+92,y,42,()->{if(doc().undo()) BlueprintWorkspace.dirty=true;});
        button("重做",x+138,y,42,()->{if(doc().redo()) BlueprintWorkspace.dirty=true;});
        button("层−",x+184,y,38,()->layer=Math.max(0,layer-1));
        button("层+",x+226,y,38,()->layer=Math.min(doc().height()-1,layer+1));
        filename=new EditBox(font,x,top+70,104,18,Component.literal("文件名（不含扩展名）"));
        filename.setMaxLength(48);filename.setValue(BlueprintWorkspace.name);
        filename.setResponder(v->BlueprintWorkspace.name=v);addRenderableWidget(filename);
        button("保存",x+109,top+70,48,()->save(true));
        button("读取",x+161,top+70,48,()->load(true));
        button("导入NBT",x+213,top+70,58,()->load(false));
        button("导出NBT",x+275,top+70,58,()->save(false));
        blockId=new EditBox(font,left+12,gy+14,120,18,Component.literal("方块注册 ID"));
        blockId.setMaxLength(256);blockId.setValue(selectedId);blockId.setResponder(v->{selectedId=v;sampled=null;});addRenderableWidget(blockId);
        button("切换预设材料",left+12,gy+39,120,()->{material=(material+1)%MATERIALS.length;blockId.setValue(MATERIALS[material]);});
        button(rectangle?"工具：矩形填充":"工具：画笔",left+12,gy+63,120,()->{rectangle=!rectangle;rebuildWidgets();});
    }
    private void text(GuiGraphics g,String s,int x,int y,int color) {
        g.drawString(font,s,x,y,color,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xD508101A);g.fill(left,top,left+w,top+h,BG);
        g.fill(left,top,left+3,top+h,GOLD);
        text(g,"B L O C K W O R K S  /  蓝图设计室",left+12,top+12,GOLD);
        text(g,"本地设计 · 不改变世界 · NBT 交换为实验性",left+12,top+27,TEXT);
        text(g,"Y="+layer+" / "+(doc().height()-1),left+282,top+47,CYAN);
        if(w>=360&&h>=225) {
            g.fill(left+8,gy-2,left+138,top+h-36,PANEL);
            text(g,"方块 ID / 命名空间:名称",left+12,gy+1,GOLD);
            if(gh>115) {
                text(g,"左键：绘制",left+12,gy+91,TEXT);
                text(g,"右键：擦除",left+12,gy+105,TEXT);
                if(gh>146) {
                    text(g,"滚轮：缩放",left+12,gy+119,TEXT);
                    text(g,"中键：移动画布",left+12,gy+133,TEXT);
                }
            }
            renderGrid(g,mx,my);
        } else text(g,"请调低 GUI 缩放以显示画布",left+12,gy+8,GOLD);
        int count=doc().blockCount();
        String info=doc().width()+"×"+doc().height()+"×"+doc().depth()+" | "+count+" 块 | "+(BlueprintWorkspace.dirty?"未保存":"会话已载入");
        text(g,font.plainSubstrByWidth(info,w-24),left+12,top+h-29,CYAN);
        text(g,font.plainSubstrByWidth(status,w-24),left+12,top+h-15,TEXT);
        super.render(g,mx,my,delta);
    }
    private void renderGrid(GuiGraphics g,int mx,int my) {
        g.fill(gx,gy,gx+gw,gy+gh,0xFF0C1521);g.enableScissor(gx,gy,gx+gw,gy+gh);
        int firstX=Math.max(0,(int)Math.floor(panX)),lastX=Math.min(doc().width()-1,(int)Math.ceil(panX+(double)gw/cell));
        int firstZ=Math.max(0,(int)Math.floor(panZ)),lastZ=Math.min(doc().depth()-1,(int)Math.ceil(panZ+(double)gh/cell));
        for(int z=firstZ;z<=lastZ;z++) for(int x=firstX;x<=lastX;x++) {
            int px=gx+(int)Math.round((x-panX)*cell),py=gy+(int)Math.round((z-panZ)*cell);
            Pos p=new Pos(x,layer,z);State s=stroke.getOrDefault(p,doc().get(p));
            if(dragging&&rectangle&&start!=null&&last!=null&&x>=Math.min(start.x(),last.x())&&x<=Math.max(start.x(),last.x())&&z>=Math.min(start.z(),last.z())&&z<=Math.max(start.z(),last.z())) s=strokeState;
            int color=s.air()?0xFF142334:color(s.id());
            if(s.air()&&layer>0&&!doc().get(new Pos(x,layer-1,z)).air())color=0xFF2B3A49;
            g.fill(px,py,px+cell-1,py+cell-1,color);
        }
        Pos hover=at(mx,my);
        if(hover!=null) {
            int px=gx+(int)Math.round((hover.x()-panX)*cell),py=gy+(int)Math.round((hover.z()-panZ)*cell);
            g.renderOutline(px,py,cell-1,cell-1,GOLD);
            State s=stroke.getOrDefault(hover,doc().get(hover));
            setTooltipForNextRenderPass(Component.literal("("+hover.x()+", "+layer+", "+hover.z()+") "+s.id()+" "+s.properties()));
        }
        g.disableScissor();
    }
    private static int color(String id) {
        if(id.contains("glass"))return 0xFF62AEBB;
        if(id.contains("oak"))return 0xFFB18C55;
        if(id.equals("minecraft:bricks"))return 0xFFA76556;
        if(id.contains("stone"))return 0xFF84959E;
        return 0xFF000000|(id.hashCode()&0x7F7F7F)|0x404040;
    }
    private Pos at(double x,double y) {
        if(gw<=0||gh<=0||x<gx||y<gy||x>=gx+gw||y>=gy+gh||w<360||h<225)return null;
        int bx=(int)Math.floor((x-gx)/cell+panX),bz=(int)Math.floor((y-gy)/cell+panZ);
        return bx>=0&&bx<doc().width()&&bz>=0&&bz<doc().depth()?new Pos(bx,layer,bz):null;
    }
    private State selected() {
        if(sampled!=null&&sampled.id().equals(selectedId.trim()))return sampled;
        ResourceLocation id=ResourceLocation.tryParse(selectedId.trim());
        if(id==null||!BuiltInRegistries.BLOCK.containsKey(id))throw new IllegalArgumentException("未知方块 ID");
        BlockState s=BuiltInRegistries.BLOCK.get(id).defaultBlockState();Map<String,String> props=new TreeMap<>();
        for(var entry:s.getValues().entrySet())props.put(entry.getKey().getName(),value(entry.getKey(),entry.getValue()));
        return new State(id.toString(),props);
    }
    @SuppressWarnings({"rawtypes","unchecked"}) private static String value(Property p,Comparable v) { return p.getName(v); }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(super.mouseClicked(x,y,button))return true;
        Pos pos=at(x,y);
        if(pos!=null&&button==2&&hasShiftDown()) {
            State found=doc().get(pos);
            if(!found.air()) {blockId.setValue(found.id());sampled=found;status="已取样方块及朝向；按 R 旋转笔刷。";}
            return true;
        }
        if(pos!=null&&(button==0||button==1)) {
            try {
                strokeState=button==1?State.of("minecraft:air"):selected();
                erase=button==1;dragging=true;start=last=pos;stroke.clear();
                if(!rectangle)stroke.put(pos,strokeState);
            } catch(RuntimeException e) { status="无法绘制："+e.getMessage(); }
            return true;
        }
        return button==2&&pos!=null;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(button==2) {panX=Math.max(-2,Math.min(doc().width()-1,panX-dx/cell));panZ=Math.max(-2,Math.min(doc().depth()-1,panZ-dy/cell));return true;}
        Pos pos=at(x,y);
        if(dragging&&pos!=null) {
            if(!rectangle) {
                int steps=Math.max(Math.abs(pos.x()-last.x()),Math.abs(pos.z()-last.z()));
                for(int i=0;i<=steps;i++) {
                    double t=steps==0?0:(double)i/steps;
                    stroke.put(new Pos((int)Math.round(last.x()+(pos.x()-last.x())*t),layer,(int)Math.round(last.z()+(pos.z()-last.z())*t)),strokeState);
                }
            }
            last=pos;return true;
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if(dragging&&(button==0||button==1)) {finishStroke();return true;}
        return super.mouseReleased(x,y,button);
    }
    private void finishStroke() {
        if(!dragging)return;
        if(rectangle&&start!=null&&last!=null)for(int z=Math.min(start.z(),last.z());z<=Math.max(start.z(),last.z());z++)
            for(int x=Math.min(start.x(),last.x());x<=Math.max(start.x(),last.x());x++)stroke.put(new Pos(x,layer,z),strokeState);
        try {doc().edit(stroke);BlueprintWorkspace.dirty=true;status=(erase?"擦除":"绘制")+"完成，可撤销。";}
        catch(RuntimeException e) {status="编辑失败："+e.getMessage();}
        stroke.clear();dragging=false;start=last=null;
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        if(at(x,y)!=null) {finishStroke();cell=Math.max(6,Math.min(32,cell+(sy>0?2:-2)));return true;}
        return super.mouseScrolled(x,y,sx,sy);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(!filename.isFocused()&&!blockId.isFocused()&&hasControlDown()) {
            finishStroke();
            if(key==GLFW.GLFW_KEY_Z) {if(doc().undo())BlueprintWorkspace.dirty=true;return true;}
            if(key==GLFW.GLFW_KEY_Y) {if(doc().redo())BlueprintWorkspace.dirty=true;return true;}
            if(key==GLFW.GLFW_KEY_S) {save(true);return true;}
        }
        if(key==GLFW.GLFW_KEY_R&&!filename.isFocused()&&!blockId.isFocused()) {
            try {
                State brush=selected();BlockState state=BuiltInRegistries.BLOCK.get(ResourceLocation.parse(brush.id())).defaultBlockState();
                for(var entry:brush.properties().entrySet())state=withProperty(state,entry.getKey(),entry.getValue());
                state=state.rotate(Rotation.CLOCKWISE_90);Map<String,String> properties=new TreeMap<>();
                for(var entry:state.getValues().entrySet())properties.put(entry.getKey().getName(),value(entry.getKey(),entry.getValue()));
                sampled=new State(brush.id(),properties);status="笔刷已旋转："+sampled.properties();
            } catch(RuntimeException e) {status="旋转失败："+e.getMessage();}
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @SuppressWarnings({"rawtypes","unchecked"}) private static BlockState withProperty(BlockState state,String key,String value) {
        Property property=state.getBlock().getStateDefinition().getProperty(key);
        return property==null?state:state.setValue(property,(Comparable)property.getValue(value).orElseThrow());
    }
    private Path file(boolean project,boolean reading) throws IOException {
        String name=BlueprintWorkspace.name.trim();
        if(!name.matches("[\\p{L}\\p{N}_ -]{1,48}"))throw new IOException("文件名仅支持文字、数字、空格、下划线和短横线");
        Path game=minecraft.gameDirectory.toPath().toRealPath();
        Path directory=project?game.resolve("blockworks/blueprints"):game.resolve("schematics");
        Files.createDirectories(directory);directory=directory.toRealPath();
        if(!directory.startsWith(game))throw new IOException("拒绝访问游戏目录外的符号链接");
        Path target=directory.resolve(name+(project?".bw.nbt":".nbt"));
        if(Files.isSymbolicLink(target))throw new IOException("不允许蓝图文件为符号链接");
        if(reading&&!Files.isRegularFile(target))throw new IOException("找不到文件："+target.getFileName());
        return target;
    }
    private void save(boolean project) {
        try {
            Path path=file(project,false);
            Runnable write=()->{try {StructureCodec.write(path,doc(),project);if(project)BlueprintWorkspace.dirty=false;status="已保存："+(project?"blockworks/blueprints/":"schematics/")+path.getFileName();}
                catch(Exception e){status="保存失败："+e.getMessage();}};
            if(Files.exists(path))ask("覆盖现有文件？",path.getFileName()+" 将被替换。",write);else write.run();
        } catch(Exception e) {status="保存失败："+e.getMessage();}
    }
    private void load(boolean project) {
        try {
            Path path=file(project,true);StructureCodec.Imported result=StructureCodec.read(path);
            validateStates(result.blueprint());
            Runnable apply=()->{BlueprintWorkspace.document=result.blueprint();BlueprintWorkspace.dirty=!project;layer=0;panX=panZ=0;status="已载入 "+result.blueprint().blockCount()+" 块；请先保存工程。";};
            String warning="这会替换当前会话设计。仅保留方块和状态。";
            if(result.discardedBlockData()>0||result.discardedEntities()>0)
                warning+=" 将忽略 "+result.discardedBlockData()+" 个方块的数据、"+result.discardedEntities()+" 个实体；复杂机器可能不完整。";
            warning+=" Create 实机兼容尚未验证。";
            ask(project?"读取工程？":"导入实验性结构 NBT？",warning,apply);
        } catch(Exception e) {status="读取失败："+e.getMessage();}
    }
    private void validateStates(Blueprint blueprint) {
        for(State state:new HashSet<>(blueprint.snapshot().values())) {
            ResourceLocation id=ResourceLocation.tryParse(state.id());
            if(id==null||!BuiltInRegistries.BLOCK.containsKey(id))throw new IllegalArgumentException("缺少方块："+state.id());
            BlockState s=BuiltInRegistries.BLOCK.get(id).defaultBlockState();
            for(var entry:state.properties().entrySet()) {
                Property<?> property=s.getBlock().getStateDefinition().getProperty(entry.getKey());
                if(property==null||property.getValue(entry.getValue()).isEmpty())throw new IllegalArgumentException("不支持的状态："+state.id()+" / "+entry.getKey());
            }
        }
    }
    private void confirmReplace(Runnable action) {
        if(BlueprintWorkspace.dirty)ask("放弃未保存的修改？","新建会替换本次会话设计，请先保存需要保留的工程。",action);else action.run();
    }
    private void ask(String title,String message,Runnable action) {
        minecraft.setScreen(new ConfirmScreen(yes->{minecraft.setScreen(this);if(yes)action.run();},Component.literal(title),Component.literal(message)));
    }
    @Override public void onClose() {finishStroke();minecraft.setScreen(new BureauScreen());}
}

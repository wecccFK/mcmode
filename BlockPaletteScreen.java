package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class BlockPaletteScreen extends Screen {
    private record Entry(ItemStack stack,String search,boolean block) {}
    private List<Entry> catalog=List.of(), filtered=List.of();
    private EditBox search;
    private String query="";
    private Component notice=Component.empty();
    private int x,y,w,h,cols,rows,offset,filter,quickTop,quickLeft;
    private static final int SLOT=20;

    BlockPaletteScreen() { super(text("palette.title")); }
    @Override protected void init() {
        w=Math.min(372,width-12); h=Math.min(314,height-12);
        x=(width-w)/2; y=(height-h)/2;
        cols=Math.max(1,(w-20)/SLOT);
        quickTop=y+h-46; quickLeft=x+(w-Quickbar.SIZE*SLOT)/2;
        rows=Math.max(1,(quickTop-8-(y+72))/SLOT);
        var contents=new ArrayList<Entry>();
        for (var item:BuiltInRegistries.ITEM) {
            if (item==Items.AIR||!item.isEnabled(minecraft.level.enabledFeatures())) continue;
            var stack=item.getDefaultInstance();
            if (stack.isEmpty()) continue;
            var id=BuiltInRegistries.ITEM.getKey(item);
            contents.add(new Entry(stack,(stack.getHoverName().getString()+" "+id).toLowerCase(Locale.ROOT),item instanceof BlockItem));
        }
        contents.sort(Comparator.comparing(Entry::search)); catalog=contents;
        search=addRenderableWidget(new EditBox(font,x+10,y+27,w-20,19,text("palette.search")));
        search.setMaxLength(80); search.setHint(text("palette.search")); search.setValue(query);
        search.setResponder(s->{ query=s; refresh(); });
        setInitialFocus(search);
        String[] keys={"all","blocks","items"};
        int tabWidth=(w-24)/3;
        for(int i=0;i<keys.length;i++) {
            final int tab=i;
            addRenderableWidget(Button.builder(text("palette."+keys[i]),b->{ filter=tab; refresh(); })
                    .bounds(x+10+i*(tabWidth+2),y+50,tabWidth,18).build());
        }
        Quickbar.load();
        refresh();
    }
    private void refresh() {
        String term=query.strip().toLowerCase(Locale.ROOT);
        filtered=catalog.stream().filter(e->(filter==0||e.block()==(filter==1))&&e.search().contains(term)).toList(); offset=0;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) { g.fill(0,0,width,height,0x80101b28); }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g,mx,my,partial);
        g.fillGradient(x,y,x+w,y+h,0xff20394c,0xff0c1626); g.renderOutline(x,y,w,h,0xff557787);
        g.fill(x+1,y+1,x+w-1,y+3,0xff53d6c6);
        g.drawString(font,title,x+10,y+11,0x9bfbe7,false);
        super.render(g,mx,my,partial);
        int hovered=slotAt(mx,my);
        for (int i=0;i<cols*rows;i++) {
            int sx=x+10+i%cols*SLOT, sy=y+72+i/cols*SLOT;
            g.fill(sx,sy,sx+19,sy+19,i==hovered?0xff477287:0xff132739);
            int index=offset*cols+i;
            if (index<filtered.size()) g.renderItem(filtered.get(index).stack(),sx+2,sy+1);
        }
        drawQuickbar(g,mx,my);
        g.drawString(font,notice.getString().isEmpty()?text("palette.footer",filtered.size()):notice,x+10,y+h-13,0xb3d5e4,false);
        if (hovered>=0&&offset*cols+hovered<filtered.size()) g.renderTooltip(font,filtered.get(offset*cols+hovered).stack(),mx,my);
    }
    private void drawQuickbar(GuiGraphics g,int mx,int my) {
        g.drawString(font,text("palette.quick"),x+10,quickTop-12,0x9ad9f0,false);
        int hovered=quickAt(mx,my);
        for (int i=0;i<Quickbar.SIZE;i++) {
            int sx=quickLeft+i*SLOT;
            g.fill(sx,quickTop,sx+19,quickTop+19,i==hovered?0xff477287:0xff132739);
            g.renderOutline(sx,quickTop,20,20,i==hovered?0xff6ea8c4:0xff2b4358);
            var stack=Quickbar.stack(i);
            if (!stack.isEmpty()) {
                g.renderItem(stack,sx+2,quickTop+1);
                if (i==hovered) g.renderTooltip(font,stack,mx,my);
            }
        }
    }
    private int slotAt(double mx,double my) {
        int a=(int)Math.floor((mx-(x+10))/SLOT), b=(int)Math.floor((my-(y+72))/SLOT);
        return a>=0&&a<cols&&b>=0&&b<rows?b*cols+a:-1;
    }
    private int quickAt(double mx,double my) {
        int a=(int)Math.floor((mx-quickLeft)/SLOT), b=(int)Math.floor((my-quickTop)/SLOT);
        return a>=0&&a<Quickbar.SIZE&&b==0? a : -1;
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        int quick=quickAt(mx,my);
        if (quick>=0) {
            var stack=Quickbar.stack(quick);
            if (stack.isEmpty()) { notice=text("palette.quick_empty",quick+1); return true; }
            if (button==1) { Quickbar.clear(quick); notice=text("palette.quick_cleared",quick+1); return true; }
            if (button==0) { WorkshopClient.choose(stack); onClose(); return true; }
        }
        int slot=slotAt(mx,my), index=offset*cols+slot;
        if (slot>=0&&index<filtered.size()&&(button==0||button==1)) {
            var stack=filtered.get(index).stack();
            if (button==1) { pin(stack); return true; }
            WorkshopClient.choose(stack); onClose(); return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    private void pin(ItemStack stack) {
        int slot=Quickbar.indexOf(stack.getItem());
        if (slot<0) slot=Quickbar.firstEmpty();
        if (slot<0) { notice=text("palette.quick_full"); return; }
        Quickbar.set(slot,stack.getItem());
        notice=text("palette.quick_pinned",slot+1);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        int max=Math.max(0,(filtered.size()+cols-1)/cols-rows);
        offset=Math.clamp(offset-(int)Math.signum(dy)*2,0,max); return true;
    }
}

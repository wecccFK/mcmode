package hk.arena.blockworks.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Actual in-game dashboard. Unimplemented gameplay is explicitly marked as planned. */
public final class BureauScreen extends CrispScreen {
    private static final int BG=0xFF101B29, PANEL=0xFF172638, LINE=0xFF2A4055;
    private static final int TEXT=0xFFE7EDEB, MUTED=0xFF9CAEBB, GOLD=0xFFE1BD7C, CYAN=0xFF82D9CD;
    private int page, left, top, w, h;
    public BureauScreen() { super(Component.literal("方块营造局")); }
    @Override protected void init() {
        w=Math.min(496,width-16); h=Math.min(300,height-16); left=(width-w)/2; top=(height-h)/2;
        String[] tabs={"营造总览","施工手册","开发进度"};
        for(int i=0;i<tabs.length;i++) {
            final int index=i;
            addRenderableWidget(Button.builder(Component.literal(tabs[i]), b -> page=index)
                .bounds(left+16+i*86,top+49,80,20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("蓝图设计"), b -> minecraft.setScreen(new BlueprintScreen()))
            .bounds(left+16,top+h-29,78,18).build());
        addRenderableWidget(Button.builder(Component.literal("返回世界"), b->onClose())
            .bounds(left+w-86,top+h-29,70,18).build());
    }
    private void text(GuiGraphics g,String s,int x,int y,int color) { g.drawString(font,s,x,y,color,false); }
    private void wrap(GuiGraphics g,String s,int x,int y,int max,int color) {
        g.drawWordWrap(font,Component.literal(s),x,y,max,color);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xB508101A);
        g.fill(left+3,top+4,left+w+3,top+h+4,0x70000000);
        g.fill(left,top,left+w,top+h,BG);
        g.fill(left,top,left+3,top+h,GOLD);
        g.fill(left+3,top,left+w,top+1,LINE);
        text(g,"B L O C K W O R K S   /   营造事务所",left+16,top+13,GOLD);
        text(g,"方块营造局",left+16,top+29,TEXT);
        text(g,"设计版  0.2 ALPHA",left+w-117,top+30,MUTED);
        int x=left+16,y=top+80,cw=w-32;
        if (h<280 || w<380) {
            wrap(g,"当前界面空间过小。请在视频设置中调低 GUI 缩放，以显示完整面板。",x,y,cw,TEXT);
        } else if(page==0) {
            int side=144, main=cw-side-12;
            g.fill(x,y,x+main,y+82,PANEL);
            text(g,"从一张图纸，到一座城。",x+12,y+12,TEXT);
            wrap(g,"欢迎，工程师。点击下方「蓝图设计」，开始分层绘制、编辑和保存建筑。",x+12,y+33,main-24,MUTED);
            int sx=x+main+12;
            g.fill(sx,y,sx+side,y+82,PANEL);
            text(g,"当前版本状态",sx+10,y+12,GOLD);
            text(g,"平面设计 / 可测试",sx+10,y+34,CYAN);
            text(g,"不含自动施工",sx+10,y+52,MUTED);
            int yy=y+94;
            g.fill(x,yy,x+cw,top+h-44,PANEL);
            text(g,"本次更新 · 蓝图设计室",x+12,yy+10,TEXT);
            wrap(g,"新增分层网格编辑、工程保存、实验性结构 NBT 交换。世界投影、RTS 相机和村民施工尚未开放。",x+12,yy+30,cw-24,MUTED);
        } else if(page==1) {
            g.fill(x,y,x+cw,top+h-44,PANEL);
            text(g,"工程师入门 / 现场手册",x+12,y+12,GOLD);
            String[] lines={"01  首次进入世界，自动获得一本中文施工手册。",
                "02  背包满时手册会掉落在脚边，请及时拾取。",
                "03  死亡、重登不会再次发书，请妥善保存。",
                "04  按键可在「选项 → 控制 → 方块营造局」修改。",
                "05  这是基础测试版，请先在测试存档使用。",
                "06  蓝图设计不修改世界；世界投影与工人待开发。"};
            for(int i=0;i<lines.length;i++) wrap(g,lines[i],x+12,y+35+i*21,cw-24,i==5?CYAN:TEXT);
        } else {
            g.fill(x,y,x+cw,top+h-44,PANEL);
            text(g,"公开开发清单 / 不以占位按钮冒充功能",x+12,y+12,GOLD);
            String[] lines={"已编写  首次入服教程书、死亡标记继承、营造面板",
                "新增    分层绘制、撤销重做、文件保存和结构 NBT",
                "待开发  俯视相机、世界投影、可视化设计工具",
                "待验证  Create 6.0.10 实际蓝图往返与特殊方块",
                "待开发  工人合同、容器供料、多人权限与恢复"};
            for(int i=0;i<lines.length;i++) wrap(g,lines[i],x+12,y+36+i*23,cw-24,i<2?CYAN:MUTED);
        }
        g.fill(left+16,top+h-36,left+w-16,top+h-35,LINE);
        text(g,"N · 营造局",left+104,top+h-23,MUTED);
        super.render(g,mx,my,delta);
    }
    @Override public boolean isPauseScreen() { return false; }
}

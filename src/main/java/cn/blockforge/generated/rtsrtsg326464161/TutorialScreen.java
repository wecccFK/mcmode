package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class TutorialScreen extends Screen {
    private static final int TOTAL_STEPS = 6;
    private final Screen parent;
    private int step = 0, recipeTab = 0, animTick = 0;
    private int x, y, w, h;
    private Button prevBtn, nextBtn;

    TutorialScreen(Screen parent) {
        super(text("tutorial.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        w = Math.min(430, width - 16);
        h = Math.min(286, height - 16);
        x = (width - w) / 2;
        y = (height - h) / 2;

        prevBtn = addRenderableWidget(Button.builder(Component.literal("◀ 上一步"), b -> {
            step = (step + TOTAL_STEPS - 1) % TOTAL_STEPS;
            refreshNav();
        }).bounds(x + 12, y + h - 28, 74, 20).build());

        nextBtn = addRenderableWidget(Button.builder(Component.literal("下一步 ▶"), b -> {
            step = (step + 1) % TOTAL_STEPS;
            refreshNav();
        }).bounds(x + 92, y + h - 28, 74, 20).build());

        addRenderableWidget(Button.builder(Component.literal("切换配方"), b -> recipeTab = (recipeTab + 1) % 2)
                .bounds(x + w - 150, y + h - 28, 66, 20).build());

        addRenderableWidget(Button.builder(Component.literal("关闭"), b -> onClose())
                .bounds(x + w - 78, y + h - 28, 66, 20).build());

        refreshNav();
    }

    private void refreshNav() {
        prevBtn.setMessage(Component.literal("◀ 上一步"));
        nextBtn.setMessage(Component.literal("下一步 (" + (step + 1) + "/" + TOTAL_STEPS + ") ▶"));
    }

    @Override
    public void tick() {
        animTick++;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0xb80b1521, 0xe8050b12);
        g.fillGradient(x, y, x + w, y + h, 0xff1c3042, 0xff0d1826);
        g.renderOutline(x, y, w, h, 0xff52748c);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xff54d7c5);

        // Left interactive projection stage box
        int stageW = w - 156;
        g.fill(x + 12, y + 32, x + 12 + stageW, y + 148, 0xff0e1b29);
        g.renderOutline(x + 12, y + 32, stageW, 116, 0xff2b475d);

        // Right JEI-style recipe card box
        int recX = x + 18 + stageW;
        int recW = w - 30 - stageW;
        g.fill(recX, y + 32, recX + recW, y + 148, 0xff112233);
        g.renderOutline(recX, y + 32, recW, 116, 0xff2b475d);

        // Step explanation panel
        g.fill(x + 12, y + 154, x + w - 12, y + h - 34, 0xff101f2f);
        g.renderOutline(x + 12, y + 154, w - 24, h - 188, 0xff274257);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);

        g.drawString(font, title, x + 12, y + 12, 0xff87f3d9, false);
        String[] stepTitles = {
                "1. 俯瞰规划与蓝图投影",
                "2. 放置工坊并命名地址",
                "3. 8格补给圈与3格背包",
                "4. 机械动力仓库联动",
                "5. 海上浮台与高空搭桥",
                "6. 预付结算与材料清单"
        };
        g.drawString(font, Component.literal(stepTitles[step]), x + w - 12 - font.width(stepTitles[step]), y + 12, 0xffffd898, false);

        int stageX = x + 12, stageY = y + 32, stageW = w - 156, stageH = 116;
        renderProjectionStage(g, stageX, stageY, stageW, stageH);

        int recX = x + 18 + stageW;
        int recW = w - 30 - stageW;
        renderJeiRecipeCard(g, recX, stageY, recW, stageH, mouseX, mouseY);

        renderStepText(g, x + 20, y + 162, w - 40);
    }

    private void renderProjectionStage(GuiGraphics g, int sx, int sy, int sw, int sh) {
        int phase = (animTick / 16) % 4;
        // Draw subtle isometric/grid backdrop
        for (int gx = sx + 14; gx < sx + sw - 12; gx += 18) {
            g.fill(gx, sy + 14, gx + 1, sy + sh - 12, 0x224a7a99);
        }
        for (int gy = sy + 14; gy < sy + sh - 12; gy += 18) {
            g.fill(sx + 14, gy, sx + sw - 12, gy + 1, 0x224a7a99);
        }

        switch (step) {
            case 0 -> {
                // Step 1: Hologram selection grid + animated block projection
                g.renderOutline(sx + 28, sy + 24, 110, 68, 0xff54d7c5);
                for (int i = 0; i <= phase; i++) {
                    g.renderItem(new ItemStack(Items.STONE_BRICKS), sx + 42 + i * 20, sy + 52);
                    g.renderItem(new ItemStack(Items.OAK_PLANKS), sx + 42 + i * 20, sy + 34);
                }
                g.renderItem(new ItemStack(GeneratedMod.PLANNER.get()), sx + sw - 46, sy + 46);
                g.drawString(font, "G 俯瞰 · H 拖入蓝图", sx + 18, sy + sh - 16, 0xff9ad9f0, false);
            }
            case 1 -> {
                // Step 2: Workstation placement & naming badge
                g.renderItem(new ItemStack(GeneratedMod.STATION_ITEM.get()), sx + sw / 2 - 8, sy + 52);
                g.fill(sx + sw / 2 - 42, sy + 26, sx + sw / 2 + 42, sy + 42, 0xcc132436);
                g.renderOutline(sx + sw / 2 - 42, sy + 26, 84, 16, 0xff63e5ab);
                g.drawCenteredString(font, "港口工坊", sx + sw / 2, sy + 30, 0xff87f3d9);
                g.drawString(font, "名称即包裹收件地址", sx + 18, sy + sh - 16, 0xff9ad9f0, false);
            }
            case 2 -> {
                // Step 3: 8-block radius ring + 3-slot worker commuting between chest and build
                int cx = sx + 56, cy = sy + 54;
                g.renderOutline(cx - 34, cy - 30, 68, 60, 0xaa63e5ab);
                g.renderItem(new ItemStack(GeneratedMod.STATION_ITEM.get()), cx - 8, cy - 8);
                g.renderItem(new ItemStack(Items.CHEST), cx + 12, cy - 8);
                int workerX = cx + 24 + (phase * 30);
                g.renderItem(new ItemStack(Items.VILLAGER_SPAWN_EGG), workerX, cy - 8);
                g.drawString(font, "[1][2][3]", workerX - 10, cy + 12, 0xffffd898, false);
                g.renderItem(new ItemStack(Items.BRICKS), sx + sw - 36, cy - 8);
                g.drawString(font, "8格取料圈 · 3格背包", sx + 18, sy + sh - 16, 0xff9ad9f0, false);
            }
            case 3 -> {
                // Step 4: Create StockTicker -> Frogport (same name) -> Chest -> Worker
                g.renderItem(new ItemStack(Items.LECTERN), sx + 22, sy + 44);
                g.drawString(font, "仓库", sx + 20, sy + 64, 0xffb7cce3, false);
                g.drawString(font, "──▶", sx + 48 + (phase % 2) * 4, sy + 48, 0xff63e5ab, false);
                g.renderItem(new ItemStack(Items.CHEST), sx + 84, sy + 44);
                g.drawString(font, "青蛙港", sx + 78, sy + 64, 0xffffd898, false);
                g.drawString(font, "──▶", sx + 114 + (phase % 2) * 4, sy + 48, 0xff63e5ab, false);
                g.renderItem(new ItemStack(GeneratedMod.STATION_ITEM.get()), sx + 148, sy + 44);
                g.drawString(font, "工坊箱", sx + 142, sy + 64, 0xff87f3d9, false);
                g.drawString(font, "同名青蛙港收包入箱", sx + 18, sy + sh - 16, 0xff9ad9f0, false);
            }
            case 4 -> {
                // Step 5: Ocean water raft + Sky horizontal scaffold bridge
                g.fill(sx + 16, sy + 68, sx + sw - 16, sy + sh - 18, 0x662266aa);
                for (int i = 0; i < 4; i++) {
                    g.renderItem(new ItemStack(GeneratedMod.SCAFFOLD_ITEM.get()), sx + 44 + i * 20, sy + 52);
                }
                g.renderItem(new ItemStack(GeneratedMod.SCAFFOLD_ITEM.get()), sx + 104, sy + 34);
                g.renderItem(new ItemStack(Items.STONE_BRICKS), sx + 124, sy + 24);
                g.drawString(font, "水底支撑/浮台 · 空中搭桥", sx + 18, sy + sh - 16, 0xff9ad9f0, false);
            }
            default -> {
                // Step 6: Prepaid Emerald Escrow & Material Checklist
                g.renderItem(new ItemStack(Items.EMERALD), sx + 34, sy + 44);
                g.drawString(font, "先付", sx + 32, sy + 64, 0xff63e5ab, false);
                g.drawString(font, "──▶", sx + 64, sy + 48, 0xff87f3d9, false);
                g.renderItem(new ItemStack(Items.WRITTEN_BOOK), sx + 96, sy + 44);
                g.drawString(font, "清单", sx + 94, sy + 64, 0xffffd898, false);
                g.drawString(font, "──▶", sx + 126, sy + 48, 0xff87f3d9, false);
                g.renderItem(new ItemStack(Items.VILLAGER_SPAWN_EGG), sx + 158, sy + 44);
                g.drawString(font, "施工", sx + 156, sy + 64, 0xffeff7ff, false);
                g.drawString(font, "每16格1绿宝石 · 停工退余", sx + 18, sy + sh - 16, 0xff9ad9f0, false);
            }
        }
    }

    private void renderJeiRecipeCard(GuiGraphics g, int rx, int ry, int rw, int rh, int mx, int my) {
        g.drawString(font, recipeTab == 0 ? "配方: 施工工坊" : "配方: 工匠手图", rx + 8, ry + 8, 0xff87f3d9, false);
        int gridX = rx + 10;
        int gridY = ry + 26;
        ItemStack[] grid = recipeTab == 0
                ? new ItemStack[]{
                        ItemStack.EMPTY, new ItemStack(Items.COMPASS), ItemStack.EMPTY,
                        new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.COPPER_INGOT),
                        new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS)
                }
                : new ItemStack[]{
                        new ItemStack(Items.PAPER), new ItemStack(Items.LAPIS_LAZULI), ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
                };
        ItemStack output = recipeTab == 0
                ? new ItemStack(GeneratedMod.STATION_ITEM.get())
                : new ItemStack(GeneratedMod.PLANNER.get());

        ItemStack hoveredStack = ItemStack.EMPTY;
        for (int i = 0; i < 9; i++) {
            int sx = gridX + (i % 3) * 19;
            int sy = gridY + (i / 3) * 19;
            g.fill(sx, sy, sx + 18, sy + 18, 0xff192c3e);
            g.renderOutline(sx, sy, 18, 18, 0xff3b5870);
            if (!grid[i].isEmpty()) {
                g.renderItem(grid[i], sx + 1, sy + 1);
                if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18) hoveredStack = grid[i];
            }
        }

        int outX = gridX + 68;
        int outY = gridY + 19;
        g.drawString(font, "→", gridX + 59, outY + 5, 0xff63e5ab, false);
        g.fill(outX, outY, outX + 20, outY + 20, 0xff1b3446);
        g.renderOutline(outX, outY, 20, 20, 0xff63e5ab);
        g.renderItem(output, outX + 2, outY + 2);
        if (mx >= outX && mx < outX + 20 && my >= outY && my < outY + 20) hoveredStack = output;

        g.drawString(font, "JEI 式合成预览", rx + 8, ry + rh - 16, 0xff9bb9d0, false);
        if (!hoveredStack.isEmpty()) g.renderTooltip(font, hoveredStack, mx, my);
    }

    private void renderStepText(GuiGraphics g, int tx, int ty, int maxWidth) {
        String body = switch (step) {
            case 0 -> "按 G 进入俯瞰规划，左键框选区域（最大64×64），右键绘制、左键擦除、PgUp/PgDn 换层；或按 H 把 .nbt / .schem / .litematic 文件拖进窗口直接放样投影。";
            case 1 -> "合成并放置【施工工坊】时会自动弹出命名窗口（也可在面板点「改名」随时修改）。若启用了机械动力物流，工坊名字就是接收仓库包裹的地址！";
            case 2 -> "在工坊周围 8 格半径内摆放箱子/木桶/保险库。每名工人拥有 3 格随身背包，缺少材料时会亲自跑回工坊旁箱子装满 3 格，再返回工地按玩家节奏施工。";
            case 3 -> "在工坊面板选择附近的机械动力【仓库管理员】，或用工匠手图 Shift+右键仓库管理员后再 Shift+右键工坊绑定。在工坊旁放同名青蛙港/邮箱，缺料时自动发包快递补货！";
            case 4 -> "在海上建造时脚手架可穿透水体触底，深海会自动铺临时水面浮台（拆后还原海水）；在空中建造时工人会从平台边缘横向搭脚手架桥接过去。";
            default -> "开工前按每 16 格 1 绿宝石先预扣全款，并主动发放材料清单（装了机械动力直接发可打勾剪贴板，否则发原版清单书）。随时终止立刻退还剩余余额，多村民会自动分散协同施工。";
        };
        List<FormattedCharSequence> lines = font.split(Component.literal(body), maxWidth);
        int lineY = ty;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, tx, lineY, 0xffe5f2ff, false);
            lineY += 12;
        }
    }
}

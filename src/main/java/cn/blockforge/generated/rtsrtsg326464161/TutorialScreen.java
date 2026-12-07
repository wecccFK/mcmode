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

        prevBtn = addRenderableWidget(Button.builder(text("tutorial.prev"), b -> {
            step = (step + TOTAL_STEPS - 1) % TOTAL_STEPS;
            refreshNav();
        }).bounds(x + 12, y + h - 28, 74, 20).build());

        nextBtn = addRenderableWidget(Button.builder(text("tutorial.next", step + 1, TOTAL_STEPS), b -> {
            step = (step + 1) % TOTAL_STEPS;
            refreshNav();
        }).bounds(x + 92, y + h - 28, 86, 20).build());

        addRenderableWidget(Button.builder(text("tutorial.recipe_toggle"), b -> recipeTab = (recipeTab + 1) % 2)
                .bounds(x + w - 150, y + h - 28, 66, 20).build());

        addRenderableWidget(Button.builder(text("tutorial.close"), b -> onClose())
                .bounds(x + w - 78, y + h - 28, 66, 20).build());

        refreshNav();
    }

    private void refreshNav() {
        prevBtn.setMessage(text("tutorial.prev"));
        nextBtn.setMessage(text("tutorial.next", step + 1, TOTAL_STEPS));
    }

    @Override
    public void tick() {
        animTick++;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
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

        int stageW = w - 156;
        g.fill(x + 12, y + 32, x + 12 + stageW, y + 148, 0xff0e1b29);
        g.renderOutline(x + 12, y + 32, stageW, 116, 0xff2b475d);

        int recX = x + 18 + stageW;
        int recW = w - 30 - stageW;
        g.fill(recX, y + 32, recX + recW, y + 148, 0xff112233);
        g.renderOutline(recX, y + 32, recW, 116, 0xff2b475d);

        g.fill(x + 12, y + 154, x + w - 12, y + h - 34, 0xff101f2f);
        g.renderOutline(x + 12, y + 154, w - 24, h - 188, 0xff274257);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);

        g.drawString(font, title, x + 12, y + 12, 0xff87f3d9, false);
        Component stepTitle = text("tutorial.step." + step + ".title");
        g.drawString(font, stepTitle, x + w - 12 - font.width(stepTitle), y + 12, 0xffffd898, false);

        int stageX = x + 12, stageY = y + 32, stageW = w - 156, stageH = 116;
        renderProjectionStage(g, stageX, stageY, stageW, stageH);

        int recX = x + 18 + stageW;
        int recW = w - 30 - stageW;
        renderJeiRecipeCard(g, recX, stageY, recW, stageH, mouseX, mouseY);

        renderStepText(g, x + 20, y + 162, w - 40);
    }

    private void renderProjectionStage(GuiGraphics g, int sx, int sy, int sw, int sh) {
        int phase = (animTick / 16) % 4;
        for (int gx = sx + 14; gx < sx + sw - 12; gx += 18) {
            g.fill(gx, sy + 14, gx + 1, sy + sh - 12, 0x224a7a99);
        }
        for (int gy = sy + 14; gy < sy + sh - 12; gy += 18) {
            g.fill(sx + 14, gy, sx + sw - 12, gy + 1, 0x224a7a99);
        }

        switch (step) {
            case 0 -> {
                g.renderOutline(sx + 28, sy + 24, 110, 68, 0xff54d7c5);
                for (int i = 0; i <= phase; i++) {
                    g.renderItem(new ItemStack(Items.STONE_BRICKS), sx + 42 + i * 20, sy + 52);
                    g.renderItem(new ItemStack(Items.OAK_PLANKS), sx + 42 + i * 20, sy + 34);
                }
                g.renderItem(new ItemStack(GeneratedMod.PLANNER.get()), sx + sw - 46, sy + 46);
            }
            case 1 -> {
                g.renderItem(new ItemStack(GeneratedMod.STATION_ITEM.get()), sx + sw / 2 - 8, sy + 52);
                g.fill(sx + sw / 2 - 46, sy + 26, sx + sw / 2 + 46, sy + 42, 0xcc132436);
                g.renderOutline(sx + sw / 2 - 46, sy + 26, 92, 16, 0xff63e5ab);
                g.drawCenteredString(font, text("tutorial.badge_sample"), sx + sw / 2, sy + 30, 0xff87f3d9);
            }
            case 2 -> {
                int cx = sx + 56, cy = sy + 54;
                g.renderOutline(cx - 34, cy - 30, 68, 60, 0xaa63e5ab);
                g.renderItem(new ItemStack(GeneratedMod.STATION_ITEM.get()), cx - 8, cy - 8);
                g.renderItem(new ItemStack(Items.CHEST), cx + 12, cy - 8);
                int workerX = cx + 24 + (phase * 30);
                g.renderItem(new ItemStack(Items.VILLAGER_SPAWN_EGG), workerX, cy - 8);
                g.drawString(font, "[1][2][3]", workerX - 10, cy + 12, 0xffffd898, false);
                g.renderItem(new ItemStack(Items.BRICKS), sx + sw - 36, cy - 8);
            }
            case 3 -> {
                g.renderItem(new ItemStack(Items.LECTERN), sx + 22, sy + 44);
                g.drawString(font, text("tutorial.node.warehouse"), sx + 18, sy + 64, 0xffb7cce3, false);
                g.drawString(font, "-->", sx + 48 + (phase % 2) * 4, sy + 48, 0xff63e5ab, false);
                g.renderItem(new ItemStack(Items.CHEST), sx + 84, sy + 44);
                g.drawString(font, text("tutorial.node.frogport"), sx + 78, sy + 64, 0xffffd898, false);
                g.drawString(font, "-->", sx + 114 + (phase % 2) * 4, sy + 48, 0xff63e5ab, false);
                g.renderItem(new ItemStack(GeneratedMod.STATION_ITEM.get()), sx + 148, sy + 44);
                g.drawString(font, text("tutorial.node.box"), sx + 142, sy + 64, 0xff87f3d9, false);
            }
            case 4 -> {
                g.fill(sx + 16, sy + 68, sx + sw - 16, sy + sh - 18, 0x662266aa);
                for (int i = 0; i < 4; i++) {
                    g.renderItem(new ItemStack(GeneratedMod.SCAFFOLD_ITEM.get()), sx + 44 + i * 20, sy + 52);
                }
                g.renderItem(new ItemStack(GeneratedMod.SCAFFOLD_ITEM.get()), sx + 104, sy + 34);
                g.renderItem(new ItemStack(Items.STONE_BRICKS), sx + 124, sy + 24);
            }
            default -> {
                g.renderItem(new ItemStack(Items.EMERALD), sx + 34, sy + 44);
                g.drawString(font, text("tutorial.node.pay"), sx + 32, sy + 64, 0xff63e5ab, false);
                g.drawString(font, "-->", sx + 64, sy + 48, 0xff87f3d9, false);
                g.renderItem(new ItemStack(Items.WRITTEN_BOOK), sx + 96, sy + 44);
                g.drawString(font, text("tutorial.node.list"), sx + 94, sy + 64, 0xffffd898, false);
                g.drawString(font, "-->", sx + 126, sy + 48, 0xff87f3d9, false);
                g.renderItem(new ItemStack(Items.VILLAGER_SPAWN_EGG), sx + 158, sy + 44);
                g.drawString(font, text("tutorial.node.build"), sx + 156, sy + 64, 0xffeff7ff, false);
            }
        }
        g.drawString(font, text("tutorial.step." + step + ".cap"), sx + 18, sy + sh - 16, 0xff9ad9f0, false);
    }

    private void renderJeiRecipeCard(GuiGraphics g, int rx, int ry, int rw, int rh, int mx, int my) {
        g.drawString(font, text(recipeTab == 0 ? "tutorial.recipe_station" : "tutorial.recipe_planner"), rx + 8, ry + 8, 0xff87f3d9, false);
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
        g.drawString(font, "->", gridX + 57, outY + 5, 0xff63e5ab, false);
        g.fill(outX, outY, outX + 20, outY + 20, 0xff1b3446);
        g.renderOutline(outX, outY, 20, 20, 0xff63e5ab);
        g.renderItem(output, outX + 2, outY + 2);
        if (mx >= outX && mx < outX + 20 && my >= outY && my < outY + 20) hoveredStack = output;

        g.drawString(font, text("tutorial.recipe_hint"), rx + 8, ry + rh - 16, 0xff9bb9d0, false);
        if (!hoveredStack.isEmpty()) g.renderTooltip(font, hoveredStack, mx, my);
    }

    private void renderStepText(GuiGraphics g, int tx, int ty, int maxWidth) {
        List<FormattedCharSequence> lines = font.split(text("tutorial.step." + step + ".body"), maxWidth);
        int lineY = ty;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, tx, lineY, 0xffe5f2ff, false);
            lineY += 12;
        }
    }
}

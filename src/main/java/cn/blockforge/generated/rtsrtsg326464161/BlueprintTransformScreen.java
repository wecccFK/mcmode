package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class BlueprintTransformScreen extends Screen {
    private final WorkshopScreen parent;
    private Component notice;
    private Button rotBtn, mirrorXBtn, mirrorZBtn;
    private int x, y, w, h;

    BlueprintTransformScreen(WorkshopScreen parent, Component initialNotice) {
        super(text("transform.title"));
        this.parent = parent;
        this.notice = initialNotice == null ? Component.empty() : initialNotice;
    }

    @Override
    protected void init() {
        WorkshopClient.prepareTransform();
        w = Math.min(416, width - 16);
        h = 78;
        x = (width - w) / 2;
        y = height - h - 8;

        addRenderableWidget(Button.builder(text("transform.reset"), b -> runTransform(0, false, false, 0, 0, 0, true))
                .bounds(x + w - 98, y + 5, 44, 16).build());
        addRenderableWidget(Button.builder(text("transform.done"), b -> onClose())
                .bounds(x + w - 50, y + 5, 42, 16).build());

        int bw = (w - 28) / 4;
        rotBtn = addRenderableWidget(Button.builder(rotLabel(), b -> runTransform(1, false, false, 0, 0, 0, false))
                .bounds(x + 8, y + 25, bw, 20).build());
        mirrorXBtn = addRenderableWidget(Button.builder(mirrorLabel("X", false), b -> runTransform(0, true, false, 0, 0, 0, false))
                .bounds(x + 12 + bw, y + 25, bw, 20).build());
        mirrorZBtn = addRenderableWidget(Button.builder(mirrorLabel("Z", false), b -> runTransform(0, false, true, 0, 0, 0, false))
                .bounds(x + 16 + bw * 2, y + 25, bw, 20).build());
        addRenderableWidget(Button.builder(text("transform.snap"), b -> {
            if (!WorkshopClient.snapImportToPlayer()) {
                notice = text("import.size");
            } else {
                refreshLabels();
            }
        }).bounds(x + 20 + bw * 3, y + 25, w - 28 - bw * 3, 20).build());

        int nw = (w - 36) / 6;
        addRenderableWidget(Button.builder(Component.literal("X -"), b -> nudge(-1, 0, 0)).bounds(x + 8, y + 50, nw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("X +"), b -> nudge(1, 0, 0)).bounds(x + 12 + nw, y + 50, nw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Y -"), b -> nudge(0, -1, 0)).bounds(x + 16 + nw * 2, y + 50, nw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Y +"), b -> nudge(0, 1, 0)).bounds(x + 20 + nw * 3, y + 50, nw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Z -"), b -> nudge(0, 0, -1)).bounds(x + 24 + nw * 4, y + 50, nw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Z +"), b -> nudge(0, 0, 1)).bounds(x + 28 + nw * 5, y + 50, w - 36 - nw * 5, 20).build());

        refreshLabels();
    }

    private void nudge(int dx, int dy, int dz) {
        int step = hasShiftDown() ? 5 : 1;
        runTransform(0, false, false, dx * step, dy * step, dz * step, false);
    }

    private void runTransform(int rot, boolean fx, boolean fz, int dx, int dy, int dz, boolean reset) {
        if (!WorkshopClient.transformImport(rot, fx, fz, dx, dy, dz, reset)) {
            notice = text("import.size");
        } else {
            notice = Component.empty();
        }
        refreshLabels();
    }

    private Component rotLabel() {
        var session = WorkshopClient.activeImport();
        int deg = session == null ? 0 : session.rotateSteps * 90;
        return text("transform.rotate", deg);
    }

    private Component mirrorLabel(String axis, boolean on) {
        return text(on ? "transform.mirror_on" : "transform.mirror_off", axis);
    }

    private void refreshLabels() {
        var session = WorkshopClient.activeImport();
        rotBtn.setMessage(rotLabel());
        mirrorXBtn.setMessage(mirrorLabel("X", session != null && session.mirrorX));
        mirrorZBtn.setMessage(mirrorLabel("Z", session != null && session.mirrorZ));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_R) {
            runTransform(1, false, false, 0, 0, 0, false);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        var session = WorkshopClient.activeImport();
        if (session != null) {
            parent.setNotice(WorkshopClient.importSummaryNotice(
                    session.currentAnchor(), WorkshopClient.plan.size(), session.skippedBlocks));
        }
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        // Keep the world view unobstructed; only draw the bottom control dock.
        g.fillGradient(x, y, x + w, y + h, 0xe816293a, 0xf20b1522);
        g.renderOutline(x, y, w, h, 0xff52748c);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xff54d7c5);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        var session = WorkshopClient.activeImport();
        Component header;
        int color;
        if (!notice.getString().isEmpty()) {
            header = notice;
            color = 0xffe9c492;
        } else if (session != null) {
            var a = session.currentAnchor();
            header = text("transform.info", a.getX(), a.getY(), a.getZ(),
                    session.currentWidth(), session.height, session.currentLength());
            color = 0xff87f3d9;
        } else {
            header = title;
            color = 0xff87f3d9;
        }
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(header, w - 114)),
                x + 10, y + 9, color, false);
    }
}

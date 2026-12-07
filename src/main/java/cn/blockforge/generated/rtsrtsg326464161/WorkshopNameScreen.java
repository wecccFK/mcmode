package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.PacketDistributor;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class WorkshopNameScreen extends Screen {
    private final BlockPos pos;
    private String initialName;
    private EditBox input;
    private int x, y, w, h;

    WorkshopNameScreen(BlockPos pos, String initialName) {
        super(text("naming.title"));
        this.pos = pos;
        this.initialName = initialName == null ? "" : initialName;
    }

    @Override
    protected void init() {
        w = Math.min(280, width - 20);
        h = 116;
        x = (width - w) / 2;
        y = (height - h) / 2;

        input = addRenderableWidget(new EditBox(font, x + 14, y + 46, w - 28, 20, text("naming.hint")));
        input.setMaxLength(32);
        input.setHint(text("naming.hint"));
        input.setValue(initialName);
        setInitialFocus(input);

        int half = (w - 34) / 2;
        addRenderableWidget(Button.builder(text("naming.confirm"), b -> submit()).bounds(x + 14, y + 80, half, 20).build());
        addRenderableWidget(Button.builder(text("naming.cancel"), b -> onClose()).bounds(x + w - 14 - half, y + 80, half, 20).build());
    }

    private void submit() {
        String value = input.getValue().trim();
        if (!value.isEmpty()) {
            PacketDistributor.sendToServer(new Wire.Rename(pos, value));
        }
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0xb0101b28, 0xd807111c);
        g.fillGradient(x, y, x + w, y + h, 0xff21374b, 0xff111d30);
        g.renderOutline(x, y, w, h, 0xff52748c);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xff54d7c5);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawString(font, title, x + 14, y + 14, 0xff87f3d9, false);
        g.drawString(font, text("naming.desc"), x + 14, y + 29, 0xffb7cce3, false);
    }
}

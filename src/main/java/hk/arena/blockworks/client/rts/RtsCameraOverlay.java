package hk.arena.blockworks.client.rts;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Minimal planning overlay. Deep blue panel, champagne gold heading, teal status, per the visual brief. */
final class RtsCameraOverlay {
    private static final int PANEL = 0xCC0E2233;
    private static final int GOLD = 0xFFE7C98B;
    private static final int WHITE = 0xFFF2F5F7;
    private static final int TEAL = 0xFF5FD3B6;

    private RtsCameraOverlay() {}

    static void render(GuiGraphics graphics, Minecraft mc) {
        int x = 8, y = 8;
        graphics.fill(x - 4, y - 4, x + 236, y + 56, PANEL);
        graphics.drawString(mc.font, Component.translatable("blockworks.rts.title"), x, y, GOLD);
        graphics.drawString(mc.font, Component.translatable("blockworks.rts.hint"), x, y + 12, WHITE);
        graphics.drawString(mc.font, Component.literal(String.format(
            "X %.1f  Y %.1f  Z %.1f",
            RtsCameraController.cameraX(), RtsCameraController.cameraY(),
            RtsCameraController.cameraZ())), x, y + 24, TEAL);
        graphics.drawString(mc.font, Component.literal(String.format(
            "高 %.1f  俯仰 %.0f°",
            RtsCameraController.heightAboveAnchor(), RtsCameraController.pitch())), x, y + 36, TEAL);
    }
}

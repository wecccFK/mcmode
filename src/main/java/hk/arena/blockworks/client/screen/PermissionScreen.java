package hk.arena.blockworks.client.screen;

import java.util.List;
import java.util.UUID;

import hk.arena.blockworks.client.projection.PlanningSession;
import hk.arena.blockworks.client.projection.SharedProjectionStore;
import hk.arena.blockworks.network.ProjectionPayloads;
import hk.arena.blockworks.shared.ProjectionPermissions;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Who may see and edit the projection the player is working on. The default is open, so a small
 * server can build together without configuring anything; the owner can tighten it here.
 */
public final class PermissionScreen extends Screen {

    private static final int PANEL_WIDTH = 240;

    private final UUID projectionId;

    public PermissionScreen(UUID projectionId) {
        super(Component.translatable("blockworks.permission.title"));
        this.projectionId = projectionId;
    }

    @Override
    protected void init() {
        SharedProjectionStore.Entry entry = SharedProjectionStore.get(projectionId);
        if (entry == null) {
            onClose();
            return;
        }
        int left = (width - PANEL_WIDTH) / 2;
        int top = height / 2 - 70;
        ProjectionPermissions.Mode current = entry.mode;

        for (ProjectionPermissions.Mode mode : ProjectionPermissions.Mode.values()) {
            int index = mode.ordinal();
            Button button = Button.builder(
                Component.translatable("blockworks.permission.mode." + mode.name().toLowerCase(java.util.Locale.ROOT))
                    .copy().append(mode == current ? " ✔" : ""),
                pressed -> applyMode(mode))
                .bounds(left, top + index * 24, PANEL_WIDTH, 20)
                .build();
            addRenderableWidget(button);
        }

        addRenderableWidget(Button.builder(Component.translatable("blockworks.permission.close"),
            pressed -> onClose())
            .bounds(left, top + 3 * 24 + 8, PANEL_WIDTH, 20)
            .build());
    }

    private void applyMode(ProjectionPermissions.Mode mode) {
        SharedProjectionStore.Entry entry = SharedProjectionStore.get(projectionId);
        if (entry == null) return;
        // Local preview only; the server decides and sends the authoritative snapshot back.
        entry.mode = mode;
        PacketDistributor.sendToServer(new ProjectionPayloads.Manage(projectionId,
            ProjectionPermissions.write(mode), List.copyOf(entry.members), false));
        rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        SharedProjectionStore.Entry entry = SharedProjectionStore.get(projectionId);
        int left = (width - PANEL_WIDTH) / 2;
        int top = height / 2 - 96;
        graphics.drawString(font, title, left, top, 0xFFD9B36A);
        if (entry != null) {
            graphics.drawString(font,
                Component.translatable("blockworks.permission.summary", entry.blocks.size(),
                    Component.translatable("blockworks.permission.mode." + entry.mode.name().toLowerCase(java.util.Locale.ROOT))),
                left, top + 12, 0xFFE8E4D8);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

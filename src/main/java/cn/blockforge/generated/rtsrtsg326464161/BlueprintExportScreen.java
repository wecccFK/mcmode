package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class BlueprintExportScreen extends Screen {
    private static final String[] FORMATS = {"nbt", "schem", "litematic"};
    private final WorkshopScreen parent;
    private final Path directory;
    private String fileNameInput;

    private boolean scanWorld;
    private boolean ignoreFluids = true;
    private boolean overwrite = false;
    private int format = 0;

    private EditBox nameBox;
    private Button planSourceBtn, worldSourceBtn, fluidBtn, overwriteBtn, exportBtn;
    private final Button[] formatBtns = new Button[3];
    private WorkshopClient.ScanResult cachedScan;
    private Component notice = Component.empty();
    private int x, y, w, h;

    BlueprintExportScreen(WorkshopScreen parent, Path directory, String suggestedName, int initialFormat) {
        super(text("export.title"));
        this.parent = parent;
        this.directory = directory;
        this.fileNameInput = Blueprints.sanitizeFileName(suggestedName);
        this.format = Math.floorMod(initialFormat, FORMATS.length);
        this.scanWorld = WorkshopClient.plan.isEmpty() && WorkshopClient.hasSelection();
    }

    @Override
    protected void init() {
        w = Math.min(352, width - 16);
        h = 220;
        x = (width - w) / 2;
        y = (height - h) / 2;

        int half = (w - 28) / 2;
        planSourceBtn = addRenderableWidget(Button.builder(text("export.source_plan"), b -> {
            scanWorld = false;
            notice = Component.empty();
            refreshState();
        }).bounds(x + 11, y + 28, half, 19).build());

        worldSourceBtn = addRenderableWidget(Button.builder(text("export.source_world"), b -> {
            scanWorld = true;
            notice = Component.empty();
            refreshScan();
            refreshState();
        }).bounds(x + w - 11 - half, y + 28, half, 19).build());

        fluidBtn = addRenderableWidget(Button.builder(fluidLabel(), b -> {
            ignoreFluids = !ignoreFluids;
            refreshScan();
            refreshState();
        }).bounds(x + 11, y + 90, w - 22, 18).build());

        int fw = (w - 26) / 3;
        for (int i = 0; i < FORMATS.length; i++) {
            final int idx = i;
            formatBtns[i] = addRenderableWidget(Button.builder(Component.literal("." + FORMATS[i]), b -> {
                format = idx;
                notice = Component.empty();
            }).bounds(x + 11 + i * (fw + 2), y + 113, fw, 19).build());
        }

        nameBox = addRenderableWidget(new EditBox(font, x + 11, y + 148, w - 22, 19, text("export.name_hint")));
        nameBox.setMaxLength(64);
        nameBox.setHint(text("export.name_hint"));
        nameBox.setValue(fileNameInput);
        nameBox.setResponder(s -> fileNameInput = s);
        setInitialFocus(nameBox);

        overwriteBtn = addRenderableWidget(Button.builder(overwriteLabel(), b -> {
            overwrite = !overwrite;
            overwriteBtn.setMessage(overwriteLabel());
        }).bounds(x + 11, y + 178, 128, 20).build());

        exportBtn = addRenderableWidget(Button.builder(text("export.confirm"), b -> performExport())
                .bounds(x + w - 11 - 134, y + 178, 76, 20).build());
        addRenderableWidget(Button.builder(text("export.cancel"), b -> onClose())
                .bounds(x + w - 11 - 54, y + 178, 54, 20).build());

        refreshScan();
        refreshState();
    }

    private void refreshScan() {
        cachedScan = WorkshopClient.scanAreaForExport(ignoreFluids);
    }

    private Component fluidLabel() {
        return text(ignoreFluids ? "export.fluids_skip" : "export.fluids_keep");
    }

    private Component overwriteLabel() {
        return text(overwrite ? "export.overwrite_on" : "export.overwrite_off");
    }

    private void refreshState() {
        fluidBtn.visible = scanWorld;
        fluidBtn.setMessage(fluidLabel());
        boolean canExport = scanWorld ? (cachedScan != null && cachedScan.valid()) : !WorkshopClient.plan.isEmpty();
        exportBtn.active = canExport;
    }

    private void performExport() {
        Map<BlockPos, BlockState> blocks;
        if (scanWorld) {
            refreshScan();
            if (cachedScan == null || !cachedScan.valid()) {
                notice = text(cachedScan != null && cachedScan.errorKey() != null
                        ? "export.err_" + cachedScan.errorKey() : "file_error");
                return;
            }
            blocks = cachedScan.blocks();
        } else {
            blocks = WorkshopClient.plan;
            if (blocks.isEmpty()) {
                notice = text("export.err_empty_plan");
                return;
            }
        }
        try {
            var saved = Blueprints.write(directory, blocks, FORMATS[format], nameBox.getValue(), overwrite);
            parent.setSelectedFormat(format);
            parent.setNotice(text("saved", saved.getFileName().toString()));
            if (minecraft != null) minecraft.setScreen(parent);
        } catch (Exception ex) {
            notice = text("file_error");
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && exportBtn.active) {
            performExport();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xb7172537, 0xe407111c);
        g.fillGradient(x, y, x + w, y + h, 0xff21374b, 0xff111d30);
        g.renderOutline(x, y, w, h, 0xff52748c);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xff54d7c5);
        g.fill(x + 11, y + 51, x + w - 11, y + 85, 0xff132436);
        g.renderOutline(x + 11, y + 51, w - 22, 34, 0xff2f4a62);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, x + 11, y + 11, 0xff87f3d9, false);

        // Highlight active source & format buttons
        Button activeSrc = scanWorld ? worldSourceBtn : planSourceBtn;
        g.fill(activeSrc.getX() + 2, activeSrc.getY() + 17, activeSrc.getX() + activeSrc.getWidth() - 2,
                activeSrc.getY() + 19, 0xff54d7c5);
        Button activeFmt = formatBtns[format];
        g.fill(activeFmt.getX() + 2, activeFmt.getY() + 17, activeFmt.getX() + activeFmt.getWidth() - 2,
                activeFmt.getY() + 19, 0xff54d7c5);

        // Preview status card
        Component line1, line2;
        int c1 = 0xffeff7ff, c2 = 0xffa8d8f6;
        if (scanWorld) {
            if (cachedScan != null && cachedScan.valid()) {
                line1 = text("export.preview_world", cachedScan.blocks().size(), cachedScan.width(), cachedScan.height(), cachedScan.length());
                line2 = text(cachedScan.partialUnloaded() ? "export.preview_unloaded" : "export.preview_yrange",
                        cachedScan.minY(), cachedScan.maxY());
                if (cachedScan.partialUnloaded()) c2 = 0xffe9c492;
            } else {
                String key = cachedScan == null ? "no_area" : cachedScan.errorKey();
                line1 = text("export.err_" + (List.of("no_area", "size", "empty").contains(key) ? key : "empty"));
                line2 = text("export.scan_tip");
                c1 = 0xffe9c492;
            }
        } else {
            if (WorkshopClient.plan.isEmpty()) {
                line1 = text("export.err_empty_plan");
                line2 = text("export.plan_tip");
                c1 = 0xffe9c492;
            } else {
                int[] dims = WorkshopClient.planDimensions();
                line1 = text("export.preview_plan", WorkshopClient.plan.size(), dims[0], dims[1], dims[2]);
                line2 = text("export.format_hint_" + FORMATS[format]);
            }
        }
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(line1, w - 32)),
                x + 16, y + 57, c1, false);
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(line2, w - 32)),
                x + 16, y + 70, c2, false);

        g.drawString(font, text("export.name_label"), x + 11, y + 136, 0xffb7cce3, false);
        if (!notice.getString().isEmpty()) {
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(notice, w - 22)),
                    x + 11, y + h - 14, 0xffe9c492, false);
        }
    }
}

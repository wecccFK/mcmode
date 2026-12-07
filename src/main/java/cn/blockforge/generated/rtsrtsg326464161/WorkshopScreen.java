package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class WorkshopScreen extends Screen {
    private final Wire.Open origin;
    private int crew = 1, time = 2, format, warehouseIndex = -1;
    private static final String[] FORMATS = {"nbt", "schem", "litematic"};
    private int x, y, w, h;
    private Button workers, speed, submit, cancel, save, formatBtn, visibleBtn, warehouseBtn;
    private Component notice = Component.empty();
    private boolean confirmClear, sawActive, cancelling, awaitingResponse;

    WorkshopScreen(Wire.Open origin) {
        super(text("screen.title"));
        this.origin = origin;
    }

    @Override
    protected void init() {
        w = Math.min(368, width - 16);
        h = origin.mode() == 1 ? 228 : 204;
        x = (width - w) / 2;
        y = (height - h) / 2;
        int half = (w - 29) / 2, a = x + 11, b = x + w - 11 - half;

        workers = button(a, y + 76, half, text("crew", crew), () -> {
            crew = crew % 8 + 1;
            updateCrew();
        });
        speed = button(b, y + 76, half, speedLabel(), () -> {
            time = time == 1 ? 2 : time == 2 ? 4 : 1;
            updateCrew();
        });
        submit = button(a, y + 100, half, text("submit"), () -> {
            WorkshopClient.action(Wire.START, origin, crew, time);
            awaitingResponse = true;
            notice = text("sending");
        });
        cancel = button(b, y + 100, half, text("cancel"), () -> {
            if (!cancelling) {
                cancelling = true;
                cancel.setMessage(text("confirm_cancel"));
            } else {
                cancelling = false;
                cancel.setMessage(text("cancel"));
                WorkshopClient.action(Wire.CANCEL, origin, crew, time);
            }
        });
        button(a, y + 125, half, text("folder"), () -> {
            try {
                Files.createDirectories(directory());
                Util.getPlatform().openPath(directory());
            } catch (Exception e) {
                notice = text("file_error");
            }
        });
        save = button(b, y + 125, half, exportLabel(), this::export);
        formatBtn = button(a, y + 150, half, text("format", "." + FORMATS[format]), () -> {
            format = (format + 1) % FORMATS.length;
            formatBtn.setMessage(text("format", "." + FORMATS[format]));
            save.setMessage(exportLabel());
        });
        visibleBtn = button(b, y + 150, half, text(WorkshopClient.visible ? "hide" : "show"), () -> {
            WorkshopClient.visible = !WorkshopClient.visible;
            visibleBtn.setMessage(text(WorkshopClient.visible ? "hide" : "show"));
        });

        if (origin.mode() == 1) {
            warehouseBtn = button(a, y + 175, w - 22, warehouseLabel(), this::cycleWarehouse);
        }

        // Top-right action buttons: Rename (for station), JEI Tutorial (?), and Clear
        int rightEdge = x + w - 10;
        button(rightEdge - 42, y + 9, 42, text("clear"), () -> {
            if (!confirmClear) {
                confirmClear = true;
                notice = text("confirm_clear");
            } else {
                WorkshopClient.clearPlan();
                confirmClear = false;
                notice = text("cleared");
            }
        });
        rightEdge -= 46;
        button(rightEdge - 44, y + 9, 44, text("tutorial.btn"), () -> minecraft.setScreen(new TutorialScreen(this)));
        if (origin.mode() == 1) {
            rightEdge -= 48;
            button(rightEdge - 38, y + 9, 38, text("rename.btn"),
                    () -> minecraft.setScreen(new WorkshopNameScreen(origin.origin(), origin.workshopName(), this)));
        }

        WorkshopClient.action(Wire.STATUS, origin, crew, time);
        refresh();
    }

    private Component warehouseLabel() {
        String current = origin.linkedWarehouse();
        if (current != null && !current.isBlank()) {
            return text("warehouse.linked", current);
        }
        if (origin.options().isEmpty()) {
            return text("warehouse.none");
        }
        return text("warehouse.pick", origin.options().size());
    }

    private void cycleWarehouse() {
        var opts = origin.options();
        if (opts.isEmpty()) {
            notice = text("warehouse.tip");
            return;
        }
        warehouseIndex++;
        if (warehouseIndex >= opts.size()) {
            warehouseIndex = -1;
            PacketDistributor.sendToServer(new Wire.SelectWarehouse(origin.origin(), origin.origin(), true));
            warehouseBtn.setMessage(text("warehouse.cleared"));
            return;
        }
        var picked = opts.get(warehouseIndex);
        PacketDistributor.sendToServer(new Wire.SelectWarehouse(origin.origin(), picked.pos(), false));
        warehouseBtn.setMessage(text("warehouse.linked", picked.label()));
    }

    private Button button(int x, int y, int width, Component label, Runnable run) {
        return addRenderableWidget(Button.builder(label, b -> run.run()).bounds(x, y, width, 20).build());
    }

    private Component exportLabel() {
        return text("export", "." + FORMATS[format]);
    }

    private Component speedLabel() {
        return text("speed." + time, time);
    }

    private void updateCrew() {
        workers.setMessage(text("crew", crew));
        speed.setMessage(speedLabel());
        if (WorkshopClient.status.active()) {
            WorkshopClient.action(Wire.SETTINGS, origin, crew, time);
        }
    }

    private void refresh() {
        boolean active = WorkshopClient.status.active();
        if (active && !sawActive) {
            crew = WorkshopClient.status.crew();
            time = WorkshopClient.status.timeMultiplier();
            workers.setMessage(text("crew", crew));
            speed.setMessage(speedLabel());
        }
        if (awaitingResponse && (active || !WorkshopClient.status.reason().equals("idle"))) {
            awaitingResponse = false;
            notice = Component.empty();
        }
        if (!active && cancelling) {
            cancelling = false;
            cancel.setMessage(text("cancel"));
        }
        sawActive = active;
        submit.active = origin.mode() != 0 && !active && !WorkshopClient.plan.isEmpty();
        cancel.active = active;
        save.active = !WorkshopClient.plan.isEmpty();
    }

    @Override
    public void tick() {
        refresh();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Path directory() {
        return minecraft.gameDirectory.toPath().resolve("schematics");
    }

    private void export() {
        try {
            var path = Blueprints.write(directory(), WorkshopClient.plan, FORMATS[format]);
            notice = text("saved", path.getFileName().toString());
        } catch (Exception ex) {
            notice = text("file_error");
        }
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || paths.size() != 1 || !Blueprints.supports(paths.getFirst())) {
            notice = text("file_error");
            return;
        }
        try {
            var data = Blueprints.read(paths.getFirst());
            var at = WorkshopClient.importAnchor();
            if (!minecraft.level.isInWorldBounds(at)
                    || !minecraft.level.isInWorldBounds(at.offset(data.width() - 1, data.height() - 1, data.length() - 1))) {
                notice = text("import.size");
                return;
            }
            WorkshopClient.imported(data.cells(), at, data.width(), data.length());
            notice = text("imported", data.cells().size(), at.getX(), at.getY(), at.getZ());
            refresh();
        } catch (IOException ex) {
            String key = ex.getMessage();
            notice = text(key != null && List.of("size", "missing_block", "version", "empty").contains(key) ? "import." + key : "file_error");
        } catch (RuntimeException ex) {
            notice = text("file_error");
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0xb7172537, 0xe407111c);
        g.fillGradient(x, y, x + w, y + h, 0xff21374b, 0xff111d30);
        g.renderOutline(x, y, w, h, 0xff52748c);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xff54d7c5);
        g.fill(x + 9, y + 34, x + w - 9, y + 69, 0xff132436);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        var s = WorkshopClient.status;
        var count = WorkshopClient.plan.size();
        int titleMaxWidth = origin.mode() == 1 ? w - 150 : w - 108;
        Component titleText = origin.mode() == 1 && !origin.workshopName().isBlank()
                ? Component.literal(origin.workshopName())
                : getTitle();
        draw(g, titleText, x + 12, y + 10, titleMaxWidth, 0xff87f3d9);

        var label = origin.mode() == 1 ? "station" : origin.mode() == 2 ? "villager" : "planner";
        draw(g, text("mode." + label), x + 12, y + 22, titleMaxWidth, 0xffb7cce3);

        draw(
                g,
                s.active()
                        ? text("contract.progress", s.placed(), s.total(), s.reserved())
                        : text("preview.progress", WorkshopClient.matched, count, (Math.max(0, count - WorkshopClient.matched) + 15) / 16),
                x + 15, y + 40, w - 28, 0xffeff7ff
        );
        int max = s.active() ? s.total() : count;
        int done = s.active() ? s.placed() : WorkshopClient.matched;
        g.fill(x + 15, y + 54, x + w - 15, y + 58, 0xff374b62);
        if (max > 0) {
            g.fill(x + 15, y + 54, x + 15 + (w - 30) * Math.min(done, max) / max, y + 58, 0xff63e5ab);
        }
        Component summary = s.active() || !s.reason().equals("idle")
                ? text("status." + s.reason())
                : text(origin.mode() == 0 ? "hire_tip" : "hire_materials");
        draw(g, summary, x + 15, y + 60, w - 28, 0xffe9c492);
        draw(g, notice.getString().isEmpty() ? text("drag") : notice, x + 12, y + h - 18, w - 22, 0xffa8d8f6);
    }

    private void draw(GuiGraphics g, Component text, int x, int y, int width, int color) {
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(text, width)), x, y, color, false);
    }
}

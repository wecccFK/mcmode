package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;

final class SchematicBrowserScreen extends Screen {
    private static final String[] FILTERS = {"all", "nbt", "schem", "litematic"};
    private final WorkshopScreen parent;
    private final Path directory;
    private final Map<Path, Blueprints.Summary> cache = new HashMap<>();

    private EditBox searchBox;
    private String query = "";
    private int filter = 0;
    private List<Blueprints.FileEntry> allFiles = List.of();
    private List<Blueprints.FileEntry> filtered = List.of();
    private int selectedIndex = -1;
    private int scrollOffset = 0;
    private int lastClickedIndex = -1;
    private long lastClickMs = 0L;
    private Blueprints.Summary selectedSummary;
    private Component notice = Component.empty();

    private Button importDirectBtn, importAdjustBtn;
    private int x, y, w, h;
    private int listX, listY, listW, listH, rowH = 18, visibleRows;
    private int infoX, infoY, infoW, infoH;
    private final int[] tabBoundsX = new int[4];
    private int tabW, tabY;

    SchematicBrowserScreen(WorkshopScreen parent, Path directory) {
        super(text("browser.title"));
        this.parent = parent;
        this.directory = directory;
    }

    @Override
    protected void init() {
        w = Math.min(418, width - 16);
        h = Math.min(276, height - 14);
        x = (width - w) / 2;
        y = (height - h) / 2;

        // Top-right buttons: Refresh, Open Folder, Back
        int right = x + w - 10;
        addRenderableWidget(Button.builder(text("browser.back"), b -> onClose()).bounds(right - 40, y + 7, 40, 18).build());
        right -= 44;
        addRenderableWidget(Button.builder(text("folder"), b -> openFolder()).bounds(right - 82, y + 7, 82, 18).build());
        right -= 86;
        addRenderableWidget(Button.builder(text("browser.refresh"), b -> reloadFiles(true)).bounds(right - 42, y + 7, 42, 18).build());

        searchBox = addRenderableWidget(new EditBox(font, x + 10, y + 29, w - 20, 18, text("browser.search")));
        searchBox.setMaxLength(80);
        searchBox.setHint(text("browser.search"));
        searchBox.setValue(query);
        searchBox.setResponder(s -> {
            query = s;
            applyFilter();
        });
        setInitialFocus(searchBox);

        tabY = y + 51;
        tabW = (w - 26) / 4;
        for (int i = 0; i < FILTERS.length; i++) {
            final int idx = i;
            int tx = x + 10 + i * (tabW + 2);
            tabBoundsX[i] = tx;
            Component label = i == 0 ? text("palette.all") : Component.literal("." + FILTERS[i]);
            addRenderableWidget(Button.builder(label, b -> {
                filter = idx;
                applyFilter();
            }).bounds(tx, tabY, tabW, 18).build());
        }

        listX = x + 10;
        listY = y + 74;
        listH = Math.max(54, h - 108);
        listW = (w - 28) * 56 / 100;
        visibleRows = Math.max(1, listH / rowH);

        infoX = listX + listW + 8;
        infoY = listY;
        infoW = x + w - 10 - infoX;
        infoH = listH;

        int btnY = y + h - 26;
        importAdjustBtn = addRenderableWidget(Button.builder(text("browser.import_adjust"), b -> importSelected(true))
                .bounds(x + w - 10 - 96, btnY, 96, 19).build());
        importDirectBtn = addRenderableWidget(Button.builder(text("browser.import_direct"), b -> importSelected(false))
                .bounds(x + w - 10 - 96 - 78, btnY, 74, 19).build());

        reloadFiles(false);
    }

    private void openFolder() {
        try {
            Files.createDirectories(directory);
            Util.getPlatform().openPath(directory);
        } catch (Exception e) {
            notice = text("file_error");
        }
    }

    private void reloadFiles(boolean clearCache) {
        if (clearCache) cache.clear();
        try {
            Files.createDirectories(directory);
            allFiles = Blueprints.listFiles(directory);
            notice = Component.empty();
        } catch (IOException e) {
            allFiles = List.of();
            notice = text("file_error");
        }
        applyFilter();
    }

    private void applyFilter() {
        String term = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        String prevPath = selectedIndex >= 0 && selectedIndex < filtered.size()
                ? filtered.get(selectedIndex).relativeName() : null;
        filtered = allFiles.stream()
                .filter(e -> filter == 0 || e.format().equals(FILTERS[filter]))
                .filter(e -> term.isEmpty() || e.relativeName().toLowerCase(Locale.ROOT).contains(term))
                .toList();
        scrollOffset = 0;
        selectedIndex = -1;
        if (prevPath != null) {
            for (int i = 0; i < filtered.size(); i++) {
                if (filtered.get(i).relativeName().equals(prevPath)) {
                    selectedIndex = i;
                    break;
                }
            }
        }
        if (selectedIndex < 0 && !filtered.isEmpty()) selectedIndex = 0;
        ensureVisible();
        inspectSelected();
    }

    private void ensureVisible() {
        if (selectedIndex < 0) return;
        if (selectedIndex < scrollOffset) scrollOffset = selectedIndex;
        if (selectedIndex >= scrollOffset + visibleRows) scrollOffset = selectedIndex - visibleRows + 1;
        int maxScroll = Math.max(0, filtered.size() - visibleRows);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    private void inspectSelected() {
        if (selectedIndex < 0 || selectedIndex >= filtered.size()) {
            selectedSummary = null;
        } else {
            var entry = filtered.get(selectedIndex);
            selectedSummary = cache.computeIfAbsent(entry.path(), p -> Blueprints.inspect(entry));
        }
        boolean ready = selectedSummary != null && selectedSummary.valid();
        importDirectBtn.active = ready;
        importAdjustBtn.active = ready;
    }

    private void importSelected(boolean openTransform) {
        if (selectedIndex < 0 || selectedIndex >= filtered.size()) return;
        importPath(filtered.get(selectedIndex).path(), openTransform);
    }

    private void importPath(Path path, boolean openTransform) {
        if (minecraft == null || minecraft.level == null) return;
        try {
            var data = Blueprints.read(path);
            if (!WorkshopClient.beginImport(data)) {
                notice = text("import.size");
                return;
            }
            var at = WorkshopClient.importAnchor();
            if (WorkshopClient.activeImport() != null) {
                at = WorkshopClient.activeImport().currentAnchor();
            }
            Component msg = WorkshopClient.importSummaryNotice(at, data.cells().size(), data.skippedBlocks());
            parent.setNotice(msg);
            if (openTransform) {
                minecraft.setScreen(new BlueprintTransformScreen(parent, msg));
            } else {
                minecraft.setScreen(parent);
            }
        } catch (IOException ex) {
            String key = ex.getMessage();
            notice = text(key != null && List.of("size", "missing_block", "version", "empty").contains(key)
                    ? "import." + key : "file_error");
        } catch (RuntimeException ex) {
            notice = text("file_error");
        }
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (paths.size() != 1 || !Blueprints.supports(paths.getFirst())) {
            notice = text("file_error");
            return;
        }
        importPath(paths.getFirst(), true);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && mx >= listX && mx < listX + listW - 6 && my >= listY && my < listY + visibleRows * rowH) {
            int row = (int) ((my - listY) / rowH);
            int idx = scrollOffset + row;
            if (idx >= 0 && idx < filtered.size()) {
                selectedIndex = idx;
                inspectSelected();
                long now = Util.getMillis();
                if (idx == lastClickedIndex && now - lastClickMs < 350L && selectedSummary != null && selectedSummary.valid()) {
                    importSelected(true);
                    return true;
                }
                lastClickedIndex = idx;
                lastClickMs = now;
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int maxScroll = Math.max(0, filtered.size() - visibleRows);
        if (maxScroll > 0) {
            scrollOffset = Mth.clamp(scrollOffset - (int) Math.signum(dy) * 2, 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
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
        g.fill(listX, listY, listX + listW, listY + listH, 0xff102030);
        g.renderOutline(listX, listY, listW, listH, 0xff2f4a62);
        g.fill(infoX, infoY, infoX + infoW, infoY + infoH, 0xff132436);
        g.renderOutline(infoX, infoY, infoW, infoH, 0xff2f4a62);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, x + 10, y + 12, 0xff87f3d9, false);

        // Active tab highlight bar
        int activeTabX = tabBoundsX[filter];
        g.fill(activeTabX + 2, tabY + 17, activeTabX + tabW - 2, tabY + 19, 0xff54d7c5);

        // File list rows
        if (filtered.isEmpty()) {
            var emptyLines = font.split(text("browser.empty"), listW - 14);
            int ty = listY + 14;
            for (var line : emptyLines) {
                g.drawString(font, line, listX + 7, ty, 0xff97b4cc, false);
                ty += 11;
            }
        } else {
            int textW = listW - 8;
            for (int r = 0; r < visibleRows; r++) {
                int idx = scrollOffset + r;
                if (idx >= filtered.size()) break;
                int ry = listY + r * rowH;
                boolean selected = idx == selectedIndex;
                boolean hovered = mx >= listX && mx < listX + listW - 6 && my >= ry && my < ry + rowH;
                if (selected) {
                    g.fill(listX + 1, ry + 1, listX + listW - 6, ry + rowH - 1, 0xff244c63);
                    g.renderOutline(listX + 1, ry + 1, listW - 7, rowH - 2, 0xff54d7c5);
                } else if (hovered) {
                    g.fill(listX + 1, ry + 1, listX + listW - 6, ry + rowH - 1, 0xff1b3348);
                }

                var entry = filtered.get(idx);
                String tag = switch (entry.format()) {
                    case "schem" -> "SCH";
                    case "litematic" -> "LIT";
                    default -> "NBT";
                };
                int tagColor = switch (entry.format()) {
                    case "schem" -> 0xffe9c492;
                    case "litematic" -> 0xff8ed6fb;
                    default -> 0xff7cebb9;
                };
                g.fill(listX + 4, ry + 3, listX + 26, ry + rowH - 3, 0xff0c1926);
                g.drawString(font, tag, listX + 6, ry + 5, tagColor, false);

                String sizeStr = formatBytes(entry.fileBytes());
                int sizeW = font.width(sizeStr);
                int nameX = listX + 30;
                int maxNameW = Math.max(20, textW - 32 - sizeW - 8);
                FormattedCharSequence nameSeq = net.minecraft.locale.Language.getInstance()
                        .getVisualOrder(font.substrByWidth(Component.literal(entry.relativeName()), maxNameW));
                g.drawString(font, nameSeq, nameX, ry + 5, selected ? 0xffffffff : 0xffdbeaf7, false);
                g.drawString(font, sizeStr, listX + listW - 9 - sizeW, ry + 5, 0xff89a8c2, false);
            }

            if (filtered.size() > visibleRows) {
                int trackX = listX + listW - 5;
                g.fill(trackX, listY + 2, trackX + 3, listY + listH - 2, 0xff0b1622);
                int thumbH = Math.max(14, (listH - 4) * visibleRows / filtered.size());
                int maxOff = filtered.size() - visibleRows;
                int thumbY = listY + 2 + (listH - 4 - thumbH) * scrollOffset / Math.max(1, maxOff);
                g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xff54d7c5);
            }
        }

        // Right metadata inspector card
        renderInspector(g);

        // Footer notice or drag-drop tip
        int footerMaxW = Math.max(40, w - 196);
        Component footer = notice.getString().isEmpty() ? text("browser.hint") : notice;
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(footer, footerMaxW)),
                x + 10, y + h - 20, notice.getString().isEmpty() ? 0xff9ec5e0 : 0xffe9c492, false);
    }

    private void renderInspector(GuiGraphics g) {
        int ix = infoX + 7;
        int iy = infoY + 7;
        int iw = infoW - 14;
        if (selectedSummary == null) {
            for (var line : font.split(text("browser.select_tip"), iw)) {
                g.drawString(font, line, ix, iy, 0xff8eb0cb, false);
                iy += 11;
            }
            return;
        }
        String displayTitle = !selectedSummary.title().isBlank() ? selectedSummary.title() : selectedSummary.relativeName();
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(Component.literal(displayTitle), iw)),
                ix, iy, 0xff87f3d9, false);
        iy += 13;
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(
                        Component.literal("." + selectedSummary.format() + " · " + formatBytes(selectedSummary.fileBytes())), iw)),
                ix, iy, 0xff9ec2dc, false);
        iy += 14;

        if (!selectedSummary.valid()) {
            for (var line : font.split(text("import." + (selectedSummary.errorKey().equals("file") ? "invalid" : selectedSummary.errorKey())), iw)) {
                g.drawString(font, line, ix, iy, 0xfff38b8b, false);
                iy += 11;
            }
            return;
        }

        g.drawString(font, text("browser.dims", selectedSummary.width(), selectedSummary.height(), selectedSummary.length()),
                ix, iy, 0xffeff7ff, false);
        iy += 12;
        g.drawString(font, text("browser.blocks", selectedSummary.blockCount()),
                ix, iy, 0xff7cebb9, false);
        iy += 14;

        if (selectedSummary.skippedBlocks() > 0) {
            for (var line : font.split(text("browser.skipped", selectedSummary.skippedBlocks()), iw)) {
                if (iy > infoY + infoH - 12) break;
                g.drawString(font, line, ix, iy, 0xffe9c492, false);
                iy += 11;
            }
            if (!selectedSummary.skippedIds().isEmpty() && iy <= infoY + infoH - 12) {
                String sample = String.join(", ", selectedSummary.skippedIds().subList(0, Math.min(2, selectedSummary.skippedIds().size())));
                if (selectedSummary.skippedIds().size() > 2) sample += " ...";
                for (var line : font.split(Component.literal(sample), iw)) {
                    if (iy > infoY + infoH - 12) break;
                    g.drawString(font, line, ix, iy, 0xffb39e82, false);
                    iy += 10;
                }
            }
        } else {
            g.drawString(font, text("browser.ready"), ix, iy, 0xff63e5ab, false);
        }
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + "B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1fK", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1fM", bytes / (1024.0 * 1024.0));
    }
}

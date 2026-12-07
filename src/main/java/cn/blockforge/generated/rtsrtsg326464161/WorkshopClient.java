package cn.blockforge.generated.rtsrtsg326464161;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.*;

import static cn.blockforge.generated.rtsrtsg326464161.GeneratedMod.text;
import static org.lwjgl.glfw.GLFW.*;

@EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT)
public final class WorkshopClient {
    private static final Cell DEFAULT_BRUSH = new Cell(Blocks.OAK_PLANKS.defaultBlockState(), null);
    static final KeyMapping VIEW = key("view", GLFW_KEY_G), MENU = key("menu", GLFW_KEY_H);
    static final KeyMapping LAYER_UP = key("up", GLFW_KEY_PAGE_UP), LAYER_DOWN = key("down", GLFW_KEY_PAGE_DOWN);
    static final KeyMapping RESELECT = key("area", GLFW_KEY_R), TURN = key("turn", GLFW_KEY_T);
    private static KeyMapping key(String name, int code) { return new KeyMapping("key.workshop." + name, InputConstants.Type.KEYSYM, code, "key.categories.workshop"); }
    static final Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
    static final Map<BlockPos, ItemStack> items = new LinkedHashMap<>();
    static BlockPos first, second;
    static int layer, matched;
    static boolean flying, visible = true, selecting = true, showDone;
    static Wire.Status status = new Wire.Status(false, 0, 0, 0, 0, 0, "idle");
    private static Vec3 current, previous, pivot;
    private static float yaw, pitch = 60;
    private static double pointerX = .5, pointerY = .5;
    private static final Matrix4f inverseViewProjection = new Matrix4f();
    private static Vec3 frameCamera;
    private static BlockPos hover, selectStart, lastPaint;
    private static int pointerButton = -1, ticks, hotbarSlot;
    private static boolean rotating, paletteRequested;
    private static double orbitMotion;
    private static long orbitStart;
    private static Cell brush = DEFAULT_BRUSH, strokeBrush;
    private static final EditHistory history = new EditHistory();
    private static net.minecraft.client.multiplayer.ClientLevel last;

    static final class ImportSession {
        final Map<BlockPos, BlockState> raw;
        final int width, height, length;
        final BlockPos baseAnchor;
        final int skippedBlocks;
        final List<String> skippedIds;
        final String title;
        int rotateSteps;
        boolean mirrorX;
        boolean mirrorZ;
        BlockPos offset = BlockPos.ZERO;

        ImportSession(
                Map<BlockPos, BlockState> raw,
                int width,
                int height,
                int length,
                BlockPos baseAnchor,
                int skippedBlocks,
                List<String> skippedIds,
                String title
        ) {
            this.raw = raw;
            this.width = width;
            this.height = height;
            this.length = length;
            this.baseAnchor = baseAnchor;
            this.skippedBlocks = skippedBlocks;
            this.skippedIds = skippedIds;
            this.title = title == null ? "" : title;
        }

        BlockPos currentAnchor() {
            return baseAnchor.offset(offset);
        }

        int currentWidth() {
            return (rotateSteps % 2 == 0) ? width : length;
        }

        int currentLength() {
            return (rotateSteps % 2 == 0) ? length : width;
        }
    }

    record ScanResult(
            Map<BlockPos, BlockState> blocks,
            int width,
            int height,
            int length,
            int minY,
            int maxY,
            boolean partialUnloaded,
            String errorKey
    ) {
        boolean valid() {
            return errorKey == null && !blocks.isEmpty();
        }
    }

    private static ImportSession activeImport;

    public static float yaw() { return yaw; }
    public static float pitch() { return pitch; }
    public static Vec3 camera(float partial) { return flying && previous != null ? previous.lerp(current, partial) : null; }
    record Cell(BlockState state, ItemStack item) {
        Component name() { return item != null ? item.getHoverName() : state.getBlock().getName(); }
    }

    @EventBusSubscriber(modid = GeneratedMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent static void keys(RegisterKeyMappingsEvent e) {
            for (var key : List.of(VIEW, MENU, LAYER_UP, LAYER_DOWN, RESELECT, TURN)) e.register(key);
            Wire.clientOpen = packet -> Minecraft.getInstance().setScreen(new WorkshopScreen(packet));
            Wire.clientOpenNaming = packet -> Minecraft.getInstance().setScreen(new WorkshopNameScreen(packet.pos(), packet.currentName()));
            Wire.clientOpenTutorial = packet -> Minecraft.getInstance().setScreen(new TutorialScreen(Minecraft.getInstance().screen));
            Wire.clientStatus = packet -> {
                status = packet;
                if (!packet.active() && !packet.reason().equals("idle") && Minecraft.getInstance().player != null)
                    Minecraft.getInstance().player.displayClientMessage(text("status." + packet.reason()), true);
            };
        }
    }

    @SubscribeEvent static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        last = null; flying = false; selecting = true; rotating = false; clearPlan(); frameCamera = null; brush = DEFAULT_BRUSH;
        paletteRequested = false; matched = 0; status = new Wire.Status(false, 0, 0, 0, 0, 0, "idle");
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (last != mc.level) {
            last = mc.level; flying = false; selecting = true; rotating = false; clearPlan(); frameCamera = null; brush = DEFAULT_BRUSH;
            paletteRequested = false; matched = 0; status = new Wire.Status(false, 0, 0, 0, 0, 0, "idle");
        }
        if (mc.player == null || mc.level == null) return;
        if (!mc.player.isAlive() || mc.player.isSpectator()) flying = false;
        if (!flying || mc.screen != null || !mc.mouseHandler.isMouseGrabbed() || !mc.isWindowActive()) stopPointer();
        if (paletteRequested) {
            paletteRequested = false;
            if (flying && mc.screen == null) openPalette(mc);
        }
        if (mc.screen == null) {
            while (VIEW.consumeClick()) {
                if (flying) { flying = false; stopPointer(); frameCamera = null; }
                else if (mc.player.isAlive() && !mc.player.isSpectator()) {
                    yaw = Math.round(mc.player.getYRot() / 90) * 90f; pitch = 60;
                    Vec3 forward = Vec3.directionFromRotation(0, yaw);
                    pivot = mc.player.position().add(0, 32, 0).subtract(forward.scale(32 / Math.tan(Math.toRadians(pitch))));
                    current = previous = pivot; flying = true; visible = true; pointerX = pointerY = .5; frameCamera = null;
                    hotbarSlot = mc.player.getInventory().selected;
                    recall(hotbarSlot, mc);
                }
            }
            while (MENU.consumeClick()) { stopPointer(); mc.setScreen(new WorkshopScreen(new Wire.Open(0, BlockPos.ZERO, 0, "", "", List.of()))); }
            if (flying && mc.screen == null) {
                while (TURN.consumeClick()) { finishStroke(); yaw = Mth.wrapDegrees(yaw + 90); frameCamera = null; }
                while (RESELECT.consumeClick()) reselect();
                while (LAYER_UP.consumeClick()) changeLayer(1);
                while (LAYER_DOWN.consumeClick()) changeLayer(-1);
                int slot = mc.player.getInventory().selected;
                if (slot != hotbarSlot) { hotbarSlot = slot; recall(slot, mc); }
            }
        }
        previous = current;
        if (flying && mc.screen == null) {
            var o = mc.options; var direction = Vec3.directionFromRotation(0, yaw); var right = Vec3.directionFromRotation(0, yaw + 90);
            double f = (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0), r = (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0);
            double y = (o.keyJump.isDown() ? 1 : 0) - (o.keyShift.isDown() ? 1 : 0);
            moveCamera(direction.scale(f * .74).add(right.scale(r * .74)).add(0, y * .65, 0));
        }
        if (++ticks % 10 == 0 && (visible || mc.screen instanceof WorkshopScreen || mc.screen instanceof BlueprintTransformScreen)) {
            refreshMatched();
        }
    }

    private static void refreshMatched() {
        var mc = Minecraft.getInstance();
        matched = 0;
        if (mc.level == null) return;
        for (var entry : plan.entrySet()) {
            if (mc.level.isLoaded(entry.getKey()) && mc.level.getBlockState(entry.getKey()) == entry.getValue()) {
                matched++;
            }
        }
    }

    private static void moveCamera(Vec3 offset) {
        var next = current.add(offset);
        current = new Vec3(Mth.clamp(next.x, pivot.x - 64, pivot.x + 64), Mth.clamp(next.y, pivot.y - 30, pivot.y + 48), Mth.clamp(next.z, pivot.z - 64, pivot.z + 64));
    }

    public static boolean movePointer(double dx, double dy) {
        var mc = Minecraft.getInstance();
        if (!flying || mc.screen != null) return false;
        if (rotating) {
            orbitMotion += Math.abs(dx) + Math.abs(dy);
            if (orbitMotion > 2) {
                yaw = Mth.wrapDegrees(yaw + (float) dx * .23f);
                pitch = Mth.clamp(pitch + (float) dy * .23f, 15, 89);
            }
        } else if (dx != 0 || dy != 0) {
            pointerX = Mth.clamp(pointerX + dx / Math.max(1, mc.getWindow().getScreenWidth()), .002, .998);
            pointerY = Mth.clamp(pointerY + dy / Math.max(1, mc.getWindow().getScreenHeight()), .002, .998);
            if (!selecting && pointerButton != -1) paintTo(target());
        }
        return true;
    }

    @SubscribeEvent static void input(MovementInputUpdateEvent e) {
        if (!flying) return;
        var in = e.getInput(); in.forwardImpulse = in.leftImpulse = 0; in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }
    @SubscribeEvent static void interaction(InputEvent.InteractionKeyMappingTriggered e) {
        if (flying) { e.setCanceled(true); e.setSwingHand(false); }
    }
    @SubscribeEvent static void keyPressed(InputEvent.Key e) {
        var mc = Minecraft.getInstance();
        if (!flying || mc.screen != null || e.getAction() != GLFW_PRESS) return;
        int digit = e.getKey() - GLFW_KEY_1;
        if (digit >= 0 && digit < 9 && mc.player != null) {
            mc.player.getInventory().selected = digit;
            hotbarSlot = digit;
            recall(digit, mc);
            return;
        }
        if (mc.options.keyInventory.matches(e.getKey(), e.getScanCode())) {
            while (mc.options.keyInventory.consumeClick()) { }
            paletteRequested = true;
        } else if ((e.getModifiers() & (GLFW_MOD_CONTROL | GLFW_MOD_SUPER)) != 0) {
            if (e.getKey() == GLFW_KEY_Z) undo((e.getModifiers() & GLFW_MOD_SHIFT) != 0);
            else if (e.getKey() == GLFW_KEY_Y) undo(true);
        }
    }
    @SubscribeEvent static void scroll(InputEvent.MouseScrollingEvent e) {
        var mc = Minecraft.getInstance();
        if (!flying || mc.screen != null || current == null) return;
        e.setCanceled(true);
        finishStroke();
        moveCamera(Vec3.directionFromRotation(pitch, yaw).scale(Mth.clamp(e.getScrollDeltaY(), -3, 3) * 2.8));
    }
    @SubscribeEvent static void mouse(InputEvent.MouseButton.Pre e) {
        var mc = Minecraft.getInstance();
        int button = e.getButton();
        if (!flying || mc.player == null || mc.level == null || mc.screen != null || !mc.mouseHandler.isMouseGrabbed()
                || (button != GLFW_MOUSE_BUTTON_LEFT && button != GLFW_MOUSE_BUTTON_RIGHT && button != GLFW_MOUSE_BUTTON_MIDDLE)) return;
        e.setCanceled(true);
        if (e.getAction() == GLFW_RELEASE) {
            if (button == GLFW_MOUSE_BUTTON_MIDDLE) {
                boolean tap = rotating && orbitMotion <= 2 && System.nanoTime() - orbitStart < 250_000_000L;
                rotating = false;
                if (tap && !selecting && !overToolbar(mc)) sample(target());
            }
            if (button == pointerButton) {
                var p = target();
                if (selecting && button == GLFW_MOUSE_BUTTON_LEFT) {
                    if (selectStart != null && p != null) setArea(selectStart, p);
                    else first = null;
                } else if (!selecting) paintTo(p);
                finishStroke();
            }
            return;
        }
        if (e.getAction() != GLFW_PRESS) return;
        if (button == GLFW_MOUSE_BUTTON_MIDDLE) {
            finishStroke(); rotating = true; orbitMotion = 0; orbitStart = System.nanoTime(); return;
        }
        if (rotating || pointerButton != -1) return;
        if (button == GLFW_MOUSE_BUTTON_LEFT && overToolbar(mc)) { toolbarClick(mc); return; }
        if (overToolbar(mc)) return;
        var p = target(); int modifiers = e.getModifiers();
        if (selecting) {
            if (p == null) return;
            if (button == GLFW_MOUSE_BUTTON_LEFT) { first = selectStart = p; second = null; pointerButton = button; }
            else if (first != null) setArea(first, p);
            return;
        }
        if ((modifiers & GLFW_MOD_ALT) != 0 && button == GLFW_MOUSE_BUTTON_LEFT) { sample(p); return; }
        if ((modifiers & (GLFW_MOD_SHIFT | GLFW_MOD_CONTROL)) != 0) {
            fill(button == GLFW_MOUSE_BUTTON_LEFT, (modifiers & GLFW_MOD_CONTROL) != 0); return;
        }
        if (!inside(p)) return;
        pointerButton = button; strokeBrush = brush; paintTo(p);
    }

    private static BlockPos target() {
        var mc = Minecraft.getInstance();
        if (!flying || frameCamera == null || mc.level == null || mc.player == null) return null;
        var ndc = inverseViewProjection.transform(new Vector4f((float) (pointerX * 2 - 1), (float) (1 - pointerY * 2), 0, 1));
        if (!Float.isFinite(ndc.w) || Math.abs(ndc.w) < 1e-6f) return null;
        var dir = new Vec3(ndc.x / ndc.w, ndc.y / ndc.w, ndc.z / ndc.w).normalize();
        if (!selecting) {
            if (Math.abs(dir.y) < 1e-6) return null;
            double t = (layer + .5 - frameCamera.y) / dir.y;
            if (t < 0 || t > 150) return null;
            return BlockPos.containing(frameCamera.add(dir.scale(t)));
        }
        var hit = mc.level.clip(new ClipContext(frameCamera, frameCamera.add(dir.scale(150)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().above() : null;
    }
    private static void setArea(BlockPos start, BlockPos end) {
        if (Math.abs(end.getX() - start.getX()) >= 64 || Math.abs(end.getZ() - start.getZ()) >= 64) {
            Minecraft.getInstance().player.displayClientMessage(text("area_limit"), true); return;
        }
        first = start; second = end; layer = start.getY(); selecting = false;
    }
    private static void reselect() { finishStroke(); selecting = true; first = second = null; }
    private static void changeLayer(int amount) {
        if (selecting || first == null) return;
        finishStroke();
        var level = Minecraft.getInstance().level;
        layer = Mth.clamp(layer + amount, Math.max(level.getMinBuildHeight(), first.getY() - 63), Math.min(level.getMaxBuildHeight() - 1, first.getY() + 63));
    }
    static BlockPos importAnchor() {
        var mc = Minecraft.getInstance();
        if (first != null && second != null) return new BlockPos(Math.min(first.getX(), second.getX()), layer, Math.min(first.getZ(), second.getZ()));
        var at = target(); if (at != null) return at;
        return mc.player.blockPosition().relative(mc.player.getDirection(), 3);
    }
    static void clearPlan() {
        stopPointer(); plan.clear(); items.clear(); history.clear(); GhostRenderer.clear();
        matched = 0; first = second = hover = null; selecting = true; activeImport = null;
    }
    static void imported(Map<BlockPos, BlockState> blocks, BlockPos at, int width, int length) {
        clearPlan(); blocks.forEach((p, s) -> putCell(at.offset(p), new Cell(s, null)));
        first = at; second = at.offset(width - 1, 0, length - 1); layer = at.getY(); selecting = false; visible = true;
        refreshMatched();
    }

    static boolean hasPlan() {
        return !plan.isEmpty();
    }

    static boolean hasSelection() {
        return first != null && second != null;
    }

    static ImportSession activeImport() {
        return activeImport;
    }

    static String activeBlueprintTitle() {
        return activeImport != null ? activeImport.title : "";
    }

    static int[] planDimensions() {
        if (plan.isEmpty()) return new int[]{0, 0, 0};
        int minX = Integer.MAX_VALUE, minY = minX, minZ = minX;
        int maxX = Integer.MIN_VALUE, maxY = maxX, maxZ = maxX;
        for (var p : plan.keySet()) {
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
        }
        return new int[]{maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1};
    }

    static boolean beginImport(Blueprints.Data data) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || data == null || data.cells().isEmpty()) return false;
        BlockPos anchor = importAnchor();
        int minH = mc.level.getMinBuildHeight();
        int maxH = mc.level.getMaxBuildHeight();
        if (data.height() <= maxH - minH) {
            int clampedY = Mth.clamp(anchor.getY(), minH, maxH - data.height());
            anchor = new BlockPos(anchor.getX(), clampedY, anchor.getZ());
        }
        if (!mc.level.isInWorldBounds(anchor)
                || !mc.level.isInWorldBounds(anchor.offset(data.width() - 1, data.height() - 1, data.length() - 1))) {
            return false;
        }
        activeImport = new ImportSession(
                Map.copyOf(data.cells()),
                data.width(),
                data.height(),
                data.length(),
                anchor,
                data.skippedBlocks(),
                data.skippedIds(),
                data.title()
        );
        return applyImportTransform(true);
    }

    static boolean prepareTransform() {
        if (activeImport != null) return true;
        if (plan.isEmpty()) return false;
        int minX = Integer.MAX_VALUE, minY = minX, minZ = minX;
        int maxX = Integer.MIN_VALUE, maxY = maxX, maxZ = maxX;
        for (var p : plan.keySet()) {
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
        }
        BlockPos base = new BlockPos(minX, minY, minZ);
        var normalized = new LinkedHashMap<BlockPos, BlockState>();
        for (var entry : plan.entrySet()) {
            normalized.put(entry.getKey().subtract(base), entry.getValue());
        }
        activeImport = new ImportSession(
                Collections.unmodifiableMap(normalized),
                maxX - minX + 1,
                maxY - minY + 1,
                maxZ - minZ + 1,
                base,
                0,
                List.of(),
                ""
        );
        return true;
    }

    static boolean transformImport(int rotateDelta, boolean toggleX, boolean toggleZ, int dx, int dy, int dz, boolean reset) {
        if (!prepareTransform()) return false;
        int prevRot = activeImport.rotateSteps;
        boolean prevMX = activeImport.mirrorX;
        boolean prevMZ = activeImport.mirrorZ;
        BlockPos prevOff = activeImport.offset;
        if (reset) {
            activeImport.rotateSteps = 0;
            activeImport.mirrorX = false;
            activeImport.mirrorZ = false;
            activeImport.offset = BlockPos.ZERO;
        } else {
            activeImport.rotateSteps = Math.floorMod(activeImport.rotateSteps + rotateDelta, 4);
            if (toggleX) activeImport.mirrorX = !activeImport.mirrorX;
            if (toggleZ) activeImport.mirrorZ = !activeImport.mirrorZ;
            activeImport.offset = activeImport.offset.offset(dx, dy, dz);
        }
        if (!applyImportTransform(false)) {
            activeImport.rotateSteps = prevRot;
            activeImport.mirrorX = prevMX;
            activeImport.mirrorZ = prevMZ;
            activeImport.offset = prevOff;
            return false;
        }
        return true;
    }

    static boolean snapImportToPlayer() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !prepareTransform()) return false;
        var hit = mc.player.pick(48.0, 0.0f, false);
        BlockPos desired;
        if (hit.getType() == HitResult.Type.BLOCK && hit instanceof net.minecraft.world.phys.BlockHitResult bhr) {
            desired = bhr.getBlockPos().above();
        } else {
            desired = mc.player.blockPosition().relative(mc.player.getDirection(), 2);
        }
        int minH = mc.level.getMinBuildHeight();
        int maxH = mc.level.getMaxBuildHeight();
        if (activeImport.height <= maxH - minH) {
            desired = new BlockPos(desired.getX(), Mth.clamp(desired.getY(), minH, maxH - activeImport.height), desired.getZ());
        }
        BlockPos prevOff = activeImport.offset;
        activeImport.offset = desired.subtract(activeImport.baseAnchor);
        if (!applyImportTransform(false)) {
            activeImport.offset = prevOff;
            return false;
        }
        return true;
    }

    private static boolean applyImportTransform(boolean clearHistory) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || activeImport == null) return false;
        int w = activeImport.width;
        int h = activeImport.height;
        int l = activeImport.length;
        int rot = activeImport.rotateSteps;
        int outW = activeImport.currentWidth();
        int outL = activeImport.currentLength();
        BlockPos origin = activeImport.currentAnchor();
        if (!mc.level.isInWorldBounds(origin)
                || !mc.level.isInWorldBounds(origin.offset(outW - 1, h - 1, outL - 1))) {
            return false;
        }
        Rotation mcRot = switch (rot) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };

        stopPointer();
        plan.clear();
        items.clear();
        if (clearHistory) history.clear();
        GhostRenderer.clear();

        for (var entry : activeImport.raw.entrySet()) {
            BlockPos p = entry.getKey();
            BlockState s = entry.getValue();
            int x = p.getX();
            int y = p.getY();
            int z = p.getZ();
            if (activeImport.mirrorX) {
                x = w - 1 - x;
                s = s.mirror(Mirror.FRONT_BACK);
            }
            if (activeImport.mirrorZ) {
                z = l - 1 - z;
                s = s.mirror(Mirror.LEFT_RIGHT);
            }
            int rx, rz;
            switch (rot) {
                case 1 -> {
                    rx = l - 1 - z;
                    rz = x;
                }
                case 2 -> {
                    rx = w - 1 - x;
                    rz = l - 1 - z;
                }
                case 3 -> {
                    rx = z;
                    rz = w - 1 - x;
                }
                default -> {
                    rx = x;
                    rz = z;
                }
            }
            if (mcRot != Rotation.NONE) {
                s = s.rotate(mcRot);
            }
            putCell(origin.offset(rx, y, rz), new Cell(s, null));
        }

        first = origin;
        second = origin.offset(outW - 1, 0, outL - 1);
        layer = origin.getY();
        selecting = false;
        visible = true;
        refreshMatched();
        return true;
    }

    static Component importSummaryNotice(BlockPos at, int count, int skipped) {
        if (skipped > 0) {
            return text("imported_skipped", count, skipped, at.getX(), at.getY(), at.getZ());
        }
        return text("imported", count, at.getX(), at.getY(), at.getZ());
    }

    static ScanResult scanAreaForExport(boolean ignoreFluids) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || first == null || second == null) {
            return new ScanResult(Map.of(), 0, 0, 0, 0, 0, false, "no_area");
        }
        int minX = Math.min(first.getX(), second.getX()), maxX = Math.max(first.getX(), second.getX());
        int minZ = Math.min(first.getZ(), second.getZ()), maxZ = Math.max(first.getZ(), second.getZ());
        if (maxX - minX + 1 > 64 || maxZ - minZ + 1 > 64) {
            return new ScanResult(Map.of(), 0, 0, 0, 0, 0, false, "size");
        }
        int scanMinY = Math.max(mc.level.getMinBuildHeight(), Math.min(first.getY(), layer));
        int scanMaxY = Math.min(mc.level.getMaxBuildHeight() - 1, scanMinY + 63);
        var scanned = new LinkedHashMap<BlockPos, BlockState>();
        boolean partialUnloaded = false;
        int bMinX = Integer.MAX_VALUE, bMinY = bMinX, bMinZ = bMinX;
        int bMaxX = Integer.MIN_VALUE, bMaxY = bMaxX, bMaxZ = bMaxX;
        for (int y = scanMinY; y <= scanMaxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    var pos = new BlockPos(x, y, z);
                    if (!mc.level.isLoaded(pos)) {
                        partialUnloaded = true;
                        continue;
                    }
                    BlockState st = mc.level.getBlockState(pos);
                    if (st.isAir() || st.is(Blocks.STRUCTURE_VOID) || st.is(GeneratedMod.SCAFFOLD.get())) continue;
                    if (ignoreFluids && st.getBlock() instanceof LiquidBlock) continue;
                    scanned.put(pos, st);
                    bMinX = Math.min(bMinX, x); bMinY = Math.min(bMinY, y); bMinZ = Math.min(bMinZ, z);
                    bMaxX = Math.max(bMaxX, x); bMaxY = Math.max(bMaxY, y); bMaxZ = Math.max(bMaxZ, z);
                    if (scanned.size() > Wire.MAX_CELLS) {
                        return new ScanResult(Map.of(), 0, 0, 0, 0, 0, partialUnloaded, "size");
                    }
                }
            }
        }
        if (scanned.isEmpty()) {
            return new ScanResult(Map.of(), 0, 0, 0, 0, 0, partialUnloaded, "empty");
        }
        return new ScanResult(
                scanned,
                bMaxX - bMinX + 1,
                bMaxY - bMinY + 1,
                bMaxZ - bMinZ + 1,
                bMinY,
                bMaxY,
                partialUnloaded,
                null
        );
    }

    private static boolean inside(BlockPos p) {
        return p != null && first != null && second != null && p.getX() >= Math.min(first.getX(), second.getX()) && p.getX() <= Math.max(first.getX(), second.getX())
                && p.getZ() >= Math.min(first.getZ(), second.getZ()) && p.getZ() <= Math.max(first.getZ(), second.getZ());
    }
    static void choose(ItemStack stack) {
        var chosen = lookAtStack(stack); if (chosen != null) brush = chosen;
    }
    /** Number keys 1-9 call back a pinned material, otherwise the held block still works as brush. */
    private static void recall(int slot, Minecraft mc) {
        var pinned = Quickbar.stack(slot);
        if (!pinned.isEmpty()) { choose(pinned); return; }
        if (mc.player == null) return;
        var held = mc.player.getInventory().getItem(slot);
        if (!held.isEmpty() && held.getItem() instanceof BlockItem) choose(held);
    }
    /** Builders carry the workshop name, so the client can animate only them. */
    public static boolean isWorker(Villager villager) {
        var name = villager.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents contents && "workshop.worker".equals(contents.getKey());
    }
    private static Cell lookAtStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof BlockItem block && !block.getBlock().defaultBlockState().isAir()) return new Cell(block.getBlock().defaultBlockState(), null);
        return new Cell(null, stack.copyWithCount(1));
    }
    private static void sample(BlockPos p) {
        if (p == null) return;
        var sample = cell(p);
        if (sample != null) { brush = sample; return; }
        var level = Minecraft.getInstance().level;
        var state = level.getBlockState(p);
        if (state.isAir()) state = level.getBlockState(p.below());
        if (!state.isAir()) brush = new Cell(state, null);
    }
    private static Cell cell(BlockPos p) {
        var state = plan.get(p); if (state != null) return new Cell(state, null);
        var item = items.get(p); return item == null ? null : new Cell(null, item);
    }
    static void putCell(BlockPos pos, Cell value) {
        if (value != null && value.state() != null) plan.put(pos, value.state()); else plan.remove(pos);
        if (value != null && value.item() != null) items.put(pos, value.item()); else items.remove(pos);
        GhostRenderer.update(pos, value);
    }
    private static void edit(BlockPos p, Cell next) {
        var level = Minecraft.getInstance().level;
        if (!level.isInWorldBounds(p) || !level.isLoaded(p)) return;
        var old = cell(p);
        if (Objects.equals(old, next)) return;
        if (next != null && (old == null && plan.size() + items.size() >= Wire.MAX_CELLS || !GhostRenderer.fits(p))) return;
        history.record(p, old, next); putCell(p, next);
    }
    private static void paintTo(BlockPos p) {
        if (!inside(p) || overToolbar(Minecraft.getInstance())) { lastPaint = null; return; }
        if (p.equals(lastPaint)) return;
        var from = lastPaint == null ? p : lastPaint;
        int dx = p.getX() - from.getX(), dz = p.getZ() - from.getZ();
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0 : (float) i / steps;
            edit(from.offset(Math.round(dx * t), 0, Math.round(dz * t)), pointerButton == GLFW_MOUSE_BUTTON_LEFT ? null : strokeBrush);
        }
        lastPaint = p;
    }
    private static void fill(boolean erase, boolean column) {
        if (selecting || first == null || second == null) return;
        finishStroke();
        if (column && erase) {
            var cells = new ArrayList<BlockPos>(plan.keySet()); cells.addAll(items.keySet());
            for (var p : cells) if (inside(p)) edit(p, null);
        } else {
            Map<Long, int[]> bounds = new HashMap<>();
            if (column) {
                for (var p : plan.keySet()) extendColumn(bounds, p);
                for (var p : items.keySet()) extendColumn(bounds, p);
            }
            for (int x = Math.min(first.getX(), second.getX()); x <= Math.max(first.getX(), second.getX()); x++)
                for (int z = Math.min(first.getZ(), second.getZ()); z <= Math.max(first.getZ(), second.getZ()); z++) {
                    var range = bounds.get(BlockPos.asLong(x, 0, z));
                    int lo = range == null ? layer : range[0], hi = range == null ? layer : range[1];
                    for (int y = lo; y <= hi; y++) edit(new BlockPos(x, y, z), erase ? null : brush);
                }
        }
        if (history.commit()) activeImport = null;
    }
    private static void extendColumn(Map<Long, int[]> bounds, BlockPos pos) {
        var range = bounds.computeIfAbsent(BlockPos.asLong(pos.getX(), 0, pos.getZ()), key -> new int[]{layer, layer});
        range[0] = Math.min(range[0], pos.getY()); range[1] = Math.max(range[1], pos.getY());
    }
    private static void finishStroke() {
        if (history.commit()) activeImport = null;
        pointerButton = -1; selectStart = lastPaint = null; strokeBrush = null;
    }
    private static void stopPointer() { finishStroke(); rotating = false; }
    private static void undo(boolean redo) { finishStroke(); history.apply(redo); activeImport = null; }
    private static void openPalette(Minecraft mc) { stopPointer(); mc.setScreen(new BlockPaletteScreen()); }

    @SubscribeEvent static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (!flying && (!visible || plan.isEmpty() && items.isEmpty()))) return;
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        var view = e.getCamera().getPosition(); var stack = e.getPoseStack();
        if (flying) {
            frameCamera = view;
            inverseViewProjection.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix()).invert();
            hover = rotating || mc.screen != null || !mc.mouseHandler.isMouseGrabbed() || overToolbar(mc) ? null : target();
            if (!selecting && pointerButton != -1) paintTo(hover);
        }
        var buffers = mc.renderBuffers().bufferSource();
        stack.pushPose(); stack.translate(-view.x, -view.y, -view.z);
        if (visible) GhostRenderer.render(e, mc, stack, buffers, view);
        if (flying || (mc.screen instanceof BlueprintTransformScreen && first != null && second != null)) {
            var lines = buffers.getBuffer(RenderType.lines());
            if (flying && hover != null && (selecting || inside(hover))) LevelRenderer.renderLineBox(stack, lines, new AABB(hover).inflate(.028), 1f, .79f, .29f, .95f);
            var end = selecting ? hover : second;
            if (first != null && end != null) {
                boolean valid = Math.abs(first.getX() - end.getX()) < 64 && Math.abs(first.getZ() - end.getZ()) < 64;
                LevelRenderer.renderLineBox(stack, lines, Math.min(first.getX(), end.getX()), (selecting ? first.getY() : layer) + .015, Math.min(first.getZ(), end.getZ()),
                        Math.max(first.getX(), end.getX()) + 1, (selecting ? first.getY() : layer) + .045, Math.max(first.getZ(), end.getZ()) + 1,
                        valid ? .23f : 1f, valid ? .95f : .24f, valid ? .81f : .25f, .95f);
            }
            buffers.endBatch(RenderType.lines());
        }
        stack.popPose();
    }

    private static final String[] TOOLS = {"area", "fill", "erase", "undo", "redo", "up", "down", "palette", "visible", "done"};
    private static final String[] ICONS = {"R", "+", "−", "↶", "↷", "↑", "↓", "E", "◇", "✓"};
    private static final int TOOL_LEFT = 9, TOOL_TOP = 83, TOOL_WIDTH = 26, TOOL_STEP = 16;
    private static int rowsPerColumn(int height) { return Math.clamp((height - TOOL_TOP - 4) / TOOL_STEP, 1, TOOLS.length); }
    private static int toolAt(Minecraft mc) {
        var window = mc.getWindow();
        int x = (int) (pointerX * window.getGuiScaledWidth()) - TOOL_LEFT, y = (int) (pointerY * window.getGuiScaledHeight()) - TOOL_TOP;
        if (x < 0 || y < 0 || x % TOOL_WIDTH >= 24 || y % TOOL_STEP >= 15) return -1;
        int rows = rowsPerColumn(window.getGuiScaledHeight()), row = y / TOOL_STEP;
        int index = (x / TOOL_WIDTH) * rows + row;
        return row < rows && index < TOOLS.length ? index : -1;
    }
    private static boolean overToolbar(Minecraft mc) { return toolAt(mc) >= 0; }
    private static void toolbarClick(Minecraft mc) {
        switch (toolAt(mc)) {
            case 0 -> reselect(); case 1 -> fill(false, false); case 2 -> fill(true, false);
            case 3 -> undo(false); case 4 -> undo(true); case 5 -> changeLayer(1); case 6 -> changeLayer(-1);
            case 7 -> openPalette(mc); case 8 -> visible = !visible; case 9 -> showDone = !showDone;
        }
    }
    @SubscribeEvent static void crosshair(RenderGuiLayerEvent.Pre e) {
        if (!flying) return;
        if (VanillaGuiLayers.CROSSHAIR.equals(e.getName())) e.setCanceled(true);
        else if (VanillaGuiLayers.HOTBAR.equals(e.getName()) && Quickbar.any()) e.setCanceled(true);
    }
    @SubscribeEvent static void hud(RenderGuiEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || (!flying && (!visible || plan.isEmpty() && items.isEmpty()) && !status.active())) return;
        GuiGraphics g = e.getGuiGraphics(); int x = 9, y = 9, w = Math.min(272, g.guiWidth() - 18);
        int panelHeight = flying ? 67 : 31;
        g.fill(x, y, x + w, y + panelHeight, 0xdb101f2e); g.fill(x, y, x + 2, y + panelHeight, 0xff53d6d0);
        line(g, mc, text(flying ? "hud.air" : "hud.ground", layer), x + 9, y + 7, w - 18, 0x8bf4e0);
        line(g, mc, text(items.isEmpty() ? "hud.progress" : "hud.progress_items", matched, plan.size(), items.size()), x + 9, y + 19, w - 18, 0xe5f2ff);
        if (!flying) return;
        line(g, mc, text(selecting ? "hud.select" : "hud.edit"), x + 9, y + 32, w - 18, 0xffd898);
        line(g, mc, text("hud.camera"), x + 9, y + 44, w - 18, 0xa6c5db);
        if (!selecting) line(g, mc, text(brush.item() != null ? "brush_item" : "brush", brush.name()), x + 9, y + 56, w - 18, 0xb9e0fa);
        int hovered = rotating ? -1 : toolAt(mc), rows = rowsPerColumn(g.guiHeight());
        for (int i = 0; i < TOOLS.length; i++) {
            int top = TOOL_TOP + (i % rows) * TOOL_STEP, left = TOOL_LEFT + (i / rows) * TOOL_WIDTH;
            boolean active = (i == 0 && selecting) || (i == 8 && visible) || (i == 9 && showDone);
            g.fill(left, top, left + 24, top + 15, i == hovered ? 0xff426379 : active ? 0xee244d58 : 0xdc102032);
            g.drawCenteredString(mc.font, ICONS[i], left + 12, top + 4, active ? 0x8bf4e0 : 0xe2eff8);
        }
        if (hovered >= 0) {
            var tip = text("tool." + TOOLS[hovered]);
            int ty = TOOL_TOP + (hovered % rows) * TOOL_STEP, tx = TOOL_LEFT + ((TOOLS.length + rows - 1) / rows) * TOOL_WIDTH;
            int textWidth = Math.max(0, Math.min(mc.font.width(tip), g.guiWidth() - tx - 8));
            g.fill(tx, ty, tx + textWidth + 8, ty + 15, 0xee102032);
            line(g, mc, tip, tx + 4, ty + 4, textWidth, 0xe5f2ff);
        }
        int cx = (int) (pointerX * g.guiWidth()), cy = (int) (pointerY * g.guiHeight());
        g.fill(cx - 1, cy - 1, cx + 3, cy + 3, 0xe0132530);
        g.fill(cx, cy, cx + 2, cy + 2, rotating ? 0xffffbd61 : 0xffa1ffee);
        drawQuickbar(g, mc);
    }
    /** The nine pinned materials, right where the vanilla hotbar sits. */
    private static void drawQuickbar(GuiGraphics g, Minecraft mc) {
        if (!Quickbar.any()) return;
        int size = 20, left = (g.guiWidth() - Quickbar.SIZE * size) / 2, top = g.guiHeight() - 22;
        int selected = mc.player == null ? -1 : mc.player.getInventory().selected;
        for (int i = 0; i < Quickbar.SIZE; i++) {
            int sx = left + i * size;
            g.fill(sx, top, sx + size, top + size, 0xcc0c1826);
            g.renderOutline(sx, top, size, size, i == selected ? 0xff59e0c8 : 0xff2b4358);
            var stack = Quickbar.stack(i);
            if (!stack.isEmpty()) g.renderItem(stack, sx + 2, top + 2);
            g.drawString(mc.font, Integer.toString(i + 1), sx + 1, top - 9, i == selected ? 0xff8bf4e0 : 0xa8bccd, false);
        }
    }
    private static void line(GuiGraphics g, Minecraft mc, Component c, int x, int y, int width, int color) {
        g.drawString(mc.font, net.minecraft.locale.Language.getInstance().getVisualOrder(mc.font.substrByWidth(c, width)), x, y, color, false);
    }

    static void action(int kind, Wire.Open open, int crew, int time) {
        PacketDistributor.sendToServer(new Wire.Action(kind, open.mode(), open.origin(), open.villager(), crew, time, plan.size()));
        if (kind != Wire.START || plan.isEmpty()) return;
        var entries = new ArrayList<>(plan.entrySet());
        for (int offset = 0; offset < entries.size(); offset += Wire.BATCH) {
            int n = Math.min(Wire.BATCH, entries.size() - offset);
            long[] pos = new long[n]; int[] states = new int[n];
            for (int i = 0; i < n; i++) { var entry = entries.get(offset + i); pos[i] = entry.getKey().asLong(); states[i] = Block.getId(entry.getValue()); }
            PacketDistributor.sendToServer(new Wire.Batch(pos, states));
        }
    }
}

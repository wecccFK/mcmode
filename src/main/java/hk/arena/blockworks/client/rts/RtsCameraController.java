package hk.arena.blockworks.client.rts;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.lwjgl.glfw.GLFW;

import hk.arena.blockworks.client.ClientRegistration;

/**
 * Limited RTS planning camera. Purely client side: the player entity never moves, no packet is sent
 * and the server does not know this view exists. The camera is clamped to a radius around the entry
 * point and to the area the client already has loaded, so it never forces chunk loading.
 */
@EventBusSubscriber(modid = "blockworks", value = Dist.CLIENT)
public final class RtsCameraController {
    public static final double RADIUS = 48.0D;
    public static final double MIN_HEIGHT = 8.0D;
    public static final double MAX_HEIGHT = 64.0D;
    private static final double DEFAULT_HEIGHT = 24.0D;
    private static final float DEFAULT_PITCH = 55.0F;
    private static final double WHEEL_FACTOR = 1.15D;
    private static final double DEGREES_PER_PIXEL = 0.3D;
    private static final double BASE_SPEED = 0.25D;
    private static final double SPEED_PER_BLOCK = 0.04D;
    private static final double FAST_MULTIPLIER = 2.5D;
    private static final double VERTICAL_SPEED_PER_BLOCK = 0.05D;
    private static final double MIN_VERTICAL_SPEED = 0.5D;

    private static boolean active;
    private static Entity camera;
    private static CameraType savedType;
    private static double anchorX, anchorY, anchorZ;
    private static double camX, camY, camZ, prevX, prevY, prevZ;
    private static float yaw, pitch, prevYaw, prevPitch;
    private static double height;
    private static float savedYaw, savedPitch;
    private static int lastHurtTime;
    private static boolean rotating;
    private static boolean escPressed;
    private static double lastCursorX, lastCursorY;

    private RtsCameraController() {}

    public static boolean isActive() { return active; }
    static double cameraX() { return camX; }
    static double cameraY() { return camY; }
    static double cameraZ() { return camZ; }
    static double heightAboveAnchor() { return camY - anchorY; }
    static float pitch() { return pitch; }

    // The planning tools live in another package and need the camera pose to cast a pick ray.
    public static double publicCameraX() { return camX; }
    public static double publicCameraY() { return camY; }
    public static double publicCameraZ() { return camZ; }
    public static float publicYaw() { return yaw; }
    public static float publicPitch() { return pitch; }
    public static double publicAnchorX() { return anchorX; }
    public static double publicAnchorY() { return anchorY; }
    public static double publicAnchorZ() { return anchorZ; }
    public static double publicHeight() { return height; }

    private static void enter(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (active || player == null || mc.level == null || mc.screen != null) return;
        anchorX = player.getX(); anchorY = player.getY(); anchorZ = player.getZ();
        savedYaw = player.getYRot(); savedPitch = player.getXRot();
        height = DEFAULT_HEIGHT;
        yaw = prevYaw = (float) RtsCameraMath.normalizeYaw(savedYaw);
        pitch = prevPitch = DEFAULT_PITCH;
        camX = prevX = anchorX;
        camZ = prevZ = anchorZ;
        camY = prevY = anchorY + height;
        savedType = mc.options.getCameraType();
        // A detached third person camera would add its own offset on top of ours.
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        camera = new Display.TextDisplay(EntityType.TEXT_DISPLAY, mc.level);
        applyCamera();
        mc.setCameraEntity(camera);
        mc.mouseHandler.releaseMouse();
        lastHurtTime = player.hurtTime;
        rotating = false;
        escPressed = false;
        active = true;
    }

    private static void exit(Minecraft mc, Component reason) {
        if (!active) return;
        CameraType restore = savedType;
        clearState();
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (restore != null) mc.options.setCameraType(restore);
        mc.mouseHandler.grabMouse();
        if (reason != null && mc.player != null) mc.player.displayClientMessage(reason, false);
    }

    private static void clearState() {
        active = false; camera = null; savedType = null; rotating = false; escPressed = false;
    }

    /** Feeds the previous and the current position so the render pass can interpolate. */
    private static void applyCamera() {
        if (camera == null) return;
        double eye = camera.getEyeHeight();
        camera.setPos(prevX, prevY - eye, prevZ);
        camera.setOldPosAndRot();
        camera.setPos(camX, camY - eye, camZ);
        camera.setYRot(yaw);
        camera.setXRot(pitch);
    }

    private static boolean areaAllowed(Minecraft mc, double x, double z) {
        LocalPlayer player = mc.player;
        if (player == null) return false;
        int blocks = mc.options.renderDistance().get() * 16 - 24;
        if (blocks < 16) blocks = 16;
        return Math.abs(x - player.getX()) <= blocks && Math.abs(z - player.getZ()) <= blocks;
    }

    private static double[] cursorPos(Minecraft mc) {
        double[] x = new double[1], y = new double[1];
        GLFW.glfwGetCursorPos(mc.getWindow().getWindow(), x, y);
        return new double[] { x[0], y[0] };
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) { clearState(); return; }
        // The body stays in the world, so it can still be hurt; damage ends planning.
        if (player.hurtTime > lastHurtTime || player.isDeadOrDying()) {
            exit(mc, Component.translatable("blockworks.rts.exit_hurt"));
            return;
        }
        lastHurtTime = player.hurtTime;
        if (escPressed && mc.screen == null) { escPressed = false; exit(mc, null); return; }

        // Keep the body where it entered: no walking, no jumping, no turning. Falling still works.
        player.setDeltaMovement(0.0D, Math.min(player.getDeltaMovement().y, 0.0D), 0.0D);
        player.setYRot(savedYaw);
        player.setXRot(savedPitch);
        // A screen owns the cursor while it is open; forcing a release here would fight the GUI.
        if (mc.screen == null) mc.mouseHandler.releaseMouse();

        // Everything the renderer interpolates from is captured before this tick moves the camera.
        prevX = camX; prevY = camY; prevZ = camZ;
        prevYaw = yaw; prevPitch = pitch;

        // Middle drag rotates freely on both axes; pitch is no longer derived from the height.
        // A drag that started before a screen opened must not keep spinning the camera behind it.
        if (rotating && mc.screen != null) rotating = false;
        if (rotating) {
            double[] cursor = cursorPos(mc);
            yaw = (float) RtsCameraMath.rotate(yaw, cursor[0] - lastCursorX, DEGREES_PER_PIXEL);
            pitch = (float) RtsCameraMath.pitchByDrag(pitch, cursor[1] - lastCursorY, DEGREES_PER_PIXEL);
            lastCursorX = cursor[0];
            lastCursorY = cursor[1];
        }

        double forwardInput = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        double strafeInput = (mc.options.keyRight.isDown() ? 1 : 0) - (mc.options.keyLeft.isDown() ? 1 : 0);
        if (forwardInput != 0 || strafeInput != 0) {
            double[] direction = RtsCameraMath.pan(yaw, forwardInput, strafeInput);
            double speed = BASE_SPEED + height * SPEED_PER_BLOCK;
            if (mc.options.keySprint.isDown()) speed *= FAST_MULTIPLIER;
            double[] moved = RtsCameraMath.move(camX, camZ, direction[0] * speed, direction[1] * speed,
                anchorX, anchorZ, RADIUS, (x, z) -> areaAllowed(mc, x, z));
            camX = moved[0]; camZ = moved[1];
        }

        // Jump and sneak travel the camera straight up and down. Both are already neutralised for the
        // body by the movement input handler, so nothing else reacts to them.
        double verticalInput = (mc.options.keyJump.isDown() ? 1 : 0) - (mc.options.keyShift.isDown() ? 1 : 0);
        if (verticalInput != 0) {
            double step = Math.max(MIN_VERTICAL_SPEED, height * VERTICAL_SPEED_PER_BLOCK);
            height = RtsCameraMath.heightByStep(height, verticalInput * step, MIN_HEIGHT, MAX_HEIGHT);
        }

        camY = anchorY + height;
        applyCamera();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ClientRegistration.PLAN.consumeClick()) {
            if (active) exit(mc, null); else enter(mc);
        }
        if (active) tick(mc);
    }

    /**
     * Drains the vanilla key clicks before Minecraft acts on them. Planning must not drop items,
     * swap the offhand, change the camera type or talk to the server, and those key mappings have no
     * cancellable event of their own.
     *
     * <p>The inventory key is deliberately left alone: the creative inventory is the palette the
     * player picks building materials from, so E must keep working while planning.</p>
     */
    @SubscribeEvent
    public static void onTickPre(ClientTickEvent.Pre event) {
        if (!active) return;
        Options options = Minecraft.getInstance().options;
        options.keyDrop.consumeClick();
        options.keySwapOffhand.consumeClick();
        options.keyChat.consumeClick();
        options.keyCommand.consumeClick();
        options.keySocialInteractions.consumeClick();
        options.keyAdvancements.consumeClick();
        options.keyPlayerList.consumeClick();
        options.keyTogglePerspective.consumeClick();
        options.keySmoothCamera.consumeClick();
        options.keyAttack.consumeClick();
        options.keyUse.consumeClick();
        options.keyPickItem.consumeClick();
    }

    /**
     * Owns the view angles outright. The camera entity still carries the rotation, but relying on the
     * game's own interpolation is what made the view snap when the yaw crossed its wrap point.
     */
    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active) return;
        double t = event.getPartialTick();
        event.setYaw((float) RtsCameraMath.lerpAngle(prevYaw, yaw, t));
        event.setPitch((float) RtsCameraMath.lerpAngle(prevPitch, pitch, t));
        event.setRoll(0.0F);
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!active) return;
        height = RtsCameraMath.heightByWheel(height, event.getScrollDeltaY(), WHEEL_FACTOR,
            MIN_HEIGHT, MAX_HEIGHT);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (!active) return;
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                rotating = true;
                double[] cursor = cursorPos(Minecraft.getInstance());
                lastCursorX = cursor[0];
                lastCursorY = cursor[1];
            } else if (event.getAction() == GLFW.GLFW_RELEASE) {
                rotating = false;
            }
        }
        // Planning never attacks, uses items, breaks or places blocks. The left and right buttons
        // still reach the edit tools, which consume them as projection edits rather than world edits.
        event.setCanceled(true);
    }

    /** InputEvent.Key is not cancellable, so escape is caught here and the pause screen is dropped later. */
    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (!active || Minecraft.getInstance().screen != null) return;
        if (event.getKey() == GLFW.GLFW_KEY_ESCAPE && event.getAction() == GLFW.GLFW_PRESS) escPressed = true;
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        // Escape ends planning instead of pausing.
        if (event.getNewScreen() instanceof PauseScreen) {
            event.setCanceled(true);
            escPressed = false;
            exit(mc, null);
            return;
        }
        // The inventory screen is the material palette, and the permission screen is a planning
        // tool; both must stay usable without dropping the player out of the view.
        if (event.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
            || event.getNewScreen() instanceof hk.arena.blockworks.client.screen.PermissionScreen) {
            return;
        }
        // Nothing else may open while planning: the camera must not outlive a GUI, and a stray key
        // must not kick the player out of the view.
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (active) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!active) return;
        Input input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearState();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (active) RtsCameraOverlay.render(event.getGuiGraphics(), Minecraft.getInstance());
    }

    /**
     * The camera entity is a display, but the first person camera type still makes the game draw the
     * player's arm. Planning has no hand, so the arm is dropped.
     */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (active) event.setCanceled(true);
    }

    /** The crosshair and the hotbar belong to the body, not to the planning camera. */
    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (!active) return;
        ResourceLocation name = event.getName();
        if (VanillaGuiLayers.CROSSHAIR.equals(name)
            || VanillaGuiLayers.HOTBAR.equals(name)
            || VanillaGuiLayers.SELECTED_ITEM_NAME.equals(name)) {
            event.setCanceled(true);
        }
    }
}

package hk.arena.blockworks.client.rts;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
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
import net.neoforged.neoforge.client.event.ScreenEvent;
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
    private static final double WHEEL_STEP = 0.08D;
    private static final double DEGREES_PER_PIXEL = 0.3D;
    private static final double BASE_SPEED = 0.25D;
    private static final double SPEED_PER_BLOCK = 0.04D;
    private static final double FAST_MULTIPLIER = 2.5D;

    private static boolean active;
    private static Entity camera;
    private static CameraType savedType;
    private static double anchorX, anchorY, anchorZ;
    private static double camX, camY, camZ, prevX, prevY, prevZ;
    private static float yaw, pitch;
    private static double zoom;
    private static float savedYaw, savedPitch;
    private static int lastHurtTime;
    private static boolean rotating;
    private static boolean escPressed;
    private static double lastCursorX;

    private RtsCameraController() {}

    public static boolean isActive() { return active; }
    static double cameraX() { return camX; }
    static double cameraY() { return camY; }
    static double cameraZ() { return camZ; }
    static double heightAboveAnchor() { return camY - anchorY; }

    private static void enter(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (active || player == null || mc.level == null || mc.screen != null) return;
        anchorX = player.getX(); anchorY = player.getY(); anchorZ = player.getZ();
        savedYaw = player.getYRot(); savedPitch = player.getXRot();
        zoom = 0.0D;
        yaw = (float) RtsCameraMath.normalizeYaw(savedYaw);
        pitch = (float) RtsCameraMath.pitchForZoom(zoom);
        camX = prevX = anchorX;
        camZ = prevZ = anchorZ;
        camY = prevY = anchorY + RtsCameraMath.heightForZoom(zoom, MIN_HEIGHT, MAX_HEIGHT);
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

    private static double cursorX(Minecraft mc) {
        double[] x = new double[1], y = new double[1];
        GLFW.glfwGetCursorPos(mc.getWindow().getWindow(), x, y);
        return x[0];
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
        mc.mouseHandler.releaseMouse();

        if (rotating) {
            double current = cursorX(mc);
            yaw = (float) RtsCameraMath.rotate(yaw, current - lastCursorX, DEGREES_PER_PIXEL);
            lastCursorX = current;
        }

        prevX = camX; prevY = camY; prevZ = camZ;
        double forwardInput = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        double strafeInput = (mc.options.keyRight.isDown() ? 1 : 0) - (mc.options.keyLeft.isDown() ? 1 : 0);
        if (forwardInput != 0 || strafeInput != 0) {
            double[] direction = RtsCameraMath.pan(yaw, forwardInput, strafeInput);
            double speed = BASE_SPEED + heightAboveAnchor() * SPEED_PER_BLOCK;
            if (mc.options.keySprint.isDown()) speed *= FAST_MULTIPLIER;
            double[] moved = RtsCameraMath.move(camX, camZ, direction[0] * speed, direction[1] * speed,
                anchorX, anchorZ, RADIUS, (x, z) -> areaAllowed(mc, x, z));
            camX = moved[0]; camZ = moved[1];
        }
        camY = anchorY + RtsCameraMath.heightForZoom(zoom, MIN_HEIGHT, MAX_HEIGHT);
        pitch = (float) RtsCameraMath.pitchForZoom(zoom);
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

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!active) return;
        zoom = RtsCameraMath.zoomByWheel(zoom, event.getScrollDeltaY(), WHEEL_STEP);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (!active) return;
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                rotating = true;
                lastCursorX = cursorX(Minecraft.getInstance());
            } else if (event.getAction() == GLFW.GLFW_RELEASE) {
                rotating = false;
            }
        }
        // Planning never attacks, uses items, breaks or places blocks.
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
        if (escPressed && event.getNewScreen() instanceof PauseScreen) {
            event.setCanceled(true);
            exit(mc, null);
            return;
        }
        // Any other screen ends planning; the camera must not outlive a GUI.
        exit(mc, null);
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
}

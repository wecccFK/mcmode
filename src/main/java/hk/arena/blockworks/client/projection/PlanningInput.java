package hk.arena.blockworks.client.projection;

import hk.arena.blockworks.Blockworks;
import hk.arena.blockworks.client.rts.RtsCameraController;
import hk.arena.blockworks.client.screen.PermissionScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Wires the planning view's mouse and keyboard into the edit tools.
 *
 * <p>Left drag draws, right drag erases, R rotates the block under the cursor, and the number keys
 * pick a material from the hotbar. Escape still belongs to the camera controller.</p>
 */
@EventBusSubscriber(modid = Blockworks.ID, value = Dist.CLIENT)
public final class PlanningInput {

    private PlanningInput() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!RtsCameraController.isActive()) return;
        PlanningSession.tick(mc);
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!RtsCameraController.isActive() || mc.screen != null) return;
        int button = event.getButton();
        boolean press = event.getAction() == GLFW.GLFW_PRESS;
        boolean release = event.getAction() == GLFW.GLFW_RELEASE;
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;

        if (press) {
            // The right button always erases; the left button follows the selected tool.
            PlanningSession.Tool previous = PlanningSession.tool();
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) PlanningSession.setTool(PlanningSession.Tool.ERASE);
            PlanningSession.beginDrag(mc);
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) PlanningSession.setTool(previous);
        } else if (release) {
            PlanningSession.endDrag(mc);
        }
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (!RtsCameraController.isActive() || mc.screen != null) return;
        if (event.getAction() != GLFW.GLFW_PRESS) return;

        int key = event.getKey();
        // 1..9 pick a material from the hotbar, the way a palette works.
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            selectHotbar(mc, key - GLFW.GLFW_KEY_1);
            return;
        }
        switch (key) {
            case GLFW.GLFW_KEY_R -> PlanningSession.rotateAt(mc, mc.player != null && mc.player.isShiftKeyDown() ? -1 : 1);
            case GLFW.GLFW_KEY_T -> PlanningSession.cycleTool();
            case GLFW.GLFW_KEY_B -> PlanningSession.pickFromHand(mc);
            case GLFW.GLFW_KEY_C -> PlanningSession.createAt(mc);
            case GLFW.GLFW_KEY_M -> {
                if (PlanningSession.projectionId() != null) {
                    mc.setScreen(new PermissionScreen(PlanningSession.projectionId()));
                }
            }
            default -> { }
        }
    }

    /** Takes the brush from a hotbar slot, so the palette is the player's own inventory. */
    private static void selectHotbar(Minecraft mc, int slot) {
        if (mc.player == null) return;
        mc.player.getInventory().selected = slot;
        PlanningSession.pickFromHand(mc);
    }
}

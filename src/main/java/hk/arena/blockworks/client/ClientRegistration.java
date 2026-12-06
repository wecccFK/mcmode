package hk.arena.blockworks.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="blockworks", value=Dist.CLIENT, bus=EventBusSubscriber.Bus.MOD)
public final class ClientRegistration {
    public static final KeyMapping OPEN = new KeyMapping("key.blockworks.open", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_N, "key.categories.blockworks");
    public static final KeyMapping PLAN = new KeyMapping("key.blockworks.plan", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_G, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_ANCHOR = new KeyMapping("key.blockworks.projection_anchor",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_CLEAR = new KeyMapping("key.blockworks.projection_clear",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_RELOAD = new KeyMapping("key.blockworks.projection_reload",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_LAYER_UP = new KeyMapping("key.blockworks.projection_layer_up",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_LAYER_DOWN = new KeyMapping("key.blockworks.projection_layer_down",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_ALL_LAYERS = new KeyMapping("key.blockworks.projection_all_layers",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_SHOW_FINISHED = new KeyMapping("key.blockworks.projection_show_finished",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.blockworks");
    public static final KeyMapping PROJECTION_NEXT_INCOMPLETE = new KeyMapping("key.blockworks.projection_next_incomplete",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.blockworks");

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
        event.register(PLAN);
        event.register(PROJECTION_ANCHOR);
        event.register(PROJECTION_CLEAR);
        event.register(PROJECTION_RELOAD);
        event.register(PROJECTION_LAYER_UP);
        event.register(PROJECTION_LAYER_DOWN);
        event.register(PROJECTION_ALL_LAYERS);
        event.register(PROJECTION_SHOW_FINISHED);
        event.register(PROJECTION_NEXT_INCOMPLETE);
    }
}

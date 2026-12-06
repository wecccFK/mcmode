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
    public static final KeyMapping PLAN_UP = new KeyMapping("key.blockworks.plan_up", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_E, "key.categories.blockworks");
    public static final KeyMapping PLAN_DOWN = new KeyMapping("key.blockworks.plan_down", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_Q, "key.categories.blockworks");
    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN); event.register(PLAN); event.register(PLAN_UP); event.register(PLAN_DOWN);
    }
}

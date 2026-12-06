package hk.arena.blockworks.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="blockworks", value=Dist.CLIENT)
public final class ClientEvents {
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ClientRegistration.OPEN.consumeClick()) {
            if (mc.player != null && mc.screen == null) mc.setScreen(new BureauScreen());
        }
    }
}

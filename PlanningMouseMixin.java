package cn.blockforge.generated.rtsrtsg326464161.mixin;

import cn.blockforge.generated.rtsrtsg326464161.WorkshopClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class PlanningMouseMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;
    @Shadow public abstract boolean isMouseGrabbed();

    // Consume motion before the next button event so a quick release uses the real endpoint.
    @Inject(method="onMove", at=@At("TAIL"))
    private void workshop$move(long window, double x, double y, CallbackInfo ci) {
        if (isMouseGrabbed() && WorkshopClient.movePointer(accumulatedDX, accumulatedDY)) accumulatedDX = accumulatedDY = 0;
    }

    @Inject(method="turnPlayer", at=@At("HEAD"), cancellable=true)
    private void workshop$pointer(double elapsed, CallbackInfo ci) {
        if (WorkshopClient.movePointer(accumulatedDX, accumulatedDY)) {
            accumulatedDX = accumulatedDY = 0;
            ci.cancel();
        }
    }
}

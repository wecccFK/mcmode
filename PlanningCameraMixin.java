package cn.blockforge.generated.rtsrtsg326464161.mixin;

import cn.blockforge.generated.rtsrtsg326464161.WorkshopClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class PlanningCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow private boolean detached;

    @Inject(method="setup", at=@At("TAIL"))
    private void workshop$planCamera(BlockGetter level, Entity entity, boolean thirdPerson, boolean reverse, float partial, CallbackInfo ci) {
        var position=WorkshopClient.camera(partial);
        if (position==null) return;
        detached=true;
        setPosition(position);
        setRotation(WorkshopClient.yaw(),WorkshopClient.pitch());
    }
}

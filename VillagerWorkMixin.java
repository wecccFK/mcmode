package cn.blockforge.generated.rtsrtsg326464161.mixin;

import cn.blockforge.generated.rtsrtsg326464161.WorkshopClient;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives workshop builders a hammering motion: while a builder is in arm's reach of the block it is
 * placing, the server makes it swing its arm every few ticks. Vanilla villagers do not animate their
 * arms, so the crossed-arm part is rocked here for builders only.
 */
@Mixin(VillagerModel.class)
abstract class VillagerWorkMixin {
    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void workshop$workAnimation(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof Villager villager) || !WorkshopClient.isWorker(villager)) return;
        float swing = villager.attackAnim;
        if (swing <= 0.001f) return;
        ModelPart root = ((VillagerModel) (Object) this).root();
        float hit = Mth.sin(swing * (float) Math.PI);
        ModelPart arms = root.getChild("arms");
        arms.xRot = -0.75f - 0.9f * hit;
        arms.y = 3.0f - 0.5f * hit;
        arms.zRot = -0.3f * hit;
        ModelPart body = root.getChild("body");
        body.xRot = 0.15f * hit;
    }
}

package hk.arena.bouncyboots;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(BouncyBoots.MOD_ID)
public final class BouncyBoots {
    public static final String MOD_ID = "bouncyboots";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<ArmorItem> BOUNCY_BOOTS = ITEMS.register("bouncy_boots",
        () -> new ArmorItem(ArmorMaterials.DIAMOND, ArmorItem.Type.BOOTS,
            new Item.Properties().durability(ArmorItem.Type.BOOTS.getDurability(33))));

    public BouncyBoots(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(BouncyBoots::addCreative);
        NeoForge.EVENT_BUS.addListener(BouncyBoots::onJump);
        NeoForge.EVENT_BUS.addListener(BouncyBoots::onFall);
    }

    private static boolean isWearingBoots(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.FEET).is(BOUNCY_BOOTS.get());
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) event.accept(BOUNCY_BOOTS);
    }

    private static void onJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (!isWearingBoots(entity)) return;
        Vec3 motion = entity.getDeltaMovement();
        // Runs on both logical sides for responsive client prediction.
        // Adds to vanilla jump velocity, preserving potion and sprint effects.
        entity.setDeltaMovement(motion.x, motion.y + 0.35D, motion.z);
    }

    private static void onFall(LivingFallEvent event) {
        if (isWearingBoots(event.getEntity())) event.setCanceled(true);
    }
}

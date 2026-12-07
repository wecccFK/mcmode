package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(GeneratedMod.MOD_ID)
public final class GeneratedMod {
    public static final String MOD_ID = "rts_rts_g_32_64_64_16_1";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    public static final DeferredBlock<Block> STATION = BLOCKS.register(
            "workstation",
            () -> new Block(BlockBehaviour.Properties.of().strength(2f).sound(SoundType.WOOD))
    );
    public static final DeferredItem<BlockItem> STATION_ITEM = ITEMS.registerSimpleBlockItem("workstation", STATION);

    /** Temporary platform builders raise when a block is out of arm's reach. Removed again once the crew moves on. */
    public static final DeferredBlock<Block> SCAFFOLD = BLOCKS.register(
            "scaffold",
            () -> new Block(BlockBehaviour.Properties.of().strength(1.2f).sound(SoundType.WOOD).noOcclusion())
    );
    public static final DeferredItem<BlockItem> SCAFFOLD_ITEM = ITEMS.registerSimpleBlockItem("scaffold", SCAFFOLD);

    public static final DeferredItem<Item> PLANNER = ITEMS.register(
            "architect_plan",
            () -> new Item(new Item.Properties().stacksTo(1))
    );
    public static final String WORKER_TAG = MOD_ID + ".worker";

    public GeneratedMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(Wire::register);
        modBus.addListener(GeneratedMod::tab);

        var bus = NeoForge.EVENT_BUS;
        bus.addListener(GeneratedMod::welcome);
        bus.addListener(GeneratedMod::loot);
        bus.addListener(GeneratedMod::villager);
        bus.addListener(GeneratedMod::station);
        bus.addListener(BuildOffice::tick);
        bus.addListener(BuildOffice::workerLoaded);
        bus.addListener(BuildOffice::resetUploads);
        bus.addListener(BuildOffice::commands);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("workshop." + key, args);
    }

    private static void tab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            e.accept(PLANNER.get());
            e.accept(STATION_ITEM.get());
            e.accept(SCAFFOLD_ITEM.get());
        }
    }

    private static void welcome(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        var persisted = player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(MOD_ID + ".welcome")) return;
        var book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(
                DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(
                        Filterable.passThrough("创世工坊入门"),
                        "创世工坊",
                        0,
                        java.util.stream.IntStream.rangeClosed(1, 5)
                                .mapToObj(i -> Filterable.<Component>passThrough(text("book." + i)))
                                .toList(),
                        true
                )
        );
        player.getInventory().placeItemBackInInventory(book);
        player.getInventory().placeItemBackInInventory(new ItemStack(PLANNER.get()));
        persisted.putBoolean(MOD_ID + ".welcome", true);
        player.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void loot(LootTableLoadEvent e) {
        var id = e.getName();
        if (!id.getNamespace().equals("minecraft") || !id.getPath().startsWith("chests/village/") || !id.getPath().endsWith("_house")) {
            return;
        }
        e.getTable().addPool(
                LootPool.lootPool()
                        .name(MOD_ID + "_station")
                        .add(LootItem.lootTableItem(STATION_ITEM.get()))
                        .when(LootItemRandomChanceCondition.randomChance(0.28f))
                        .build()
        );
    }

    private static void villager(PlayerInteractEvent.EntityInteract e) {
        if (!e.getItemStack().is(PLANNER.get()) || !(e.getTarget() instanceof Villager v) || v.getTags().contains(WORKER_TAG)) {
            return;
        }
        if (e.getEntity() instanceof ServerPlayer p) {
            PacketDistributor.sendToPlayer(p, new Wire.Open(2, v.blockPosition(), v.getId()));
        }
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
    }

    private static void station(PlayerInteractEvent.RightClickBlock e) {
        if (!e.getItemStack().is(PLANNER.get()) || !e.getLevel().getBlockState(e.getPos()).is(STATION.get())) {
            return;
        }
        if (e.getEntity() instanceof ServerPlayer p) {
            PacketDistributor.sendToPlayer(p, new Wire.Open(1, e.getPos(), 0));
        }
        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
    }
}

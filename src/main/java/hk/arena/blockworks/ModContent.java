package hk.arena.blockworks;

import hk.arena.blockworks.project.NoticeBoardBlock;
import hk.arena.blockworks.project.NoticeBoardBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every registry object of the mod, in one place. */
public final class ModContent {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Blockworks.ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Blockworks.ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Blockworks.ID);

    public static final DeferredBlock<NoticeBoardBlock> NOTICE_BOARD = BLOCKS.registerBlock("notice_board",
        NoticeBoardBlock::new,
        BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD));

    public static final DeferredItem<BlockItem> NOTICE_BOARD_ITEM = ITEMS.registerSimpleBlockItem(NOTICE_BOARD);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NoticeBoardBlockEntity>> NOTICE_BOARD_ENTITY =
        BLOCK_ENTITIES.register("notice_board",
            () -> BlockEntityType.Builder.of(NoticeBoardBlockEntity::new, NOTICE_BOARD.get()).build(null));

    private ModContent() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(ModContent::onCreativeTab);
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (CreativeModeTabs.FUNCTIONAL_BLOCKS.equals(event.getTabKey())) {
            event.accept(NOTICE_BOARD_ITEM.get());
        }
    }
}

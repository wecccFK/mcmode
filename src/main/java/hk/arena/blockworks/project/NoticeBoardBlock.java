package hk.arena.blockworks.project;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The notice board: the anchor of a construction project. It carries no behaviour of its own beyond
 * owning a block entity; claiming and releasing are decided by {@link ProjectBinding} on the server.
 */
public class NoticeBoardBlock extends Block implements EntityBlock {
    public NoticeBoardBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NoticeBoardBlockEntity(pos, state);
    }
}

package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

final class WorkstationBlock extends Block implements EntityBlock {
    WorkstationBlock(Properties properties) {
        super(properties);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WorkstationBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        if (!(level.getBlockEntity(pos) instanceof WorkstationBlockEntity be)) return;
        var customName = stack.get(DataComponents.CUSTOM_NAME);
        if (customName != null && !customName.getString().isBlank()) {
            be.setWorkshopName(customName.getString());
            return;
        }
        if (placer instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new Wire.OpenNaming(pos, be.getWorkshopName()));
        }
    }
}

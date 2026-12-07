package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class WorkstationBlockEntity extends BlockEntity implements Nameable {
    private String workshopName = "";
    @Nullable
    private BlockPos linkedTickerPos;
    @Nullable
    private UUID linkedFreqId;
    private String linkedTickerLabel = "";

    public WorkstationBlockEntity(BlockPos pos, BlockState state) {
        super(GeneratedMod.WORKSTATION_BE.get(), pos, state);
    }

    public String getWorkshopName() {
        return workshopName;
    }

    public String effectiveAddress() {
        return workshopName.isBlank()
                ? "工坊-" + worldPosition.getX() + "," + worldPosition.getY() + "," + worldPosition.getZ()
                : workshopName;
    }

    public void setWorkshopName(String name) {
        this.workshopName = name == null ? "" : name.trim();
        setChanged();
    }

    @Nullable
    public BlockPos getLinkedTickerPos() {
        return linkedTickerPos;
    }

    @Nullable
    public UUID getLinkedFreqId() {
        return linkedFreqId;
    }

    public String getLinkedTickerLabel() {
        return linkedTickerLabel;
    }

    public void linkWarehouse(BlockPos tickerPos, UUID freqId, String label) {
        this.linkedTickerPos = tickerPos.immutable();
        this.linkedFreqId = freqId;
        this.linkedTickerLabel = label == null ? "" : label;
        setChanged();
    }

    public void clearWarehouseLink() {
        this.linkedTickerPos = null;
        this.linkedFreqId = null;
        this.linkedTickerLabel = "";
        setChanged();
    }

    @Override
    public Component getName() {
        return workshopName.isBlank() ? GeneratedMod.STATION.get().getName() : Component.literal(workshopName);
    }

    @Override
    @Nullable
    public Component getCustomName() {
        return workshopName.isBlank() ? null : Component.literal(workshopName);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!workshopName.isBlank()) tag.putString("WorkshopName", workshopName);
        if (linkedTickerPos != null) tag.putLong("LinkedTickerPos", linkedTickerPos.asLong());
        if (linkedFreqId != null) tag.putUUID("LinkedFreqId", linkedFreqId);
        if (!linkedTickerLabel.isBlank()) tag.putString("LinkedTickerLabel", linkedTickerLabel);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        workshopName = tag.contains("WorkshopName", Tag.TAG_STRING) ? tag.getString("WorkshopName") : "";
        linkedTickerPos = tag.contains("LinkedTickerPos", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("LinkedTickerPos")) : null;
        linkedFreqId = tag.hasUUID("LinkedFreqId") ? tag.getUUID("LinkedFreqId") : null;
        linkedTickerLabel = tag.contains("LinkedTickerLabel", Tag.TAG_STRING) ? tag.getString("LinkedTickerLabel") : "";
    }
}

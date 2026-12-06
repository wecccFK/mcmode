package hk.arena.blockworks.project;

import java.util.UUID;

import hk.arena.blockworks.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server side state of a notice board: who owns the project, which project it is and when it was
 * claimed. Every rule lives in {@link ProjectBinding}; this class only stores and persists.
 */
public class NoticeBoardBlockEntity extends BlockEntity {
    private static final String TAG_OWNER = "Owner";
    private static final String TAG_PROJECT_ID = "ProjectId";
    private static final String TAG_NAME = "Name";
    private static final String TAG_BOUND_AT = "BoundAt";
    private static final String TAG_RELEASE_ARMED_AT = "ReleaseArmedAt";

    private UUID owner;
    private String projectId = "";
    private String name = "";
    private long boundAt;
    private long releaseArmedAt = -1L;

    public NoticeBoardBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.NOTICE_BOARD_ENTITY.get(), pos, state);
    }

    public boolean isBound() { return owner != null && ProjectBinding.isValidProjectId(projectId); }
    public UUID getOwner() { return owner; }
    public String getProjectId() { return projectId; }
    public String getName() { return name; }
    public long getBoundAt() { return boundAt; }
    public long getReleaseArmedAt() { return releaseArmedAt; }

    public void bind(UUID owner, String projectId, String name, long gameTime) {
        this.owner = owner;
        this.projectId = projectId;
        this.name = ProjectBinding.sanitizeName(name);
        this.boundAt = gameTime;
        this.releaseArmedAt = -1L;
        setChanged();
    }

    public void release() {
        this.owner = null;
        this.projectId = "";
        this.name = "";
        this.boundAt = 0L;
        this.releaseArmedAt = -1L;
        setChanged();
    }

    public void armRelease(long gameTime) {
        this.releaseArmedAt = gameTime;
        setChanged();
    }

    public void clearArmedRelease() {
        if (this.releaseArmedAt == -1L) return;
        this.releaseArmedAt = -1L;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID(TAG_OWNER, owner);
            tag.putString(TAG_PROJECT_ID, projectId);
            tag.putString(TAG_NAME, name);
            tag.putLong(TAG_BOUND_AT, boundAt);
        }
        if (releaseArmedAt >= 0L) tag.putLong(TAG_RELEASE_ARMED_AT, releaseArmedAt);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        projectId = tag.getString(TAG_PROJECT_ID);
        name = tag.getString(TAG_NAME);
        boundAt = tag.getLong(TAG_BOUND_AT);
        releaseArmedAt = tag.contains(TAG_RELEASE_ARMED_AT) ? tag.getLong(TAG_RELEASE_ARMED_AT) : -1L;
    }
}

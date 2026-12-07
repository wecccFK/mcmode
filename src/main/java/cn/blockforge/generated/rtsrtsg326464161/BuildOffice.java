package cn.blockforge.generated.rtsrtsg326464161;

import com.mojang.brigadier.Command;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

final class BuildOffice extends SavedData {
    private static final SavedData.Factory<BuildOffice> FACTORY = new SavedData.Factory<>(BuildOffice::new, BuildOffice::load, null);
    private static final Map<ServerPlayer, Upload> UPLOADS = new WeakHashMap<>();
    private static final List<BlockPos> SUPPLY_OFFSETS = new ArrayList<>();
    static {
        for (var pos : BlockPos.betweenClosed(new BlockPos(-8, -8, -8), new BlockPos(8, 8, 8))) {
            if (pos.distSqr(BlockPos.ZERO) <= 64) SUPPLY_OFFSETS.add(pos.immutable());
        }
        SUPPLY_OFFSETS.sort(Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
    }

    private static final double REACH = 4.4;
    private static final double WALK = 0.215;
    private static final double CLIMB = 0.15;
    private static final double FALL = 0.45;
    private static final int MAX_TOWER = 40;
    private static final int MAX_BRIDGE = 14;
    private static final int MAX_SCAFFOLD = 192;
    private static final int SKIP_TICKS = 60;
    private static final int MAX_PATH_VISITED = 1600;
    private static final int BACKPACK_SLOTS = 3;
    private static final int[][] STEPS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private final Map<UUID, Job> jobs = new HashMap<>();

    private static BuildOffice get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, GeneratedMod.MOD_ID + "_office");
    }

    private record Cell(BlockPos pos, BlockState state) {}
    private record Upload(ServerLevel level, Wire.Action action, LinkedHashMap<BlockPos, BlockState> cells, long opened) {}
    private record Source(BlockPos pos, Direction side, int slot, IItemHandler handler) {}
    private record Step(BlockPos pos, double score) {}
    private record Outcome(String reason, boolean placed) {
        static final Outcome PLACED = new Outcome(null, true), READY = new Outcome(null, false);
    }

    private static final class Job {
        final BlockPos origin;
        final int mode;
        UUID contractor;
        int crew, time, total, done, escrow;
        final List<Cell> cells = new ArrayList<>();
        final Set<Long> pendingPositions = new HashSet<>();
        final Map<Item, Long> missingUntil = new IdentityHashMap<>();
        final Map<Long, Long> skipUntil = new HashMap<>();
        final Map<Item, Source> supplyCache = new HashMap<>();
        final List<Worker> workers = new ArrayList<>();
        final Set<BlockPos> scaffolds = new LinkedHashSet<>();
        final Map<BlockPos, BlockState> scaffoldOriginals = new HashMap<>();
        long supplyTick = -1;
        long lastWarehouseOrderTick = -1000;
        String reason = "working";
        boolean hasSavedState;
        String savedNameJson;
        boolean savedNameVisible, savedNoAi, savedGravity;

        Job(BlockPos origin, int mode, int crew, int time) {
            this.origin = origin;
            this.mode = mode;
            this.crew = crew;
            this.time = time;
        }

        void addCell(Cell cell) {
            cells.add(cell);
            pendingPositions.add(cell.pos().asLong());
        }

        void removeCell(Cell cell) {
            cells.remove(cell);
            pendingPositions.remove(cell.pos().asLong());
        }
    }

    /** One builder: owns a 3-slot material backpack and commutes between the workshop chests and the build site. */
    private static final class Worker {
        final Villager villager;
        final boolean temporary;
        final ItemStack[] backpack = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        boolean restocking;
        Cell target;
        BlockPos standing;
        BlockPos towerBase;
        final List<BlockPos> bridgeSteps = new ArrayList<>();
        int workTicks, scaffoldTicks, restockTicks, stall;
        final List<BlockPos> path = new ArrayList<>();
        int pathIndex;
        long nextPath;
        boolean taken;
        Component savedName;
        boolean savedNameVisible, savedNoAi, savedGravity;

        Worker(Villager villager, boolean temporary) {
            this.villager = villager;
            this.temporary = temporary;
        }

        boolean hasItem(Item item) {
            for (var stack : backpack) {
                if (!stack.isEmpty() && stack.is(item)) return true;
            }
            return false;
        }

        boolean consumeOne(Item item) {
            for (int i = 0; i < BACKPACK_SLOTS; i++) {
                if (!backpack[i].isEmpty() && backpack[i].is(item)) {
                    backpack[i].shrink(1);
                    if (backpack[i].isEmpty()) backpack[i] = ItemStack.EMPTY;
                    return true;
                }
            }
            return false;
        }

        int insert(ItemStack stack) {
            if (stack.isEmpty()) return 0;
            int remaining = stack.getCount();
            int max = stack.getMaxStackSize();
            for (int i = 0; i < BACKPACK_SLOTS && remaining > 0; i++) {
                if (!backpack[i].isEmpty() && ItemStack.isSameItemSameComponents(backpack[i], stack) && backpack[i].getCount() < max) {
                    int add = Math.min(remaining, max - backpack[i].getCount());
                    backpack[i].grow(add);
                    remaining -= add;
                }
            }
            for (int i = 0; i < BACKPACK_SLOTS && remaining > 0; i++) {
                if (backpack[i].isEmpty()) {
                    int add = Math.min(remaining, max);
                    backpack[i] = stack.copyWithCount(add);
                    remaining -= add;
                }
            }
            return remaining;
        }

        int countOf(Item item) {
            int total = 0;
            for (var s : backpack) {
                if (!s.isEmpty() && s.is(item)) total += s.getCount();
            }
            return total;
        }

        boolean hasEmptyOrPartialSlot() {
            for (var s : backpack) {
                if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return true;
            }
            return false;
        }
    }

    static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(
                Commands.literal("workshop")
                        .then(Commands.literal("checklist").executes(ctx -> {
                            if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) return 0;
                            for (var lvl : ctx.getSource().getServer().getAllLevels()) {
                                var office = get(lvl);
                                var job = office.jobs.get(player.getUUID());
                                if (job != null && !job.cells.isEmpty()) {
                                    List<BlockState> remaining = new ArrayList<>(job.cells.size());
                                    for (var cell : job.cells) remaining.add(cell.state());
                                    MaterialChecklist.giveChecklist(player, remaining, job.cells.size(), job.escrow);
                                    return Command.SINGLE_SUCCESS;
                                }
                            }
                            player.displayClientMessage(GeneratedMod.text("status.idle"), false);
                            return 0;
                        }))
                        .then(Commands.literal("guide").executes(ctx -> {
                            if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
                                PacketDistributor.sendToPlayer(player, new Wire.OpenTutorial());
                                return Command.SINGLE_SUCCESS;
                            }
                            return 0;
                        }))
        );
    }

    static void renameStation(ServerPlayer p, Wire.Rename msg) {
        var level = p.serverLevel();
        if (!level.isLoaded(msg.pos()) || !level.mayInteract(p, msg.pos())) return;
        if (level.getBlockEntity(msg.pos()) instanceof WorkstationBlockEntity be) {
            be.setWorkshopName(msg.name());
            p.displayClientMessage(GeneratedMod.text("named", be.effectiveAddress()), true);
        }
    }

    static void selectWarehouse(ServerPlayer p, Wire.SelectWarehouse msg) {
        var level = p.serverLevel();
        if (!level.isLoaded(msg.stationPos()) || !level.mayInteract(p, msg.stationPos())) return;
        if (!(level.getBlockEntity(msg.stationPos()) instanceof WorkstationBlockEntity be)) return;
        if (msg.clear()) {
            be.clearWarehouseLink();
            PacketDistributor.sendToPlayer(p, GeneratedMod.buildOpenPayload(level, msg.stationPos()));
            return;
        }
        if (!ModList.get().isLoaded("create")) return;
        try {
            var candidate = CreateLogisticsBridge.inspectBlock(level, msg.tickerPos());
            if (candidate != null) {
                be.linkWarehouse(candidate.pos(), candidate.freqId(), candidate.label());
                PacketDistributor.sendToPlayer(p, GeneratedMod.buildOpenPayload(level, msg.stationPos()));
            }
        } catch (Throwable ignored) { }
    }

    static void action(ServerPlayer p, Wire.Action msg) {
        var level = p.serverLevel();
        var office = get(level);
        var job = office.jobs.get(p.getUUID());
        switch (msg.kind()) {
            case Wire.STATUS -> respond(p, job, "idle");
            case Wire.SETTINGS -> {
                if (job != null && settings(msg)) {
                    job.crew = msg.crew();
                    job.time = msg.timeMultiplier();
                    office.setDirty();
                }
                respond(p, job, "idle");
            }
            case Wire.CANCEL -> {
                UPLOADS.remove(p);
                if (job != null) {
                    office.finish(level, p, p.getUUID(), job, "cancelled");
                    return;
                }
                for (var otherLevel : p.getServer().getAllLevels()) {
                    var otherOffice = get(otherLevel);
                    var otherJob = otherOffice.jobs.get(p.getUUID());
                    if (otherJob != null) {
                        otherOffice.finish(otherLevel, p, p.getUUID(), otherJob, "cancelled");
                        return;
                    }
                }
                respond(p, null, "idle");
            }
            case Wire.START -> {
                var current = UPLOADS.get(p);
                if (current != null && level.getGameTime() - current.opened < 200) return;
                if (job != null) {
                    respond(p, job, "working");
                    return;
                }
                if (!p.isAlive() || p.isSpectator() || !hasPlanner(p) || !settings(msg)
                        || msg.total() < 1 || msg.total() > Wire.MAX_CELLS || !validSource(p, msg)) {
                    respond(p, null, "invalid_source");
                    return;
                }
                UPLOADS.put(p, new Upload(level, msg, new LinkedHashMap<>(), level.getGameTime()));
            }
            default -> { }
        }
    }

    private static boolean hasPlanner(ServerPlayer p) {
        return p.getMainHandItem().is(GeneratedMod.PLANNER.get()) || p.getOffhandItem().is(GeneratedMod.PLANNER.get());
    }

    private static boolean settings(Wire.Action msg) {
        return msg.crew() >= 1 && msg.crew() <= 8
                && (msg.timeMultiplier() == 1 || msg.timeMultiplier() == 2 || msg.timeMultiplier() == 4);
    }

    private static BlockPos source(ServerLevel level, Wire.Action msg) {
        if (msg.mode() == 1) return msg.origin();
        if (msg.mode() == 2 && level.getEntity(msg.villager()) instanceof Villager v
                && v.isAlive() && !v.getTags().contains(GeneratedMod.WORKER_TAG)) {
            return v.blockPosition();
        }
        return null;
    }

    private static boolean validSource(ServerPlayer p, Wire.Action msg) {
        var level = p.serverLevel();
        var origin = source(level, msg);
        return origin != null
                && origin.distToCenterSqr(p.getX(), p.getY(), p.getZ()) <= 64
                && level.isLoaded(origin)
                && level.mayInteract(p, origin)
                && (msg.mode() == 2 || level.getBlockState(origin).is(GeneratedMod.STATION.get()));
    }

    static void batch(ServerPlayer p, Wire.Batch msg) {
        var upload = UPLOADS.get(p);
        if (upload == null) return;
        var level = p.serverLevel();
        var req = upload.action;
        if (level != upload.level || level.getGameTime() - upload.opened >= 200
                || upload.cells.size() + msg.positions().length > req.total()) {
            UPLOADS.remove(p);
            respond(p, null, "invalid_plan");
            return;
        }
        for (int i = 0; i < msg.positions().length; i++) {
            var pos = BlockPos.of(msg.positions()[i]);
            int stateId = msg.states()[i];
            if (stateId <= 0 || stateId >= Block.BLOCK_STATE_REGISTRY.size()
                    || !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || Math.abs(pos.getX() - req.origin().getX()) > 96
                    || Math.abs(pos.getY() - req.origin().getY()) > 96
                    || Math.abs(pos.getZ() - req.origin().getZ()) > 96
                    || upload.cells.putIfAbsent(pos, Block.stateById(stateId)) != null) {
                UPLOADS.remove(p);
                respond(p, null, "invalid_plan");
                return;
            }
        }
        if (upload.cells.size() != req.total()) return;
        UPLOADS.remove(p);

        if (!hasPlanner(p) || !validSource(p, req)) {
            respond(p, null, "invalid_source");
            return;
        }
        var origin = source(level, req);
        if (req.mode() == 2 && origin.distSqr(req.origin()) > 16) {
            respond(p, null, "invalid_source");
            return;
        }

        var job = new Job(origin, req.mode(), req.crew(), req.timeMultiplier());
        if (req.mode() == 2 && level.getEntity(req.villager()) instanceof Villager v) {
            job.contractor = v.getUUID();
        }

        int minX = Integer.MAX_VALUE, minY = minX, minZ = minX;
        int maxX = Integer.MIN_VALUE, maxY = maxX, maxZ = maxX;
        for (var entry : upload.cells.entrySet()) {
            var pos = entry.getKey();
            var state = entry.getValue();
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minY = Math.min(minY, pos.getY());
            maxY = Math.max(maxY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
            if (level.isLoaded(pos) && level.getBlockState(pos) == state) continue;
            if (!canContract(level, pos, state)) {
                respond(p, null, "manual_only");
                return;
            }
            job.addCell(new Cell(pos, state));
        }

        if (maxX - minX >= 64 || maxY - minY >= 64 || maxZ - minZ >= 64 || job.cells.isEmpty()) {
            respond(p, null, job.cells.isEmpty() ? "complete" : "invalid_plan");
            return;
        }

        job.cells.sort(Comparator.comparingInt((Cell c) -> c.pos.getY()).thenComparingDouble(c -> c.pos.distSqr(origin)));
        job.total = job.cells.size();
        job.escrow = fee(job.total);

        if (!p.getAbilities().instabuild) {
            if (countEmeralds(p) < job.escrow) {
                respond(p, null, "emeralds");
                return;
            }
            takeEmeralds(p, job.escrow);
        } else {
            job.escrow = 0;
        }

        var office = get(level);
        office.jobs.put(p.getUUID(), job);
        office.setDirty();

        level.playSound(null, origin, SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0f, 1.0f);
        List<BlockState> requiredStates = new ArrayList<>(job.cells.size());
        for (var cell : job.cells) requiredStates.add(cell.state());
        MaterialChecklist.giveChecklist(p, requiredStates, job.total, job.escrow);

        // If Workstation is linked to a Create StockTicker, immediately send an initial package request for missing supplies.
        requestFromLinkedWarehouse(level, p, job, level.getGameTime());

        respond(p, job, "working");
    }

    private static void requestFromLinkedWarehouse(ServerLevel level, ServerPlayer owner, Job job, long now) {
        if (job.mode != 1 || owner.getAbilities().instabuild || !ModList.get().isLoaded("create")) return;
        if (now - job.lastWarehouseOrderTick < 100) return;
        if (!(level.getBlockEntity(job.origin) instanceof WorkstationBlockEntity be)) return;
        if (be.getLinkedFreqId() == null) return;

        // Compute net missing materials = total required in remaining cells - currently available in 8-block supply chests & worker backpacks.
        Map<Item, Integer> needed = new IdentityHashMap<>();
        for (var cell : job.cells) {
            Item item = cell.state().getBlock().asItem();
            if (item != Items.AIR) needed.merge(item, 1, Integer::sum);
        }
        for (var worker : job.workers) {
            for (var stack : worker.backpack) {
                if (!stack.isEmpty()) {
                    needed.computeIfPresent(stack.getItem(), (k, v) -> v > stack.getCount() ? v - stack.getCount() : null);
                }
            }
        }
        subtractChestStock(level, owner, job.origin, needed);
        if (needed.isEmpty()) return;

        job.lastWarehouseOrderTick = now;
        try {
            boolean dispatched = CreateLogisticsBridge.requestMaterials(
                    level,
                    be.getLinkedTickerPos(),
                    be.getLinkedFreqId(),
                    be.effectiveAddress(),
                    needed
            );
            if (dispatched) {
                owner.displayClientMessage(GeneratedMod.text("warehouse.ordered", be.effectiveAddress()), true);
            }
        } catch (Throwable ignored) { }
    }

    private static void subtractChestStock(ServerLevel level, ServerPlayer owner, BlockPos origin, Map<Item, Integer> needed) {
        if (needed.isEmpty()) return;
        Direction[] sides = {null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        Set<IItemHandler> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var off : SUPPLY_OFFSETS) {
            var pos = origin.offset(off);
            if (!level.isLoaded(pos) || !level.mayInteract(owner, pos) || level.getBlockState(pos).isAir()) continue;
            for (var side : sides) {
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
                if (handler == null || !visited.add(handler)) continue;
                int size = handler.getSlots();
                for (int slot = 0; slot < size; slot++) {
                    ItemStack s = handler.getStackInSlot(slot);
                    if (s.isEmpty() || !needed.containsKey(s.getItem())) continue;
                    int count = s.getCount();
                    needed.computeIfPresent(s.getItem(), (k, v) -> v > count ? v - count : null);
                    if (needed.isEmpty()) return;
                }
            }
        }
    }

    private static int countEmeralds(ServerPlayer p) {
        int count = 0;
        var inv = p.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            var stack = inv.getItem(slot);
            if (stack.is(Items.EMERALD)) count += stack.getCount();
        }
        for (var stack : inv.offhand) {
            if (stack.is(Items.EMERALD)) count += stack.getCount();
        }
        return count;
    }

    private static void takeEmeralds(ServerPlayer p, int amount) {
        int left = amount;
        var inv = p.getInventory();
        for (int slot = 0; slot < 36 && left > 0; slot++) {
            var stack = inv.getItem(slot);
            if (stack.is(Items.EMERALD)) {
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                left -= take;
            }
        }
        for (int i = 0; i < inv.offhand.size() && left > 0; i++) {
            var stack = inv.offhand.get(i);
            if (stack.is(Items.EMERALD)) {
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                left -= take;
            }
        }
        inv.setChanged();
    }

    static boolean canContract(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        if (state.getDestroySpeed(level, pos) < 0) return false;
        if (!(state.getBlock().asItem() instanceof BlockItem item) || item.getBlock() != state.getBlock()) return false;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART)) return false;
        if (state.getOptionalValue(BlockStateProperties.EXTENDED).orElse(false)) return false;
        if (state.getOptionalValue(BlockStateProperties.POWERED).orElse(false)) return false;
        if (state.getOptionalValue(BlockStateProperties.LEVEL_CAULDRON).map(v -> v > 0).orElse(false)) return false;
        if (state.getOptionalValue(BlockStateProperties.CANDLES).map(v -> v > 1).orElse(false)) return false;
        if (state.getOptionalValue(BlockStateProperties.EGGS).map(v -> v > 1).orElse(false)) return false;
        if (state.getOptionalValue(BlockStateProperties.LAYERS).map(v -> v > 1).orElse(false)) return false;
        if (state.getOptionalValue(BlockStateProperties.PICKLES).map(v -> v > 1).orElse(false)) return false;
        var def = state.getBlock().defaultBlockState();
        if (state.getOptionalValue(BlockStateProperties.LIT)
                .map(v -> !v.equals(def.getValue(BlockStateProperties.LIT)))
                .orElse(false)) {
            return false;
        }
        return !(state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE);
    }

    static void tick(ServerTickEvent.Post event) {
        for (var level : event.getServer().getAllLevels()) {
            if (level.tickRateManager().isFrozen()) continue;
            var office = get(level);
            for (var entry : List.copyOf(office.jobs.entrySet())) {
                var p = event.getServer().getPlayerList().getPlayer(entry.getKey());
                var job = entry.getValue();
                if (p == null || p.serverLevel() != level || p.isSpectator() || !p.isAlive()
                        || job.origin.distToCenterSqr(p.getX(), p.getY(), p.getZ()) > 128 * 128) {
                    clearWorkers(level, p, job);
                    continue;
                }
                if (!level.isLoaded(job.origin)) {
                    job.reason = "unloaded";
                    clearWorkers(level, p, job);
                } else if (job.mode == 1 && !level.getBlockState(job.origin).is(GeneratedMod.STATION.get())) {
                    job.reason = "station_missing";
                    clearWorkers(level, p, job);
                } else if (job.mode == 2 && (job.contractor == null || !(level.getEntity(job.contractor) instanceof Villager v && v.isAlive()))) {
                    job.reason = "villager_missing";
                    clearWorkers(level, p, job);
                } else {
                    office.syncWorkers(level, p, job);
                    office.crewTick(level, p, job);
                }
                if (office.jobs.containsKey(p.getUUID()) && level.getGameTime() % 20 == 0) {
                    respond(p, job, "working");
                }
            }
        }
    }

    private void syncWorkers(ServerLevel level, ServerPlayer owner, Job job) {
        for (var it = job.workers.iterator(); it.hasNext();) {
            var worker = it.next();
            if (!worker.villager.isAlive() || worker.villager.isRemoved()) {
                release(level, owner, job.origin, worker);
                it.remove();
            }
        }
        if (job.mode == 2) {
            var entity = job.contractor == null ? null : level.getEntity(job.contractor);
            if (!(entity instanceof Villager villager) || !villager.isAlive()) return;
            Worker worker = job.workers.isEmpty() ? null : job.workers.getFirst();
            if (worker == null || worker.villager != villager) {
                if (worker != null) release(level, owner, job.origin, worker);
                job.workers.clear();
                worker = new Worker(villager, false);
                if (job.hasSavedState) {
                    worker.savedName = job.savedNameJson == null ? null : Component.Serializer.fromJson(job.savedNameJson, level.registryAccess());
                    worker.savedNameVisible = job.savedNameVisible;
                    worker.savedNoAi = job.savedNoAi;
                    worker.savedGravity = job.savedGravity;
                    worker.taken = true;
                }
                job.workers.add(worker);
            }
            control(level, job, worker);
            return;
        }
        while (job.workers.size() > job.crew) {
            release(level, owner, job.origin, job.workers.removeLast());
        }
        if (job.workers.size() < job.crew && level.getGameTime() % 10 == 0) {
            for (int i = job.workers.size(); i < job.crew; i++) {
                var worker = EntityType.VILLAGER.create(level);
                if (worker == null) break;
                var pos = findSpawnPos(level, job.origin, worker, i);
                if (pos == null) continue;
                worker.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                worker.addTag(GeneratedMod.WORKER_TAG);
                if (level.addFreshEntity(worker)) {
                    job.workers.add(new Worker(worker, true));
                } else {
                    worker.discard();
                }
            }
        }
        for (var worker : job.workers) control(level, job, worker);
    }

    private static BlockPos findSpawnPos(ServerLevel level, BlockPos origin, Villager probe, int seed) {
        Direction[] dirs = Direction.Plane.HORIZONTAL.stream().toArray(Direction[]::new);
        int startDir = Math.floorMod(seed + level.random.nextInt(4), 4);
        for (int r = 1; r <= 3; r++) {
            for (int d = 0; d < 4; d++) {
                Direction dir = dirs[(startDir + d) % 4];
                for (int dy = 0; dy <= 2; dy++) {
                    BlockPos candidate = origin.relative(dir, r).offset(0, dy, 0);
                    if (!stands(level, candidate)) continue;
                    probe.moveTo(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5, 0, 0);
                    if (level.noCollision(probe)) return candidate;
                }
                for (int dy = -1; dy >= -2; dy--) {
                    BlockPos candidate = origin.relative(dir, r).offset(0, dy, 0);
                    if (!stands(level, candidate)) continue;
                    probe.moveTo(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5, 0, 0);
                    if (level.noCollision(probe)) return candidate;
                }
            }
        }
        BlockPos fallback = origin.above();
        probe.moveTo(fallback.getX() + 0.5, fallback.getY(), fallback.getZ() + 0.5, 0, 0);
        return level.noCollision(probe) ? fallback : null;
    }

    private void control(ServerLevel level, Job job, Worker worker) {
        var villager = worker.villager;
        if (!worker.taken) {
            worker.savedName = villager.getCustomName();
            worker.savedNameVisible = villager.isCustomNameVisible();
            worker.savedNoAi = villager.isNoAi();
            worker.savedGravity = villager.isNoGravity();
            worker.taken = true;
            if (!worker.temporary && !job.hasSavedState) {
                job.hasSavedState = true;
                job.savedNameJson = worker.savedName == null ? null : Component.Serializer.toJson(worker.savedName, level.registryAccess());
                job.savedNameVisible = worker.savedNameVisible;
                job.savedNoAi = worker.savedNoAi;
                job.savedGravity = worker.savedGravity;
                setDirty();
            }
        }
        villager.setNoAi(true);
        villager.setNoGravity(true);
        villager.setPersistenceRequired();
        if (worker.temporary) villager.setInvulnerable(true);
        villager.setCustomName(GeneratedMod.text("worker"));
        villager.setCustomNameVisible(true);
    }

    private static void release(ServerLevel level, ServerPlayer owner, BlockPos origin, Worker worker) {
        returnBackpackToSupplies(level, owner, origin, worker);
        if (worker.temporary) {
            worker.villager.discard();
            return;
        }
        worker.villager.setCustomName(worker.savedName);
        worker.villager.setCustomNameVisible(worker.savedNameVisible);
        worker.villager.setNoAi(worker.savedNoAi);
        worker.villager.setNoGravity(worker.savedGravity);
    }

    private static void clearWorkers(ServerLevel level, ServerPlayer owner, Job job) {
        for (var worker : job.workers) release(level, owner, job.origin, worker);
        job.workers.clear();
    }

    private static void returnBackpackToSupplies(ServerLevel level, ServerPlayer owner, BlockPos origin, Worker worker) {
        for (int i = 0; i < BACKPACK_SLOTS; i++) {
            ItemStack stack = worker.backpack[i];
            if (stack.isEmpty()) continue;
            worker.backpack[i] = ItemStack.EMPTY;
            ItemStack rem = insertIntoNearbyContainers(level, owner, origin, stack);
            if (!rem.isEmpty()) {
                if (owner != null) {
                    owner.getInventory().placeItemBackInInventory(rem);
                } else {
                    net.minecraft.world.Containers.dropItemStack(level, origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 0.5, rem);
                }
            }
        }
    }

    private static ItemStack insertIntoNearbyContainers(ServerLevel level, ServerPlayer owner, BlockPos origin, ItemStack stack) {
        ItemStack remaining = stack.copy();
        Direction[] sides = {null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (var off : SUPPLY_OFFSETS) {
            var pos = origin.offset(off);
            if (!level.isLoaded(pos) || (owner != null && !level.mayInteract(owner, pos)) || level.getBlockState(pos).isAir()) continue;
            for (var side : sides) {
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
                if (handler == null) continue;
                for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                    remaining = handler.insertItem(slot, remaining, false);
                }
                if (remaining.isEmpty()) return ItemStack.EMPTY;
            }
        }
        return remaining;
    }

    private static int workDuration(Job job) {
        int base = switch (job.time) {
            case 1 -> 10;
            case 4 -> 32;
            default -> 18;
        };
        if (job.mode == 2) return Math.max(8, base - (job.crew - 1));
        return base;
    }

    private void crewTick(ServerLevel level, ServerPlayer owner, Job job) {
        if (job.workers.isEmpty()) return;
        if (job.cells.isEmpty()) {
            finish(level, owner, owner.getUUID(), job, "complete");
            return;
        }
        long now = level.getGameTime();
        var claimed = new HashSet<Long>();
        var claimedCoords = new ArrayList<BlockPos>();
        for (var worker : job.workers) {
            if (worker.target != null) {
                claimed.add(worker.target.pos().asLong());
                claimedCoords.add(worker.target.pos());
            }
        }

        boolean anyWorking = false;
        boolean anyRestocking = false;

        for (var worker : job.workers) {
            if (!worker.villager.isAlive()) continue;

            if (!isClimbingScaffold(level, worker)) {
                applyGravity(level, worker.villager);
            }

            if (worker.target == null) {
                var picked = pick(job, worker, claimed, claimedCoords, now);
                if (picked != null) {
                    worker.target = picked;
                    worker.standing = null;
                    worker.towerBase = null;
                    worker.bridgeSteps.clear();
                    worker.workTicks = workDuration(job);
                    worker.scaffoldTicks = 0;
                    worker.restockTicks = 0;
                    worker.stall = 0;
                    claimed.add(picked.pos().asLong());
                    claimedCoords.add(picked.pos());
                } else {
                    continue;
                }
            }
            anyWorking = true;

            // Check if survival worker needs to walk back to the workshop's 8-block supply chests to load 3-slot backpack.
            Item neededItem = worker.target.state().getBlock().asItem();
            if (!owner.getAbilities().instabuild && !worker.hasItem(neededItem)) {
                worker.restocking = true;
            } else {
                worker.restocking = false;
            }

            if (worker.restocking) {
                anyRestocking = true;
                tickRestocking(level, owner, job, worker, neededItem, now);
                continue;
            }

            if (worker.standing == null) {
                if (!planStanding(level, owner, job, worker)) {
                    job.reason = "support";
                    skip(job, worker.target.pos(), now);
                    worker.target = null;
                    continue;
                }
                worker.path.clear();
                worker.pathIndex = 0;
                worker.nextPath = 0;
            }

            moveWorker(level, owner, job, worker, now);

            var cell = worker.target;
            if (!inReach(worker, cell.pos()) || !isGroundedOrScaffolded(level, worker.villager)) {
                if (++worker.stall > 260) {
                    skip(job, cell.pos(), now);
                    worker.target = null;
                    worker.standing = null;
                    worker.towerBase = null;
                    worker.bridgeSteps.clear();
                    worker.stall = 0;
                } else if (worker.stall % 60 == 0) {
                    worker.path.clear();
                }
                continue;
            }

            worker.stall = 0;
            face(worker, cell.pos());
            if (now % 6 == 0) worker.villager.swing(InteractionHand.MAIN_HAND);
            if (worker.workTicks > 0) {
                worker.workTicks--;
                continue;
            }

            var outcome = build(level, owner, job, worker, cell);
            if ("occupied_worker".equals(outcome.reason())) {
                job.skipUntil.put(cell.pos().asLong(), now + 10);
                worker.target = null;
                worker.standing = null;
                worker.towerBase = null;
                worker.bridgeSteps.clear();
                continue;
            }

            worker.target = null;
            worker.standing = null;
            worker.towerBase = null;
            worker.bridgeSteps.clear();
            if (outcome.reason() == null) {
                job.removeCell(cell);
                if (outcome.placed()) job.done++;
                job.reason = "working";
                setDirty();
            } else {
                job.reason = outcome.reason();
                skip(job, cell.pos(), now);
            }
        }

        if (!anyWorking && !job.cells.isEmpty()) {
            job.reason = "materials";
            requestFromLinkedWarehouse(level, owner, job, now);
        } else if (anyRestocking && now % 100 == 0) {
            requestFromLinkedWarehouse(level, owner, job, now);
        }

        cleanupScaffolds(level, job);
        if (job.cells.isEmpty()) {
            finish(level, owner, owner.getUUID(), job, "complete");
        }
    }

    private void tickRestocking(ServerLevel level, ServerPlayer owner, Job job, Worker worker, Item primaryItem, long now) {
        var villager = worker.villager;
        BlockPos supplyGoal = job.origin;
        var cachedSource = job.supplyCache.get(primaryItem);
        if (cachedSource != null && level.isLoaded(cachedSource.pos())) {
            supplyGoal = cachedSource.pos();
        }

        double distSq = villager.distanceToSqr(supplyGoal.getX() + 0.5, supplyGoal.getY(), supplyGoal.getZ() + 0.5);
        if (distSq > 25.0) {
            // Walk back toward the workshop supply area along grounded path.
            BlockPos standTarget = stands(level, supplyGoal) ? supplyGoal : findAdjacentStand(level, supplyGoal);
            if (standTarget == null) standTarget = findAdjacentStand(level, job.origin);
            if (standTarget != null) {
                if (worker.path.isEmpty() && now >= worker.nextPath) planPathTo(level, worker, standTarget, now);
                followPath(level, worker, standTarget);
            } else {
                // If worker is on a scaffold/high island and path isn't found directly, step toward origin slowly if close.
                stepGrounded(level, villager, job.origin.getX() + 0.5, job.origin.getY() + 1, job.origin.getZ() + 0.5);
            }
            if (++worker.stall > 260) {
                // If blocked returning, jump-check supplies directly when within 8 blocks of origin.
                worker.stall = 0;
                worker.path.clear();
            }
            return;
        }

        // Arrived at the supply chests around the workshop!
        worker.stall = 0;
        face(worker, supplyGoal);
        if (worker.restockTicks < 6) {
            worker.restockTicks++;
            if (worker.restockTicks == 1) villager.swing(InteractionHand.MAIN_HAND);
            return;
        }
        worker.restockTicks = 0;

        // 1. First load the primary item needed for current target (up to 1 stack or remaining needed).
        int loadedPrimary = loadItemIntoBackpack(level, owner, job, worker, primaryItem, now);
        if (!worker.hasItem(primaryItem) && loadedPrimary == 0) {
            job.missingUntil.put(primaryItem, now + 60);
            job.reason = "materials";
            requestFromLinkedWarehouse(level, owner, job, now);
            worker.target = null;
            worker.standing = null;
            worker.towerBase = null;
            worker.bridgeSteps.clear();
            worker.restocking = false;
            return;
        }

        // 2. Smart fill remaining of the 3 backpack slots with upcoming blueprint materials so fewer trips are needed.
        if (worker.hasEmptyOrPartialSlot()) {
            for (var cell : job.cells) {
                if (!worker.hasEmptyOrPartialSlot()) break;
                Item nextItem = cell.state().getBlock().asItem();
                if (nextItem == Items.AIR || nextItem == primaryItem) continue;
                if (job.missingUntil.getOrDefault(nextItem, 0L) > now) continue;
                loadItemIntoBackpack(level, owner, job, worker, nextItem, now);
            }
        }

        villager.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, villager.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.NEUTRAL, 0.5f, 1.1f);
        worker.restocking = false;
        worker.path.clear();
    }

    private static int loadItemIntoBackpack(ServerLevel level, ServerPlayer owner, Job job, Worker worker, Item item, long now) {
        int neededInJob = 0;
        for (var c : job.cells) {
            if (c.state().getBlock().asItem() == item) neededInJob++;
        }
        int alreadyCarried = worker.countOf(item);
        int want = Math.min(item.getDefaultMaxStackSize(), Math.max(0, neededInJob - alreadyCarried));
        if (want <= 0) return 0;

        int loaded = 0;
        Direction[] sides = {null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (var off : SUPPLY_OFFSETS) {
            if (loaded >= want || !worker.hasEmptyOrPartialSlot()) break;
            var pos = job.origin.offset(off);
            if (!level.isLoaded(pos) || !level.mayInteract(owner, pos) || level.getBlockState(pos).isAir()) continue;
            for (var side : sides) {
                if (loaded >= want || !worker.hasEmptyOrPartialSlot()) break;
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
                if (handler == null) continue;
                for (int slot = 0; slot < handler.getSlots() && loaded < want; slot++) {
                    ItemStack inSlot = handler.getStackInSlot(slot);
                    if (inSlot.isEmpty() || !inSlot.is(item)) continue;
                    int toTake = Math.min(want - loaded, inSlot.getCount());
                    ItemStack extracted = handler.extractItem(slot, toTake, false);
                    if (extracted.isEmpty()) continue;
                    int leftover = worker.insert(extracted);
                    loaded += extracted.getCount() - leftover;
                    if (leftover > 0) {
                        handler.insertItem(slot, extracted.copyWithCount(leftover), false);
                        break;
                    }
                    job.supplyCache.put(item, new Source(pos, side, slot, handler));
                }
            }
        }
        if (loaded > 0) job.missingUntil.remove(item);
        return loaded;
    }

    private static Cell pick(Job job, Worker worker, Set<Long> claimed, List<BlockPos> claimedCoords, long now) {
        int lowestY = Integer.MAX_VALUE;
        for (var cell : job.cells) {
            long key = cell.pos().asLong();
            if (claimed.contains(key) || job.skipUntil.getOrDefault(key, 0L) > now) continue;
            Item item = cell.state().getBlock().asItem();
            if (!worker.hasItem(item) && job.missingUntil.getOrDefault(item, 0L) > now) continue;
            if (cell.pos().getY() < lowestY) lowestY = cell.pos().getY();
        }
        if (lowestY == Integer.MAX_VALUE) return null;

        Cell best = null;
        double bestCost = Double.MAX_VALUE;
        int scanned = 0;
        for (var cell : job.cells) {
            if (cell.pos().getY() > lowestY + 1) continue;
            long key = cell.pos().asLong();
            if (claimed.contains(key) || job.skipUntil.getOrDefault(key, 0L) > now) continue;
            Item item = cell.state().getBlock().asItem();
            boolean inBackpack = worker.hasItem(item);
            if (!inBackpack && job.missingUntil.getOrDefault(item, 0L) > now) continue;

            double dist = cell.pos().distToCenterSqr(worker.villager.getX(), worker.villager.getY(), worker.villager.getZ());
            double heightPenalty = (cell.pos().getY() - lowestY) * 24.0;
            double backpackBonus = inBackpack ? -180.0 : 0.0;
            double crowdingPenalty = 0.0;
            for (var other : claimedCoords) {
                double d2 = other.distSqr(cell.pos());
                if (d2 < 9.0) crowdingPenalty += 80.0 / (0.5 + d2);
            }
            double cost = dist + heightPenalty + crowdingPenalty + backpackBonus;
            if (cost < bestCost) {
                bestCost = cost;
                best = cell;
            }
            if (++scanned >= 256) break;
        }
        return best;
    }

    private static void skip(Job job, BlockPos pos, long now) {
        if (job.skipUntil.size() > 8192) job.skipUntil.clear();
        job.skipUntil.put(pos.asLong(), now + SKIP_TICKS);
    }

    /** Plans a standing spot: 1) existing solid floor, 2) vertical scaffold (with ocean floor/water raft), or 3) horizontal sky bridge. */
    private boolean planStanding(ServerLevel level, ServerPlayer owner, Job job, Worker worker) {
        var target = worker.target.pos();
        BlockPos best = null;
        double bestCost = Double.MAX_VALUE;

        for (int dy = -2; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    var spot = target.offset(dx, dy, dz);
                    if (!stands(level, spot) || !reaches(spot, target)) continue;
                    double cost = spot.distToCenterSqr(worker.villager.getX(), worker.villager.getY(), worker.villager.getZ());
                    if (job.pendingPositions.contains(spot.asLong()) || job.pendingPositions.contains(spot.above().asLong())) cost += 200.0;
                    if (isOccupiedByOtherWorker(job, worker, spot)) cost += 120.0;
                    if (cost < bestCost) {
                        bestCost = cost;
                        best = spot;
                    }
                }
            }
        }
        if (best != null) {
            worker.standing = best;
            worker.towerBase = null;
            worker.bridgeSteps.clear();
            return true;
        }

        // Option 2: Vertical scaffold tower (supports penetrating water to seabed OR floating raft on deep ocean surface!).
        BlockPos bestTop = null;
        BlockPos bestBase = null;
        bestCost = Double.MAX_VALUE;

        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    var spot = target.offset(dx, dy, dz);
                    if (!free(level, spot) || !free(level, spot.above()) || !reaches(spot, target)) continue;
                    if (!level.mayInteract(owner, spot) || !level.getWorldBorder().isWithinBounds(spot)) continue;

                    int drop = 0;
                    boolean validColumn = true;
                    BlockPos waterSurface = null;
                    var cursor = spot.below();
                    while (drop < MAX_TOWER && level.isLoaded(cursor) && freeOrWater(level, cursor)) {
                        if (!level.mayInteract(owner, cursor) || !level.getWorldBorder().isWithinBounds(cursor)
                                || job.pendingPositions.contains(cursor.asLong())) {
                            validColumn = false;
                            break;
                        }
                        if (!level.getBlockState(cursor).getFluidState().isEmpty() && waterSurface == null) {
                            waterSurface = cursor.immutable();
                        }
                        cursor = cursor.below();
                        drop++;
                    }

                    BlockPos base = null;
                    if (validColumn && drop > 0 && drop < MAX_TOWER && level.isLoaded(cursor)
                            && level.getBlockState(cursor).isFaceSturdy(level, cursor, Direction.UP)) {
                        base = cursor.above();
                    } else if (validColumn && waterSurface != null) {
                        // Deep ocean fallback: float a scaffold raft right on the water surface block!
                        base = waterSurface;
                        drop = spot.getY() - base.getY();
                    }
                    if (base == null || drop <= 0 || drop >= MAX_TOWER || job.scaffolds.size() + drop > MAX_SCAFFOLD) continue;

                    double cost = base.distToCenterSqr(worker.villager.getX(), worker.villager.getY(), worker.villager.getZ())
                            + drop * 12.0 + (dy == 0 ? 0 : 8.0);
                    if (cost < bestCost) {
                        bestCost = cost;
                        bestTop = spot;
                        bestBase = base;
                    }
                }
            }
        }
        if (bestTop != null) {
            worker.standing = bestTop;
            worker.towerBase = bestBase;
            worker.bridgeSteps.clear();
            return true;
        }

        // Option 3: Sky horizontal bridging from nearest sturdy platform / workshop edge!
        List<BlockPos> bridge = planHorizontalBridge(level, owner, job, target);
        if (bridge != null && !bridge.isEmpty() && job.scaffolds.size() + bridge.size() <= MAX_SCAFFOLD) {
            worker.standing = bridge.getLast().above();
            worker.towerBase = null;
            worker.bridgeSteps.clear();
            worker.bridgeSteps.addAll(bridge);
            return true;
        }

        return false;
    }

    private static List<BlockPos> planHorizontalBridge(ServerLevel level, ServerPlayer owner, Job job, BlockPos target) {
        BlockPos bestSpot = null;
        List<BlockPos> bestBridge = null;
        int bestLen = Integer.MAX_VALUE;

        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    BlockPos spot = target.offset(dx, dy, dz);
                    if (!free(level, spot) || !free(level, spot.above()) || !reaches(spot, target)) continue;
                    BlockPos endSupport = spot.below();
                    if (!freeOrWater(level, endSupport)) continue;

                    for (var dir : Direction.Plane.HORIZONTAL) {
                        for (int dist = 1; dist <= MAX_BRIDGE; dist++) {
                            BlockPos anchorSupport = endSupport.relative(dir, dist);
                            BlockPos anchorStand = anchorSupport.above();
                            if (!stands(level, anchorStand)) continue;

                            // Trace straight line of bridge scaffold blocks from anchorSupport toward endSupport.
                            List<BlockPos> line = new ArrayList<>();
                            boolean ok = true;
                            for (int step = dist - 1; step >= 0; step--) {
                                BlockPos b = endSupport.relative(dir, step);
                                BlockPos head = b.above();
                                BlockPos head2 = b.above(2);
                                if (!level.isLoaded(b) || !level.mayInteract(owner, b) || !level.getWorldBorder().isWithinBounds(b)
                                        || !freeOrWater(level, b) || !open(level, head) || !open(level, head2)
                                        || job.pendingPositions.contains(b.asLong())) {
                                    ok = false;
                                    break;
                                }
                                line.add(b);
                            }
                            if (ok && line.size() < bestLen) {
                                bestLen = line.size();
                                bestSpot = spot;
                                bestBridge = line;
                            }
                            break;
                        }
                    }
                }
            }
        }
        return bestSpot != null ? bestBridge : null;
    }

    private static boolean isOccupiedByOtherWorker(Job job, Worker self, BlockPos pos) {
        for (var other : job.workers) {
            if (other == self) continue;
            if (other.villager.blockPosition().equals(pos) || pos.equals(other.standing)) return true;
        }
        return false;
    }

    private static boolean stands(ServerLevel level, BlockPos spot) {
        if (!level.isLoaded(spot) || !open(level, spot) || !open(level, spot.above())) return false;
        var floor = level.getBlockState(spot.below());
        if (floor.is(GeneratedMod.SCAFFOLD.get())) return true;
        return floor.isFaceSturdy(level, spot.below(), Direction.UP) && floor.getFluidState().isEmpty();
    }

    private static boolean isGroundedOrScaffolded(ServerLevel level, Villager villager) {
        BlockPos feet = villager.blockPosition();
        if (level.getBlockState(feet).is(GeneratedMod.SCAFFOLD.get())
                || level.getBlockState(feet.below()).is(GeneratedMod.SCAFFOLD.get())) {
            return true;
        }
        BlockPos below = BlockPos.containing(villager.getX(), villager.getY() - 0.12, villager.getZ());
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static boolean isClimbingScaffold(ServerLevel level, Worker worker) {
        var v = worker.villager;
        BlockPos feet = v.blockPosition();
        if (level.getBlockState(feet).is(GeneratedMod.SCAFFOLD.get())
                || level.getBlockState(feet.below()).is(GeneratedMod.SCAFFOLD.get())) {
            return true;
        }
        if (worker.towerBase != null && worker.standing != null) {
            double dx = worker.standing.getX() + 0.5 - v.getX();
            double dz = worker.standing.getZ() + 0.5 - v.getZ();
            if (dx * dx + dz * dz <= 2.25) return true;
        }
        return !worker.bridgeSteps.isEmpty();
    }

    private static void applyGravity(ServerLevel level, Villager villager) {
        BlockPos below = BlockPos.containing(villager.getX(), villager.getY() - 0.05, villager.getZ());
        if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return;
        var box = villager.getBoundingBox();
        double drop = FALL;
        for (double step = 0.05; step <= FALL + 1e-4; step += 0.05) {
            if (!level.noCollision(box.move(0, -step, 0))) {
                drop = Math.max(0, step - 0.05);
                break;
            }
        }
        if (drop > 0.01) {
            villager.setPos(villager.getX(), villager.getY() - drop, villager.getZ());
        }
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return state.is(GeneratedMod.SCAFFOLD.get()) || state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && (state.isAir() || state.canBeReplaced());
    }

    private static boolean freeOrWater(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return state.is(GeneratedMod.SCAFFOLD.get())
                || (state.getCollisionShape(level, pos).isEmpty() && (state.isAir() || state.canBeReplaced()));
    }

    private static boolean reaches(BlockPos spot, BlockPos target) {
        double dx = spot.getX() + 0.5 - target.getX() - 0.5;
        double dy = spot.getY() + 1.66 - target.getY() - 0.5;
        double dz = spot.getZ() + 0.5 - target.getZ() - 0.5;
        return dx * dx + dy * dy + dz * dz <= REACH * REACH;
    }

    private void moveWorker(ServerLevel level, ServerPlayer owner, Job job, Worker worker, long now) {
        var villager = worker.villager;

        // Horizontal sky bridge mode: walk along placed bridge blocks and extend step-by-step.
        if (!worker.bridgeSteps.isEmpty() && worker.standing != null) {
            moveAndBuildBridge(level, owner, job, worker, now);
            return;
        }

        if (worker.towerBase != null && worker.standing != null) {
            double hdx = worker.standing.getX() + 0.5 - villager.getX();
            double hdz = worker.standing.getZ() + 0.5 - villager.getZ();
            double hDistSq = hdx * hdx + hdz * hdz;

            if (hDistSq <= 2.25 && villager.getY() >= worker.towerBase.getY() - 1.2) {
                climbAndBuildScaffold(level, owner, job, worker);
                return;
            }
            BlockPos approachGoal = stands(level, worker.towerBase) ? worker.towerBase : findAdjacentStand(level, worker.towerBase);
            if (approachGoal != null) {
                if (worker.path.isEmpty() && now >= worker.nextPath) planPathTo(level, worker, approachGoal, now);
                followPath(level, worker, approachGoal);
                return;
            }
        }

        var goal = worker.standing;
        if (goal == null) return;
        if (worker.path.isEmpty() && now >= worker.nextPath) planPathTo(level, worker, goal, now);
        followPath(level, worker, goal);
    }

    private void moveAndBuildBridge(ServerLevel level, ServerPlayer owner, Job job, Worker worker, long now) {
        var v = worker.villager;
        BlockPos nextStep = null;
        BlockPos walkTarget = worker.bridgeSteps.getFirst().above();
        for (BlockPos b : worker.bridgeSteps) {
            if (!level.getBlockState(b).is(GeneratedMod.SCAFFOLD.get())) {
                nextStep = b;
                break;
            }
            walkTarget = b.above();
        }

        // First walk along existing floor / placed bridge toward walkTarget.
        double hdx = walkTarget.getX() + 0.5 - v.getX();
        double hdz = walkTarget.getZ() + 0.5 - v.getZ();
        if (hdx * hdx + hdz * hdz > 0.45) {
            if (worker.path.isEmpty() && now >= worker.nextPath) planPathTo(level, worker, walkTarget, now);
            if (!worker.path.isEmpty()) {
                followPath(level, worker, walkTarget);
            } else {
                stepGrounded(level, v, walkTarget.getX() + 0.5, walkTarget.getY(), walkTarget.getZ() + 0.5);
            }
        }

        if (nextStep != null && job.scaffolds.size() < MAX_SCAFFOLD) {
            if (worker.scaffoldTicks > 0) {
                worker.scaffoldTicks--;
                return;
            }
            if (v.getEyePosition().distanceToSqr(nextStep.getX() + 0.5, nextStep.getY() + 0.5, nextStep.getZ() + 0.5) <= (REACH + 0.6) * (REACH + 0.6)) {
                placeTempScaffold(level, owner, job, worker, nextStep);
                worker.scaffoldTicks = 4;
            }
        }
    }

    private static BlockPos findAdjacentStand(ServerLevel level, BlockPos center) {
        for (int dy = 0; dy >= -1; dy--) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                BlockPos adj = center.relative(dir).offset(0, dy, 0);
                if (stands(level, adj)) return adj;
            }
        }
        return null;
    }

    private void climbAndBuildScaffold(ServerLevel level, ServerPlayer owner, Job job, Worker worker) {
        var v = worker.villager;
        BlockPos topStand = worker.standing;
        BlockPos base = worker.towerBase;

        double tx = topStand.getX() + 0.5;
        double tz = topStand.getZ() + 0.5;
        double dx = tx - v.getX();
        double dz = tz - v.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz > 0.15) {
            faceTowards(v, dx, dz);
            double sx = dx / horiz * Math.min(WALK, horiz);
            double sz = dz / horiz * Math.min(WALK, horiz);
            v.setPos(v.getX() + sx, v.getY(), v.getZ() + sz);
        }

        BlockPos nextMissing = null;
        int highestSolidY = base.getY() - 1;
        for (int y = base.getY(); y < topStand.getY(); y++) {
            BlockPos p = new BlockPos(topStand.getX(), y, topStand.getZ());
            if (level.getBlockState(p).is(GeneratedMod.SCAFFOLD.get())) {
                highestSolidY = y;
            } else {
                nextMissing = p;
                break;
            }
        }

        double targetY = Math.min(topStand.getY(), highestSolidY + 1.0);
        if (v.getY() < targetY - 0.05) {
            v.setPos(v.getX(), Math.min(targetY, v.getY() + CLIMB), v.getZ());
        } else if (v.getY() > targetY + 0.05) {
            v.setPos(v.getX(), Math.max(targetY, v.getY() - CLIMB), v.getZ());
        }

        if (nextMissing != null && job.scaffolds.size() < MAX_SCAFFOLD) {
            if (worker.scaffoldTicks > 0) {
                worker.scaffoldTicks--;
                return;
            }
            if (v.getEyePosition().distanceToSqr(nextMissing.getX() + 0.5, nextMissing.getY() + 0.5, nextMissing.getZ() + 0.5) <= (REACH + 0.6) * (REACH + 0.6)) {
                if (v.getY() < nextMissing.getY() + 1.0 && Math.abs(v.getX() - tx) < 0.7 && Math.abs(v.getZ() - tz) < 0.7) {
                    v.setPos(tx, nextMissing.getY() + 1.0, tz);
                }
                if (placeTempScaffold(level, owner, job, worker, nextMissing)) {
                    worker.scaffoldTicks = 4;
                }
            }
        }
    }

    private boolean placeTempScaffold(ServerLevel level, ServerPlayer owner, Job job, Worker worker, BlockPos pos) {
        if (!level.isLoaded(pos) || !freeOrWater(level, pos) || !level.mayInteract(owner, pos)) return false;
        BlockState prev = level.getBlockState(pos);
        var scaffoldState = GeneratedMod.SCAFFOLD.get().defaultBlockState();
        if (level.setBlock(pos, scaffoldState, Block.UPDATE_ALL)) {
            BlockPos imm = pos.immutable();
            job.scaffolds.add(imm);
            if (!prev.getFluidState().isEmpty()) {
                job.scaffoldOriginals.putIfAbsent(imm, prev);
            }
            worker.villager.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, pos, scaffoldState.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.55f, 1.0f);
            setDirty();
            return true;
        }
        return false;
    }

    private void cleanupScaffolds(ServerLevel level, Job job) {
        if (job.scaffolds.isEmpty()) return;
        Set<Long> activeColumns = new HashSet<>();
        for (var worker : job.workers) {
            BlockPos wp = worker.villager.blockPosition();
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (dx * dx + dz * dz <= 16) {
                        activeColumns.add(BlockPos.asLong(wp.getX() + dx, 0, wp.getZ() + dz));
                    }
                }
            }
            if (worker.standing != null) activeColumns.add(BlockPos.asLong(worker.standing.getX(), 0, worker.standing.getZ()));
            if (worker.towerBase != null) activeColumns.add(BlockPos.asLong(worker.towerBase.getX(), 0, worker.towerBase.getZ()));
            for (var b : worker.bridgeSteps) activeColumns.add(BlockPos.asLong(b.getX(), 0, b.getZ()));
        }

        boolean changed = false;
        for (var it = job.scaffolds.iterator(); it.hasNext();) {
            var pos = it.next();
            if (activeColumns.contains(BlockPos.asLong(pos.getX(), 0, pos.getZ()))) continue;
            if (level.isLoaded(pos) && level.getBlockState(pos).is(GeneratedMod.SCAFFOLD.get())) {
                BlockState restore = job.scaffoldOriginals.getOrDefault(pos, Blocks.AIR.defaultBlockState());
                level.setBlock(pos, restore, Block.UPDATE_ALL);
            }
            job.scaffoldOriginals.remove(pos);
            it.remove();
            changed = true;
        }
        if (changed) setDirty();
    }

    private void clearScaffolds(ServerLevel level, Job job) {
        for (var pos : job.scaffolds) {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(GeneratedMod.SCAFFOLD.get())) {
                BlockState restore = job.scaffoldOriginals.getOrDefault(pos, Blocks.AIR.defaultBlockState());
                level.setBlock(pos, restore, Block.UPDATE_ALL);
            }
        }
        job.scaffolds.clear();
        job.scaffoldOriginals.clear();
    }

    private void followPath(ServerLevel level, Worker worker, BlockPos goal) {
        var villager = worker.villager;
        if (worker.path.isEmpty()) {
            double hDistSq = (goal.getX() + 0.5 - villager.getX()) * (goal.getX() + 0.5 - villager.getX())
                    + (goal.getZ() + 0.5 - villager.getZ()) * (goal.getZ() + 0.5 - villager.getZ());
            if (hDistSq <= 4.0 && Math.abs(goal.getY() - villager.getY()) <= 1.2) {
                stepGrounded(level, villager, goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5);
            }
            return;
        }
        int index = Math.min(worker.pathIndex, worker.path.size() - 1);
        var waypoint = worker.path.get(index);
        double dx = waypoint.getX() + 0.5 - villager.getX();
        double dz = waypoint.getZ() + 0.5 - villager.getZ();
        double dy = waypoint.getY() - villager.getY();
        if (dx * dx + dz * dz < 0.2 && Math.abs(dy) < 0.6) {
            if (index + 1 < worker.path.size()) {
                worker.pathIndex = index + 1;
                return;
            }
            stepGrounded(level, villager, goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5);
            return;
        }
        stepGrounded(level, villager, waypoint.getX() + 0.5, waypoint.getY(), waypoint.getZ() + 0.5);
    }

    private void planPathTo(ServerLevel level, Worker worker, BlockPos goal, long now) {
        worker.nextPath = now + 30;
        worker.path.clear();
        worker.pathIndex = 0;
        if (goal == null) return;
        var from = worker.villager.blockPosition();
        if (from.equals(goal)) return;
        var path = findPath(level, from, goal);
        if (path != null && !path.isEmpty()) worker.path.addAll(path);
    }

    private List<BlockPos> findPath(ServerLevel level, BlockPos start, BlockPos goal) {
        if (!walkable(level, start)) {
            if (walkable(level, start.below())) start = start.below();
            else if (walkable(level, start.above())) start = start.above();
            else return null;
        }
        var costs = new HashMap<Long, Double>();
        var parents = new HashMap<Long, BlockPos>();
        var queue = new PriorityQueue<Step>(Comparator.comparingDouble(Step::score));
        costs.put(start.asLong(), 0.0);
        queue.add(new Step(start, Math.sqrt(start.distSqr(goal))));

        BlockPos bestPartial = start;
        double bestPartialDist = start.distSqr(goal);
        int visited = 0;

        while (!queue.isEmpty() && visited++ < MAX_PATH_VISITED) {
            var step = queue.poll();
            var pos = step.pos();
            double base = costs.getOrDefault(pos.asLong(), Double.MAX_VALUE);
            if (pos.equals(goal)) return rebuild(parents, start, goal);

            double dGoal = pos.distSqr(goal);
            if (dGoal < bestPartialDist) {
                bestPartialDist = dGoal;
                bestPartial = pos;
            }

            if (level.getBlockState(pos).is(GeneratedMod.SCAFFOLD.get()) || level.getBlockState(pos.below()).is(GeneratedMod.SCAFFOLD.get())) {
                for (int dy : new int[]{1, -1}) {
                    var vert = pos.offset(0, dy, 0);
                    if (walkable(level, vert)) {
                        double cost = base + 1.1;
                        long key = vert.asLong();
                        if (cost < costs.getOrDefault(key, Double.MAX_VALUE)) {
                            costs.put(key, cost);
                            parents.put(key, pos);
                            queue.add(new Step(vert, cost + Math.sqrt(vert.distSqr(goal))));
                        }
                    }
                }
            }

            for (var offset : STEPS) {
                boolean diagonal = offset[0] != 0 && offset[1] != 0;
                if (diagonal && (!open(level, pos.offset(offset[0], 0, 0)) || !open(level, pos.offset(0, 0, offset[1])))) continue;
                for (int dy = 1; dy >= -1; dy--) {
                    var next = pos.offset(offset[0], dy, offset[1]);
                    if (!walkable(level, next)) continue;
                    if (dy > 0 && !open(level, pos.above(2))) continue;
                    double cost = base + (diagonal ? 1.5 : 1.0) + (dy > 0 ? 1.0 : 0);
                    long key = next.asLong();
                    if (cost >= costs.getOrDefault(key, Double.MAX_VALUE)) continue;
                    costs.put(key, cost);
                    parents.put(key, pos);
                    queue.add(new Step(next, cost + Math.sqrt(next.distSqr(goal))));
                }
            }
        }
        return bestPartial.equals(start) ? null : rebuild(parents, start, bestPartial);
    }

    private static List<BlockPos> rebuild(Map<Long, BlockPos> parents, BlockPos start, BlockPos goal) {
        var path = new ArrayList<BlockPos>();
        BlockPos current = goal;
        for (int guard = 0; current != null && !current.equals(start) && guard < 4096; guard++) {
            path.add(current);
            current = parents.get(current.asLong());
        }
        Collections.reverse(path);
        return path;
    }

    private static boolean walkable(ServerLevel level, BlockPos pos) {
        return stands(level, pos);
    }

    private static void stepGrounded(ServerLevel level, Villager villager, double tx, double ty, double tz) {
        double dx = tx - villager.getX(), dz = tz - villager.getZ(), dy = ty - villager.getY();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 0.05 && Math.abs(dy) < 0.05) {
            villager.setPos(tx, ty, tz);
            return;
        }
        if (horizontal > 0.15) faceTowards(villager, dx, dz);

        BlockPos feet = villager.blockPosition();
        if (horizontal < 0.6 && (level.getBlockState(feet).is(GeneratedMod.SCAFFOLD.get())
                || level.getBlockState(feet.below()).is(GeneratedMod.SCAFFOLD.get()))) {
            double nextY = villager.getY() + Mth.clamp(dy, -CLIMB, CLIMB);
            villager.setPos(villager.getX() + dx * 0.4, nextY, villager.getZ() + dz * 0.4);
            return;
        }

        double stepX = horizontal > 1e-4 ? dx / horizontal * Math.min(WALK, horizontal) : 0;
        double stepZ = horizontal > 1e-4 ? dz / horizontal * Math.min(WALK, horizontal) : 0;
        var box = villager.getBoundingBox();

        if (dy > 0.1 && !level.noCollision(box.move(stepX, 0, stepZ)) && level.noCollision(box.move(stepX, 1.05, stepZ))) {
            villager.setPos(villager.getX() + stepX, Math.min(ty, villager.getY() + 0.5), villager.getZ() + stepZ);
            return;
        }
        if (level.noCollision(box.move(stepX, 0, stepZ))) {
            double nextY = villager.getY();
            if (Math.abs(dy) <= 0.35 && horizontal <= 0.6) nextY = ty;
            villager.setPos(villager.getX() + stepX, nextY, villager.getZ() + stepZ);
            return;
        }
        if (level.noCollision(box.move(stepX, 0, 0))) {
            villager.setPos(villager.getX() + stepX, villager.getY(), villager.getZ());
        } else if (level.noCollision(box.move(0, 0, stepZ))) {
            villager.setPos(villager.getX(), villager.getY(), villager.getZ() + stepZ);
        }
    }

    private static void face(Worker worker, BlockPos pos) {
        var villager = worker.villager;
        faceTowards(villager, pos.getX() + 0.5 - villager.getX(), pos.getZ() + 0.5 - villager.getZ());
        villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    private static void faceTowards(Villager villager, double dx, double dz) {
        float yaw = (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        villager.setYRot(yaw);
        villager.yBodyRot = yaw;
        villager.yHeadRot = yaw;
    }

    private static boolean inReach(Worker worker, BlockPos pos) {
        double reach = REACH + 0.35;
        return worker.villager.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= reach * reach;
    }

    private Outcome build(ServerLevel level, ServerPlayer owner, Job job, Worker worker, Cell cell) {
        BlockPos pos = cell.pos();
        BlockState state = cell.state();
        if (!level.isLoaded(pos)) return new Outcome("unloaded", false);
        var current = level.getBlockState(pos);
        if (current == state) return Outcome.READY;

        if (current.is(GeneratedMod.SCAFFOLD.get()) && job.scaffolds.remove(pos)) {
            job.scaffoldOriginals.remove(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            current = level.getBlockState(pos);
        }
        if (!current.isAir() && !current.canBeReplaced()) {
            return new Outcome("occupied", false);
        }
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(owner, pos)) {
            return new Outcome("protected", false);
        }
        if (!state.canSurvive(level, pos)) {
            return new Outcome("support", false);
        }
        if (!level.isUnobstructed(state, pos, CollisionContext.empty())) {
            for (var other : job.workers) {
                if (other != worker && other.villager.getBoundingBox().intersects(new AABB(pos))) {
                    other.standing = null;
                    other.path.clear();
                    return new Outcome("occupied_worker", false);
                }
            }
            return new Outcome("support", false);
        }

        Item item = state.getBlock().asItem();
        boolean creative = owner.getAbilities().instabuild;
        if (!creative && !worker.consumeOne(item)) {
            return new Outcome("materials", false);
        }

        String reason = place(level, owner, pos, state);
        if (reason != null) {
            if (!creative) worker.insert(new ItemStack(item, 1));
            return new Outcome(reason, false);
        }
        worker.villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        worker.villager.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, pos, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.7f, 0.85f + level.random.nextFloat() * 0.3f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.28, 0.28, 0.28, 0.02);
        return Outcome.PLACED;
    }

    private static String place(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state) {
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos, Block.UPDATE_ALL);
        if (level.captureBlockSnapshots) return "protected";
        int start = level.capturedBlockSnapshots.size();
        boolean staged;
        level.captureBlockSnapshots = true;
        try {
            staged = level.setBlock(pos, state, Block.UPDATE_ALL);
        } finally {
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.subList(start, level.capturedBlockSnapshots.size()).clear();
        }
        if (!staged) return "support";
        boolean denied = EventHooks.onBlockPlace(owner, snapshot, Direction.UP);
        if (denied) {
            level.restoringBlockSnapshots = true;
            try {
                snapshot.restore();
            } finally {
                level.restoringBlockSnapshots = false;
            }
            return "protected";
        }
        var actual = level.getBlockState(pos);
        if (actual.is(state.getBlock())) {
            actual.onPlace(level, pos, snapshot.getState(), false);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), snapshot.getState(), actual, Block.UPDATE_ALL, 512);
        }
        return null;
    }

    private static int fee(int amount) {
        return (amount + 15) / 16;
    }

    private void finish(ServerLevel level, ServerPlayer p, UUID ownerId, Job job, String reason) {
        clearWorkers(level, p, job);
        clearScaffolds(level, job);
        jobs.remove(ownerId);
        setDirty();
        int charge = Math.min(job.escrow, fee(job.done));
        int refundTotal = Math.max(0, job.escrow - charge);
        for (int refund = refundTotal; refund > 0; refund -= 64) {
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, refund)));
        }
        PacketDistributor.sendToPlayer(p, new Wire.Status(false, job.total - job.cells.size(), job.total, charge, job.crew, job.time, reason));
        p.displayClientMessage(GeneratedMod.text("settled", charge, refundTotal), false);
    }

    private static void respond(ServerPlayer p, Job job, String reason) {
        PacketDistributor.sendToPlayer(
                p,
                job == null
                        ? new Wire.Status(false, 0, 0, 0, 0, 0, reason)
                        : new Wire.Status(true, job.total - job.cells.size(), job.total, job.escrow, job.crew, job.time, job.reason)
        );
    }

    static void workerLoaded(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide() && e.loadedFromDisk() && e.getEntity().getTags().contains(GeneratedMod.WORKER_TAG)) {
            e.setCanceled(true);
        }
    }

    static void resetUploads(PlayerEvent.PlayerLoggedOutEvent e) {
        UPLOADS.remove(e.getEntity());
    }

    private static BuildOffice load(CompoundTag tag, HolderLookup.Provider access) {
        var office = new BuildOffice();
        var lookup = access.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        for (Tag t : tag.getList("Orders", Tag.TAG_COMPOUND)) {
            var n = (CompoundTag) t;
            var job = new Job(BlockPos.of(n.getLong("Origin")), n.getInt("Mode"), n.getInt("Crew"), n.getInt("Time"));
            job.total = n.getInt("Total");
            job.done = n.getInt("Done");
            job.escrow = n.getInt("Escrow");
            if (n.hasUUID("Contractor")) job.contractor = n.getUUID("Contractor");
            if (n.getBoolean("HasSavedState")) {
                job.hasSavedState = true;
                if (n.contains("SavedNameJson", Tag.TAG_STRING)) job.savedNameJson = n.getString("SavedNameJson");
                job.savedNameVisible = n.getBoolean("SavedNameVisible");
                job.savedNoAi = n.getBoolean("SavedNoAi");
                job.savedGravity = n.getBoolean("SavedGravity");
            }
            for (Tag v : n.getList("Cells", Tag.TAG_COMPOUND)) {
                var c = (CompoundTag) v;
                var state = NbtUtils.readBlockState(lookup, c.getCompound("State"));
                if (!state.isAir()) job.addCell(new Cell(BlockPos.of(c.getLong("Pos")), state));
            }
            for (long pos : n.getLongArray("Scaffolds")) job.scaffolds.add(BlockPos.of(pos));
            office.jobs.put(n.getUUID("Owner"), job);
        }
        return office;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider access) {
        var orders = new ListTag();
        jobs.forEach((id, job) -> {
            var n = new CompoundTag();
            n.putUUID("Owner", id);
            n.putLong("Origin", job.origin.asLong());
            if (job.contractor != null) n.putUUID("Contractor", job.contractor);
            n.putInt("Mode", job.mode);
            n.putInt("Crew", job.crew);
            n.putInt("Time", job.time);
            n.putInt("Total", job.total);
            n.putInt("Done", job.done);
            n.putInt("Escrow", job.escrow);
            if (job.hasSavedState) {
                n.putBoolean("HasSavedState", true);
                if (job.savedNameJson != null) n.putString("SavedNameJson", job.savedNameJson);
                n.putBoolean("SavedNameVisible", job.savedNameVisible);
                n.putBoolean("SavedNoAi", job.savedNoAi);
                n.putBoolean("SavedGravity", job.savedGravity);
            }
            var cells = new ListTag();
            for (var c : job.cells) {
                var t = new CompoundTag();
                t.putLong("Pos", c.pos.asLong());
                t.put("State", NbtUtils.writeBlockState(c.state));
                cells.add(t);
            }
            n.put("Cells", cells);
            long[] scaffolds = new long[job.scaffolds.size()];
            int index = 0;
            for (var pos : job.scaffolds) scaffolds[index++] = pos.asLong();
            n.putLongArray("Scaffolds", scaffolds);
            orders.add(n);
        });
        tag.put("Orders", orders);
        return tag;
    }
}

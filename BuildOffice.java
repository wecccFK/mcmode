package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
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
        for (var pos : BlockPos.betweenClosed(new BlockPos(-8,-8,-8), new BlockPos(8,8,8))) {
            if (pos.distSqr(BlockPos.ZERO) <= 64) SUPPLY_OFFSETS.add(pos.immutable());
        }
        SUPPLY_OFFSETS.sort(Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
    }
    /** Eye to block centre: an arm's reach, roughly 4 blocks. */
    private static final double REACH = 4.4;
    /** Blocks a builder walks per server tick. */
    private static final double WALK = 0.3;
    /** Tallest temporary scaffold column a single builder may raise. */
    private static final int MAX_TOWER = 40;
    /** Hard cap on temporary scaffold blocks kept per commission. */
    private static final int MAX_SCAFFOLD = 96;
    private static final int SKIP_TICKS = 60;
    /** Walkable neighbours for the builder's own little path search. */
    private static final int[][] STEPS = {{1,0},{0,1},{-1,0},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};

    private final Map<UUID, Job> jobs = new HashMap<>();
    private static BuildOffice get(ServerLevel level) { return level.getDataStorage().computeIfAbsent(FACTORY, GeneratedMod.MOD_ID + "_office"); }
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
        int crew, time, total, done, escrow, cursor;
        final List<Cell> cells = new ArrayList<>();
        final Map<Item, Long> missingUntil = new IdentityHashMap<>();
        final Map<Long, Long> skipUntil = new HashMap<>();
        final Map<Item, Source> supplyCache = new HashMap<>();
        final List<Worker> workers = new ArrayList<>();
        final Set<BlockPos> scaffolds = new LinkedHashSet<>();
        long supplyTick = -1;
        String reason = "working";
        Job(BlockPos origin, int mode, int crew, int time) {
            this.origin = origin; this.mode = mode; this.crew = crew; this.time = time;
        }
    }
    /** One builder: a hired villager, or the villager that took the contract. */
    private static final class Worker {
        final Villager villager;
        final boolean temporary;
        Cell target;
        BlockPos standing;
        int cooldown, stall;
        final List<BlockPos> path = new ArrayList<>();
        int pathIndex;
        long nextPath;
        boolean taken;
        net.minecraft.network.chat.Component savedName;
        boolean savedNameVisible, savedNoAi, savedGravity;
        Worker(Villager villager, boolean temporary) { this.villager = villager; this.temporary = temporary; }
    }

    static void action(ServerPlayer p, Wire.Action msg) {
        var level = p.serverLevel(); var office = get(level); var job = office.jobs.get(p.getUUID());
        switch (msg.kind()) {
            case Wire.STATUS -> respond(p, job, "idle");
            case Wire.SETTINGS -> {
                if (job != null && settings(msg)) {
                    job.crew = msg.crew(); job.time = msg.timeMultiplier();
                    office.setDirty();
                }
                respond(p, job, "idle");
            }
            case Wire.CANCEL -> {
                UPLOADS.remove(p);
                if (job != null) office.finish(level, p, job, "cancelled"); else respond(p, null, "idle");
            }
            case Wire.START -> {
                var current = UPLOADS.get(p);
                if (current != null && level.getGameTime() - current.opened < 200) return;
                if (job != null) { respond(p, job, "working"); return; }
                if (!p.isAlive() || p.isSpectator() || !hasPlanner(p) || !settings(msg) || msg.total() < 1 || msg.total() > Wire.MAX_CELLS || !validSource(p, msg)) {
                    respond(p, null, "invalid_source"); return;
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
        return msg.crew() >= 1 && msg.crew() <= 8 && (msg.timeMultiplier() == 1 || msg.timeMultiplier() == 2 || msg.timeMultiplier() == 4);
    }
    private static BlockPos source(ServerLevel level, Wire.Action msg) {
        if (msg.mode() == 1) return msg.origin();
        if (msg.mode() == 2 && level.getEntity(msg.villager()) instanceof Villager v && v.isAlive() && !v.getTags().contains(GeneratedMod.WORKER_TAG)) return v.blockPosition();
        return null;
    }
    private static boolean validSource(ServerPlayer p, Wire.Action msg) {
        var level = p.serverLevel(); var origin = source(level,msg);
        return origin != null && origin.distToCenterSqr(p.getX(), p.getY(), p.getZ()) <= 64 && level.isLoaded(origin) && level.mayInteract(p,origin)
                && (msg.mode() == 2 || level.getBlockState(origin).is(GeneratedMod.STATION.get()));
    }

    static void batch(ServerPlayer p, Wire.Batch msg) {
        var upload = UPLOADS.get(p);
        if (upload == null) return;
        var level = p.serverLevel(); var req = upload.action;
        if (level != upload.level || level.getGameTime() - upload.opened >= 200 || upload.cells.size() + msg.positions().length > req.total()) {
            UPLOADS.remove(p); respond(p, null, "invalid_plan"); return;
        }
        for (int i=0; i<msg.positions().length; i++) {
            var pos = BlockPos.of(msg.positions()[i]);
            int stateId = msg.states()[i];
            if (stateId <= 0 || stateId >= Block.BLOCK_STATE_REGISTRY.size() || !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || Math.abs(pos.getX()-req.origin().getX()) > 96 || Math.abs(pos.getY()-req.origin().getY()) > 96 || Math.abs(pos.getZ()-req.origin().getZ()) > 96
                    || upload.cells.putIfAbsent(pos, Block.stateById(stateId)) != null) {
                UPLOADS.remove(p); respond(p,null,"invalid_plan"); return;
            }
        }
        if (upload.cells.size() != req.total()) return;
        UPLOADS.remove(p);
        if (!hasPlanner(p) || !validSource(p, req)) { respond(p,null,"invalid_source"); return; }
        var origin = source(level,req);
        if (req.mode()==2 && origin.distSqr(req.origin())>16) { respond(p,null,"invalid_source"); return; }
        var job = new Job(origin, req.mode(), req.crew(), req.timeMultiplier());
        if (req.mode()==2 && level.getEntity(req.villager()) instanceof Villager v) job.contractor=v.getUUID();
        int minX=Integer.MAX_VALUE, minY=minX, minZ=minX, maxX=Integer.MIN_VALUE, maxY=maxX, maxZ=maxX;
        for (var entry : upload.cells.entrySet()) {
            var pos = entry.getKey(); var state = entry.getValue();
            minX=Math.min(minX,pos.getX()); maxX=Math.max(maxX,pos.getX());
            minY=Math.min(minY,pos.getY()); maxY=Math.max(maxY,pos.getY());
            minZ=Math.min(minZ,pos.getZ()); maxZ=Math.max(maxZ,pos.getZ());
            if (level.isLoaded(pos) && level.getBlockState(pos) == state) continue;
            if (!canContract(state)) { respond(p,null,"manual_only"); return; }
            job.cells.add(new Cell(pos,state));
        }
        if (maxX-minX >= 64 || maxY-minY >= 64 || maxZ-minZ >= 64 || job.cells.isEmpty()) { respond(p,null,job.cells.isEmpty()?"complete":"invalid_plan"); return; }
        job.cells.sort(Comparator.comparingInt((Cell c) -> c.pos.getY()).thenComparingDouble(c -> c.pos.distSqr(origin)));
        job.total = job.cells.size(); job.escrow = fee(job.total);
        if (!p.getAbilities().instabuild) {
            int count = 0;
            for (int slot=0; slot<36; slot++) {
                var stack=p.getInventory().getItem(slot); if (stack.is(Items.EMERALD)) count+=stack.getCount();
            }
            if (count < job.escrow) { respond(p,null,"emeralds"); return; }
            for (int slot=0,left=job.escrow; slot<36 && left>0; slot++) {
                var stack=p.getInventory().getItem(slot);
                if (stack.is(Items.EMERALD)) { int take=Math.min(left,stack.getCount()); stack.shrink(take); left-=take; }
            }
            p.getInventory().setChanged();
        } else job.escrow=0;
        var office=get(level); office.jobs.put(p.getUUID(),job); office.setDirty(); respond(p,job,"working");
    }

    static boolean canContract(BlockState state) {
        // Only states that can represent one independently placeable item. Never copy inventories, liquids or multipart states.
        return !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty() && state.getDestroySpeed(null, BlockPos.ZERO) >= 0
                && state.getBlock().asItem() instanceof net.minecraft.world.item.BlockItem item && item.getBlock() == state.getBlock()
                && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !state.hasProperty(BlockStateProperties.BED_PART)
                && !state.hasProperty(BlockStateProperties.EXTENDED) && !state.hasProperty(BlockStateProperties.POWERED)
                && !state.hasProperty(BlockStateProperties.LIT) && !state.hasProperty(BlockStateProperties.LEVEL_CAULDRON)
                && !state.hasProperty(BlockStateProperties.CANDLES) && !state.hasProperty(BlockStateProperties.EGGS)
                && !state.hasProperty(BlockStateProperties.LAYERS) && !state.hasProperty(BlockStateProperties.PICKLES)
                && !(state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE);
    }

    static void tick(ServerTickEvent.Post event) {
        for (var level : event.getServer().getAllLevels()) {
            if (level.tickRateManager().isFrozen()) continue;
            var office = get(level);
            for (var entry : List.copyOf(office.jobs.entrySet())) {
                var p = event.getServer().getPlayerList().getPlayer(entry.getKey()); var job = entry.getValue();
                if (p == null || p.serverLevel()!=level || p.isSpectator() || !p.isAlive() || job.origin.distToCenterSqr(p.getX(),p.getY(),p.getZ()) > 128*128) {
                    clearWorkers(level, job); continue;
                }
                if (!level.isLoaded(job.origin)) { job.reason="unloaded"; clearWorkers(level, job); }
                else if (job.mode==1 && !level.getBlockState(job.origin).is(GeneratedMod.STATION.get())) { job.reason="station_missing"; clearWorkers(level, job); }
                else if (job.mode==2 && (job.contractor==null || !(level.getEntity(job.contractor) instanceof Villager v && v.isAlive()))) {
                    job.reason="villager_missing";
                } else {
                    syncWorkers(level, job);
                    office.crewTick(level, p, job);
                }
                if (office.jobs.containsKey(p.getUUID()) && level.getGameTime()%20==0) respond(p,job,"working");
            }
        }
    }

    /** Makes sure exactly the wanted crew is on site: extra builders leave, missing ones are hired. */
    private static void syncWorkers(ServerLevel level, Job job) {
        for (var it = job.workers.iterator(); it.hasNext();) {
            var worker = it.next();
            if (!worker.villager.isAlive() || worker.villager.isRemoved()) { release(level, worker); it.remove(); }
        }
        if (job.mode == 2) {
            var entity = job.contractor == null ? null : level.getEntity(job.contractor);
            if (!(entity instanceof Villager villager) || !villager.isAlive()) return;
            Worker worker = job.workers.isEmpty() ? null : job.workers.getFirst();
            if (worker == null || worker.villager != villager) {
                if (worker != null) release(level, worker);
                job.workers.clear();
                worker = new Worker(villager, false);
                job.workers.add(worker);
            }
            control(worker);
            return;
        }
        while (job.workers.size() > job.crew) release(level, job.workers.removeLast());
        if (job.workers.size() < job.crew && level.getGameTime() % 10 == 0) {
            for (int i = job.workers.size(); i < job.crew; i++) {
                var worker = EntityType.VILLAGER.create(level); if (worker == null) break;
                var direction = Direction.Plane.HORIZONTAL.getRandomDirection(level.random);
                var pos = job.origin.relative(direction, 1 + i / 4).above();
                worker.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
                if (!level.noCollision(worker)) { worker.discard(); continue; }
                worker.addTag(GeneratedMod.WORKER_TAG);
                if (level.addFreshEntity(worker)) job.workers.add(new Worker(worker, true));
            }
        }
        for (var worker : job.workers) control(worker);
    }
    private static void control(Worker worker) {
        var villager = worker.villager;
        if (!worker.taken) {
            worker.savedName = villager.getCustomName();
            worker.savedNameVisible = villager.isCustomNameVisible();
            worker.savedNoAi = villager.isNoAi();
            worker.savedGravity = villager.isNoGravity();
            worker.taken = true;
        }
        villager.setNoAi(true);
        villager.setNoGravity(true);
        villager.setPersistenceRequired();
        if (worker.temporary) villager.setInvulnerable(true);
        villager.setCustomName(GeneratedMod.text("worker"));
        villager.setCustomNameVisible(true);
    }
    private static void release(ServerLevel level, Worker worker) {
        if (worker.temporary) { worker.villager.discard(); return; }
        worker.villager.setCustomName(worker.savedName);
        worker.villager.setCustomNameVisible(worker.savedNameVisible);
        worker.villager.setNoAi(worker.savedNoAi);
        worker.villager.setNoGravity(worker.savedGravity);
    }
    private static void clearWorkers(ServerLevel level, Job job) {
        for (var worker : job.workers) release(level, worker);
        job.workers.clear();
    }

    /** Every tick: each builder walks to its block, swings once it can reach it, then places it. */
    private void crewTick(ServerLevel level, ServerPlayer owner, Job job) {
        if (job.workers.isEmpty()) return;
        if (job.cells.isEmpty()) { finish(level, owner, job, "complete"); return; }
        long now = level.getGameTime();
        var claimed = new HashSet<Long>();
        for (var worker : job.workers) if (worker.target != null) claimed.add(worker.target.pos().asLong());
        for (var worker : job.workers) {
            if (!worker.villager.isAlive()) continue;
            if (worker.target == null) {
                worker.target = pick(job, worker, claimed, now);
                worker.standing = null;
                worker.cooldown = 0;
                if (worker.target == null) continue;
                claimed.add(worker.target.pos().asLong());
            }
            if (worker.standing == null) {
                var standing = findStanding(level, owner, job, worker);
                if (standing == null) {
                    job.reason = "support";
                    skip(job, worker.target.pos(), now);
                    worker.target = null;
                    continue;
                }
                worker.standing = standing;
                worker.path.clear();
                worker.pathIndex = 0;
                worker.nextPath = 0;
            }
            if (worker.path.isEmpty() && now >= worker.nextPath) planPath(level, worker, now);
            follow(level, worker);
            var cell = worker.target;
            if (!inReach(worker, cell.pos())) {
                if (++worker.stall > 240) { skip(job, cell.pos(), now); worker.target = null; worker.stall = 0; }
                else if (worker.stall % 60 == 0) worker.path.clear();
                continue;
            }
            worker.stall = 0;
            face(worker, cell.pos());
            if (now % 6 == 0) worker.villager.swing(InteractionHand.MAIN_HAND);
            if (worker.cooldown > 0) { worker.cooldown--; continue; }
            var outcome = build(level, owner, job, worker, cell);
            worker.target = null;
            worker.standing = null;
            if (outcome.reason() == null) {
                job.cells.remove(cell);
                if (job.cursor > 0) job.cursor = Math.min(job.cursor, Math.max(0, job.cells.size()-1));
                if (outcome.placed()) job.done++;
                job.reason = "working";
                // A hired crew works in parallel; a villager contract gets a shorter pause per extra hired hand.
                worker.cooldown = job.mode == 2 ? Math.max(1, 10 * job.time / Math.max(1, job.crew)) : 10 * job.time;
                setDirty();
            } else {
                job.reason = outcome.reason();
                skip(job, cell.pos(), now);
            }
        }
        cleanupScaffolds(level, job);
        if (job.cells.isEmpty()) finish(level, owner, job, "complete");
    }

    private static Cell pick(Job job, Worker worker, Set<Long> claimed, long now) {
        int size = job.cells.size();
        if (size == 0) return null;
        int start = Math.min(job.cursor, size - 1);
        Cell best = null; double bestCost = Double.MAX_VALUE;
        for (int i = 0; i < size; i++) {
            var cell = job.cells.get((start + i) % size);
            long key = cell.pos().asLong();
            if (claimed.contains(key) || job.skipUntil.getOrDefault(key, 0L) > now) continue;
            double cost = cell.pos().distToCenterSqr(worker.villager.getX(), worker.villager.getY(), worker.villager.getZ());
            if (cost < bestCost) { bestCost = cost; best = cell; }
            if (i >= 47 && best != null) break;
        }
        if (best == null) {
            for (var cell : job.cells) {
                long key = cell.pos().asLong();
                if (!claimed.contains(key) && job.skipUntil.getOrDefault(key, 0L) <= now) { best = cell; break; }
            }
        }
        return best;
    }
    private static void skip(Job job, BlockPos pos, long now) {
        if (job.skipUntil.size() > 8192) job.skipUntil.clear();
        job.skipUntil.put(pos.asLong(), now + SKIP_TICKS);
    }

    /** A spot a builder can stand on, from which the target is within arm's reach. Towers up when nothing is close. */
    private BlockPos findStanding(ServerLevel level, ServerPlayer owner, Job job, Worker worker) {
        var target = worker.target.pos();
        BlockPos best = null; double bestCost = Double.MAX_VALUE;
        for (int dy = -2; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                var spot = target.offset(dx, dy, dz);
                if (!stands(level, spot) || !reaches(spot, target)) continue;
                double cost = spot.distToCenterSqr(worker.villager.getX(), worker.villager.getY(), worker.villager.getZ());
                if (cost < bestCost) { bestCost = cost; best = spot; }
            }
        }
        if (best != null) return best;
        // Nothing to stand on nearby: raise a temporary scaffold column to the block's height.
        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                var spot = target.offset(dx, dy, dz);
                if (!free(level, spot) || !free(level, spot.above()) || !reaches(spot, target)) continue;
                int drop = 0; var ground = spot.below();
                while (drop < MAX_TOWER && level.isLoaded(ground) && free(level, ground) && level.getBlockState(ground).getFluidState().isEmpty()) {
                    ground = ground.below(); drop++;
                }
                if (drop == 0 || drop >= MAX_TOWER || !level.isLoaded(ground)) continue;
                if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) continue;
                if (job.scaffolds.size() + drop > MAX_SCAFFOLD) continue;
                double cost = spot.distToCenterSqr(worker.villager.getX(), worker.villager.getY(), worker.villager.getZ()) + drop * 16 + (dy == 0 ? 0 : 8);
                if (cost < bestCost) { bestCost = cost; best = spot; }
            }
        }
        if (best == null) return null;
        if (!level.mayInteract(owner, best)) return null;
        raiseTower(level, worker, job, best);
        return best;
    }
    private static boolean stands(ServerLevel level, BlockPos spot) {
        if (!level.isLoaded(spot) || !open(level, spot) || !open(level, spot.above())) return false;
        var floor = level.getBlockState(spot.below());
        return floor.isFaceSturdy(level, spot.below(), Direction.UP) && floor.getFluidState().isEmpty();
    }
    /** Passable for a builder: nothing to bump into. */
    private static boolean open(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
    /** Empty enough to hold a temporary scaffold without eating decorations. */
    private static boolean free(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && (state.isAir() || state.canBeReplaced());
    }
    private static boolean reaches(BlockPos spot, BlockPos target) {
        double dx = spot.getX() + 0.5 - target.getX() - 0.5;
        double dy = spot.getY() + 1.66 - target.getY() - 0.5;
        double dz = spot.getZ() + 0.5 - target.getZ() - 0.5;
        return dx*dx + dy*dy + dz*dz <= REACH * REACH;
    }
    private void raiseTower(ServerLevel level, Worker worker, Job job, BlockPos spot) {
        var below = spot.below();
        var scaffold = GeneratedMod.SCAFFOLD.get().defaultBlockState();
        while (job.scaffolds.size() < MAX_SCAFFOLD && level.isLoaded(below) && free(level, below) && level.getBlockState(below).getFluidState().isEmpty()) {
            if (level.setBlock(below, scaffold, Block.UPDATE_ALL)) job.scaffolds.add(below.immutable());
            below = below.below();
        }
        job.scaffolds.removeIf(pos -> !level.getBlockState(pos).is(scaffold.getBlock()));
        setDirty();
    }
    private void cleanupScaffolds(ServerLevel level, Job job) {
        if (job.scaffolds.isEmpty()) return;
        var air = Blocks.AIR.defaultBlockState();
        for (var it = job.scaffolds.iterator(); it.hasNext();) {
            var pos = it.next();
            boolean needed = false;
            for (var worker : job.workers) {
                if (worker.villager.distanceToSqr(pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5) < 100) { needed = true; break; }
            }
            if (needed) continue;
            if (level.isLoaded(pos) && level.getBlockState(pos).is(GeneratedMod.SCAFFOLD.get())) level.setBlock(pos, air, Block.UPDATE_ALL);
            it.remove();
        }
        setDirty();
    }
    private void clearScaffolds(ServerLevel level, Job job) {
        var air = Blocks.AIR.defaultBlockState();
        for (var pos : job.scaffolds) {
            if (level.getBlockState(pos).is(GeneratedMod.SCAFFOLD.get())) level.setBlock(pos, air, Block.UPDATE_ALL);
        }
        job.scaffolds.clear();
    }

    /** Follows the walked-out path; a blocked builder steps up, so scaffold towers work like stairs. */
    private void follow(ServerLevel level, Worker worker) {
        var goal = worker.standing;
        if (goal == null) return;
        var villager = worker.villager;
        if (worker.path.isEmpty()) { stepTowards(level, villager, goal.getX()+0.5, goal.getY(), goal.getZ()+0.5); return; }
        int index = Math.min(worker.pathIndex, worker.path.size()-1);
        var waypoint = worker.path.get(index);
        double dx = waypoint.getX()+0.5 - villager.getX(), dz = waypoint.getZ()+0.5 - villager.getZ(), dy = waypoint.getY() - villager.getY();
        if (dx*dx + dz*dz < 0.2 && Math.abs(dy) < 0.8) {
            if (index+1 < worker.path.size()) { worker.pathIndex = index+1; return; }
            stepTowards(level, villager, goal.getX()+0.5, goal.getY(), goal.getZ()+0.5);
            return;
        }
        stepTowards(level, villager, waypoint.getX()+0.5, waypoint.getY(), waypoint.getZ()+0.5);
    }
    /** Plans a short block-to-block route around walls, doors and scaffold steps. */
    private void planPath(ServerLevel level, Worker worker, long now) {
        worker.nextPath = now + 40;
        worker.path.clear();
        worker.pathIndex = 0;
        var goal = worker.standing;
        if (goal == null) return;
        var from = worker.villager.blockPosition();
        if (from.distSqr(goal) <= 6) return;
        var path = findPath(level, from, goal);
        if (path != null && !path.isEmpty()) worker.path.addAll(path);
    }
    private List<BlockPos> findPath(ServerLevel level, BlockPos start, BlockPos goal) {
        if (!walkable(level, start) || !walkable(level, goal)) return null;
        var costs = new HashMap<Long, Double>();
        var parents = new HashMap<Long, BlockPos>();
        var queue = new PriorityQueue<Step>(Comparator.comparingDouble(Step::score));
        costs.put(start.asLong(), 0.0);
        queue.add(new Step(start, 0));
        int visited = 0;
        while (!queue.isEmpty() && visited++ < 320) {
            var step = queue.poll();
            var pos = step.pos();
            double base = costs.getOrDefault(pos.asLong(), Double.MAX_VALUE);
            if (pos.equals(goal)) return rebuild(parents, start, goal);
            for (var offset : STEPS) {
                boolean diagonal = offset[0] != 0 && offset[1] != 0;
                if (diagonal && (!walkable(level, pos.offset(offset[0], 0, 0)) || !walkable(level, pos.offset(0, 0, offset[1])))) continue;
                for (int dy = 1; dy >= -1; dy--) {
                    var next = pos.offset(offset[0], dy, offset[1]);
                    if (!walkable(level, next)) continue;
                    if (dy > 0 && !free(level, pos.above(2))) continue;
                    double cost = base + (diagonal ? 1.5 : 1.0) + (dy > 0 ? 1.0 : 0);
                    long key = next.asLong();
                    if (cost >= costs.getOrDefault(key, Double.MAX_VALUE)) continue;
                    costs.put(key, cost);
                    parents.put(key, pos);
                    queue.add(new Step(next, cost + Math.sqrt(next.distSqr(goal))));
                }
            }
        }
        return null;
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
    /** Moves toward a point; climbs straight up when the way is blocked and the goal is above. */
    private static void stepTowards(ServerLevel level, Villager villager, double tx, double ty, double tz) {
        double dx = tx - villager.getX(), dz = tz - villager.getZ(), dy = ty - villager.getY();
        double horizontal = Math.sqrt(dx*dx + dz*dz);
        if (horizontal < 0.05 && Math.abs(dy) < 0.05) { villager.setPos(tx, ty, tz); return; }
        if (horizontal > 0.2) faceTowards(villager, dx, dz);
        double stepX = horizontal > 1e-4 ? dx / horizontal * Math.min(WALK, horizontal) : 0;
        double stepZ = horizontal > 1e-4 ? dz / horizontal * Math.min(WALK, horizontal) : 0;
        var box = villager.getBoundingBox();
        if (horizontal > 0.2 && !level.noCollision(box.move(stepX, 0, stepZ))) {
            if (dy > 0.2 && level.noCollision(box.move(0, Math.min(0.4, dy), 0))) { villager.setPos(villager.getX(), villager.getY() + Math.min(0.4, dy), villager.getZ()); return; }
            if (level.noCollision(box.move(stepX, 0, 0))) { villager.setPos(villager.getX() + stepX, villager.getY(), villager.getZ()); return; }
            if (level.noCollision(box.move(0, 0, stepZ))) { villager.setPos(villager.getX(), villager.getY(), villager.getZ() + stepZ); return; }
            if (dy > 0.2 && level.noCollision(box.move(0, 0.4, 0))) villager.setPos(villager.getX(), villager.getY() + 0.4, villager.getZ());
            return;
        }
        double y = villager.getY();
        if (horizontal <= 0.4 && Math.abs(dy) > 0.05) y += Math.signum(dy) * Math.min(0.3, Math.abs(dy));
        villager.setPos(villager.getX() + stepX, y, villager.getZ() + stepZ);
    }
    private static void face(Worker worker, BlockPos pos) {
        var villager = worker.villager;
        faceTowards(villager, pos.getX() + 0.5 - villager.getX(), pos.getZ() + 0.5 - villager.getZ());
        villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }
    private static void faceTowards(Villager villager, double dx, double dz) {
        float yaw = (float)(Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        villager.setYRot(yaw);
        villager.yBodyRot = yaw;
        villager.yHeadRot = yaw;
    }
    private static boolean inReach(Worker worker, BlockPos pos) {
        double reach = REACH + 0.35;
        return worker.villager.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= reach * reach;
    }

    private Outcome build(ServerLevel level, ServerPlayer owner, Job job, Worker worker, Cell cell) {
        BlockPos pos = cell.pos(); BlockState state = cell.state();
        if (!level.isLoaded(pos)) return new Outcome("unloaded", false);
        var current = level.getBlockState(pos);
        if (current == state) return Outcome.READY;
        if (current.is(GeneratedMod.SCAFFOLD.get()) && job.scaffolds.remove(pos)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            current = level.getBlockState(pos);
        }
        if (!current.isAir()) return new Outcome("occupied", false);
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(owner,pos)) return new Outcome("protected", false);
        if (!state.canSurvive(level,pos) || !level.isUnobstructed(state,pos,CollisionContext.empty())) return new Outcome("support", false);
        Item item = state.getBlock().asItem();
        Source source = null;
        ItemStack taken = ItemStack.EMPTY;
        if (!owner.getAbilities().instabuild) {
            if (job.missingUntil.getOrDefault(item,0L) > level.getGameTime()) return new Outcome("materials", false);
            if (job.supplyTick != level.getGameTime()) { job.supplyCache.clear(); job.supplyTick = level.getGameTime(); }
            source = job.supplyCache.get(item);
            if (source == null) { source = find(level, owner, job.origin, item); if (source != null) job.supplyCache.put(item, source); }
            if (source != null) taken = source.handler.extractItem(source.slot, 1, false);
            if (!taken.is(item)) {
                if (source != null) { refund(owner, source, taken); job.supplyCache.remove(item); }
                job.missingUntil.put(item, level.getGameTime()+20);
                return new Outcome("materials", false);
            }
            job.missingUntil.remove(item);
        }
        String reason = place(level, owner, pos, state);
        if (reason != null) { if (source != null) refund(owner, source, taken); return new Outcome(reason, false); }
        worker.villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        worker.villager.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, pos, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.7f, 0.85f + level.random.nextFloat() * 0.3f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5, 4, 0.28, 0.28, 0.28, 0.02);
        return Outcome.PLACED;
    }

    private static String place(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state) {
        var snapshot=BlockSnapshot.create(level.dimension(),level,pos,Block.UPDATE_ALL);
        // Stage placement with notifications deferred, as a normal NeoForge item placement does.
        if (level.captureBlockSnapshots) return "protected";
        int start=level.capturedBlockSnapshots.size();
        boolean staged;
        level.captureBlockSnapshots=true;
        try { staged=level.setBlock(pos,state,Block.UPDATE_ALL); }
        finally {
            level.captureBlockSnapshots=false;
            level.capturedBlockSnapshots.subList(start,level.capturedBlockSnapshots.size()).clear();
        }
        if (!staged) return "support";
        boolean denied=EventHooks.onBlockPlace(owner,snapshot,Direction.UP);
        if (denied) {
            level.restoringBlockSnapshots=true;
            try { snapshot.restore(); }
            finally { level.restoringBlockSnapshots=false; }
            return "protected";
        }
        var actual=level.getBlockState(pos);
        if (actual.is(state.getBlock())) {
            actual.onPlace(level,pos,snapshot.getState(),false);
            level.markAndNotifyBlock(pos,level.getChunkAt(pos),snapshot.getState(),actual,Block.UPDATE_ALL,512);
        }
        // A committed placement may subsequently move (for example, a gravity block).
        return null;
    }

    private static Source find(ServerLevel level, ServerPlayer owner, BlockPos origin, Item item) {
        Direction[] sides={null,Direction.UP,Direction.DOWN,Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
        for (var off : SUPPLY_OFFSETS) {
            var pos=origin.offset(off);
            if (!level.isLoaded(pos) || !level.mayInteract(owner,pos) || level.getBlockState(pos).isAir()) continue;
            for (var side : sides) {
                IItemHandler handler=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,side);
                if (handler==null) continue;
                int size=handler.getSlots();
                for (int slot=0;slot<size;slot++) {
                    if (handler.getStackInSlot(slot).is(item) && handler.extractItem(slot,1,true).is(item)) return new Source(pos,side,slot,handler);
                }
            }
        }
        return null;
    }
    private static void refund(ServerPlayer p, Source s, ItemStack stack) {
        if (stack.isEmpty()) return;
        var rest=s.handler.insertItem(s.slot,stack,false);
        if (!rest.isEmpty()) p.getInventory().placeItemBackInInventory(rest);
    }
    private static int fee(int amount) { return (amount+15)/16; }
    private void finish(ServerLevel level, ServerPlayer p, Job job, String reason) {
        clearWorkers(level, job);
        clearScaffolds(level, job);
        jobs.remove(p.getUUID()); setDirty();
        int charge=Math.min(job.escrow, fee(job.done));
        for (int refund=job.escrow-charge; refund>0; refund-=64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD,Math.min(64,refund)));
        PacketDistributor.sendToPlayer(p,new Wire.Status(false,job.total-job.cells.size(),job.total,charge,job.crew,job.time,reason));
        p.displayClientMessage(GeneratedMod.text("settled",charge,job.escrow-charge),false);
    }
    private static void respond(ServerPlayer p, Job job, String reason) {
        PacketDistributor.sendToPlayer(p,job==null ? new Wire.Status(false,0,0,0,0,0,reason)
                : new Wire.Status(true,job.total-job.cells.size(),job.total,job.escrow,job.crew,job.time,job.reason));
    }

    static void workerLoaded(EntityJoinLevelEvent e) { if (!e.getLevel().isClientSide() && e.loadedFromDisk() && e.getEntity().getTags().contains(GeneratedMod.WORKER_TAG)) e.setCanceled(true); }
    static void resetUploads(PlayerEvent.PlayerLoggedOutEvent e) { UPLOADS.remove(e.getEntity()); }

    private static BuildOffice load(CompoundTag tag, HolderLookup.Provider access) {
        var office=new BuildOffice();
        var lookup=access.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        for (Tag t:tag.getList("Orders",Tag.TAG_COMPOUND)) {
            var n=(CompoundTag)t;
            var job=new Job(BlockPos.of(n.getLong("Origin")),n.getInt("Mode"),n.getInt("Crew"),n.getInt("Time"));
            job.total=n.getInt("Total"); job.done=n.getInt("Done"); job.escrow=n.getInt("Escrow");
            if(n.hasUUID("Contractor")) job.contractor=n.getUUID("Contractor");
            for (Tag v:n.getList("Cells",Tag.TAG_COMPOUND)) {
                var c=(CompoundTag)v; var state=NbtUtils.readBlockState(lookup,c.getCompound("State"));
                if (!state.isAir()) job.cells.add(new Cell(BlockPos.of(c.getLong("Pos")),state));
            }
            for (long pos : n.getLongArray("Scaffolds")) job.scaffolds.add(BlockPos.of(pos));
            office.jobs.put(n.getUUID("Owner"),job);
        }
        return office;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider access) {
        var orders=new ListTag();
        jobs.forEach((id,job) -> {
            var n=new CompoundTag(); n.putUUID("Owner",id); n.putLong("Origin",job.origin.asLong());
            if(job.contractor!=null) n.putUUID("Contractor",job.contractor);
            n.putInt("Mode",job.mode); n.putInt("Crew",job.crew); n.putInt("Time",job.time); n.putInt("Total",job.total); n.putInt("Done",job.done); n.putInt("Escrow",job.escrow);
            var cells=new ListTag();
            for (var c:job.cells) { var t=new CompoundTag(); t.putLong("Pos",c.pos.asLong()); t.put("State",NbtUtils.writeBlockState(c.state)); cells.add(t); }
            n.put("Cells",cells);
            long[] scaffolds=new long[job.scaffolds.size()]; int index=0;
            for (var pos:job.scaffolds) scaffolds[index++]=pos.asLong();
            n.putLongArray("Scaffolds",scaffolds);
            orders.add(n);
        });
        tag.put("Orders",orders); return tag;
    }
}

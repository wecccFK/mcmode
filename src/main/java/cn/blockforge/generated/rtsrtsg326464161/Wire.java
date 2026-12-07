package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class Wire {
    public static final int MAX_CELLS = 32768;
    public static final int BATCH = 512;
    public static final int START = 0, SETTINGS = 1, CANCEL = 2, STATUS = 3;

    public static Consumer<Open> clientOpen = p -> {};
    public static Consumer<Status> clientStatus = p -> {};
    public static Consumer<OpenNaming> clientOpenNaming = p -> {};
    public static Consumer<OpenTutorial> clientOpenTutorial = p -> {};

    public record WarehouseOption(BlockPos pos, String label) {}

    public record Open(
            int mode,
            BlockPos origin,
            int villager,
            String workshopName,
            String linkedWarehouse,
            List<WarehouseOption> options
    ) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(GeneratedMod.id("open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeByte(p.mode);
                    b.writeBlockPos(p.origin);
                    b.writeVarInt(p.villager);
                    b.writeUtf(p.workshopName == null ? "" : p.workshopName, 64);
                    b.writeUtf(p.linkedWarehouse == null ? "" : p.linkedWarehouse, 96);
                    b.writeVarInt(p.options.size());
                    for (var opt : p.options) {
                        b.writeBlockPos(opt.pos);
                        b.writeUtf(opt.label, 96);
                    }
                },
                b -> {
                    int mode = b.readUnsignedByte();
                    BlockPos origin = b.readBlockPos();
                    int villager = b.readVarInt();
                    String name = b.readUtf(64);
                    String linked = b.readUtf(96);
                    int n = Math.min(32, b.readVarInt());
                    List<WarehouseOption> opts = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        opts.add(new WarehouseOption(b.readBlockPos(), b.readUtf(96)));
                    }
                    return new Open(mode, origin, villager, name, linked, opts);
                }
        );
        @Override public Type<Open> type() { return TYPE; }
    }

    public record Status(boolean active, int placed, int total, int reserved, int crew, int timeMultiplier, String reason) implements CustomPacketPayload {
        static final Type<Status> TYPE = new Type<>(GeneratedMod.id("status"));
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeBoolean(p.active);
                    b.writeVarInt(p.placed);
                    b.writeVarInt(p.total);
                    b.writeVarInt(p.reserved);
                    b.writeByte(p.crew);
                    b.writeByte(p.timeMultiplier);
                    b.writeUtf(p.reason, 48);
                },
                b -> new Status(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUnsignedByte(), b.readUnsignedByte(), b.readUtf(48))
        );
        @Override public Type<Status> type() { return TYPE; }
    }

    public record Action(int kind, int mode, BlockPos origin, int villager, int crew, int timeMultiplier, int total) implements CustomPacketPayload {
        static final Type<Action> TYPE = new Type<>(GeneratedMod.id("action"));
        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeByte(p.kind);
                    b.writeByte(p.mode);
                    b.writeBlockPos(p.origin);
                    b.writeVarInt(p.villager);
                    b.writeByte(p.crew);
                    b.writeByte(p.timeMultiplier);
                    b.writeVarInt(p.total);
                },
                b -> new Action(b.readUnsignedByte(), b.readUnsignedByte(), b.readBlockPos(), b.readVarInt(), b.readUnsignedByte(), b.readUnsignedByte(), b.readVarInt())
        );
        @Override public Type<Action> type() { return TYPE; }
    }

    public record Batch(long[] positions, int[] states) implements CustomPacketPayload {
        static final Type<Batch> TYPE = new Type<>(GeneratedMod.id("batch"));
        static final StreamCodec<RegistryFriendlyByteBuf, Batch> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeVarInt(p.positions.length);
                    for (int i = 0; i < p.positions.length; i++) {
                        b.writeLong(p.positions[i]);
                        b.writeVarInt(p.states[i]);
                    }
                },
                b -> {
                    int n = b.readVarInt();
                    if (n < 1 || n > BATCH) throw new io.netty.handler.codec.DecoderException("Invalid blueprint batch size");
                    long[] pos = new long[n];
                    int[] states = new int[n];
                    for (int i = 0; i < n; i++) {
                        pos[i] = b.readLong();
                        states[i] = b.readVarInt();
                    }
                    return new Batch(pos, states);
                }
        );
        @Override public Type<Batch> type() { return TYPE; }
    }

    public record OpenNaming(BlockPos pos, String currentName) implements CustomPacketPayload {
        static final Type<OpenNaming> TYPE = new Type<>(GeneratedMod.id("open_naming"));
        static final StreamCodec<RegistryFriendlyByteBuf, OpenNaming> CODEC = StreamCodec.of(
                (b, p) -> { b.writeBlockPos(p.pos); b.writeUtf(p.currentName == null ? "" : p.currentName, 64); },
                b -> new OpenNaming(b.readBlockPos(), b.readUtf(64))
        );
        @Override public Type<OpenNaming> type() { return TYPE; }
    }

    public record Rename(BlockPos pos, String name, boolean reopen) implements CustomPacketPayload {
        static final Type<Rename> TYPE = new Type<>(GeneratedMod.id("rename"));
        static final StreamCodec<RegistryFriendlyByteBuf, Rename> CODEC = StreamCodec.of(
                (b, p) -> { b.writeBlockPos(p.pos); b.writeUtf(p.name == null ? "" : p.name, 64); b.writeBoolean(p.reopen); },
                b -> new Rename(b.readBlockPos(), b.readUtf(64), b.readBoolean())
        );
        @Override public Type<Rename> type() { return TYPE; }
    }

    public record SelectWarehouse(BlockPos stationPos, BlockPos tickerPos, boolean clear) implements CustomPacketPayload {
        static final Type<SelectWarehouse> TYPE = new Type<>(GeneratedMod.id("select_warehouse"));
        static final StreamCodec<RegistryFriendlyByteBuf, SelectWarehouse> CODEC = StreamCodec.of(
                (b, p) -> { b.writeBlockPos(p.stationPos); b.writeBlockPos(p.tickerPos); b.writeBoolean(p.clear); },
                b -> new SelectWarehouse(b.readBlockPos(), b.readBlockPos(), b.readBoolean())
        );
        @Override public Type<SelectWarehouse> type() { return TYPE; }
    }

    public record OpenTutorial() implements CustomPacketPayload {
        static final Type<OpenTutorial> TYPE = new Type<>(GeneratedMod.id("open_tutorial"));
        static final StreamCodec<RegistryFriendlyByteBuf, OpenTutorial> CODEC = StreamCodec.of(
                (b, p) -> {},
                b -> new OpenTutorial()
        );
        @Override public Type<OpenTutorial> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var reg = e.registrar("2");
        reg.playToClient(Open.TYPE, Open.CODEC, (p, c) -> clientOpen.accept(p));
        reg.playToClient(Status.TYPE, Status.CODEC, (p, c) -> clientStatus.accept(p));
        reg.playToClient(OpenNaming.TYPE, OpenNaming.CODEC, (p, c) -> clientOpenNaming.accept(p));
        reg.playToClient(OpenTutorial.TYPE, OpenTutorial.CODEC, (p, c) -> clientOpenTutorial.accept(p));
        reg.playToServer(Action.TYPE, Action.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer s) BuildOffice.action(s, p); });
        reg.playToServer(Batch.TYPE, Batch.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer s) BuildOffice.batch(s, p); });
        reg.playToServer(Rename.TYPE, Rename.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer s) BuildOffice.renameStation(s, p); });
        reg.playToServer(SelectWarehouse.TYPE, SelectWarehouse.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer s) BuildOffice.selectWarehouse(s, p); });
    }
}

package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class Blueprints {
    record Data(
            Map<BlockPos, BlockState> cells,
            int width,
            int height,
            int length,
            int skippedBlocks,
            List<String> skippedIds,
            String title
    ) {}

    record FileEntry(Path path, String relativeName, String format, long fileBytes) {}

    record Summary(
            Path path,
            String relativeName,
            String format,
            long fileBytes,
            int width,
            int height,
            int length,
            int blockCount,
            int skippedBlocks,
            List<String> skippedIds,
            String title,
            String errorKey
    ) {
        boolean valid() {
            return errorKey == null;
        }
    }

    private record PaletteEntry(BlockState state, String missingId) {}

    private static final long LIMIT = 16L * 1024 * 1024;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    static boolean supports(Path p) {
        var s = p.getFileName().toString().toLowerCase(Locale.ROOT);
        return s.endsWith(".nbt") || s.endsWith(".litematic") || s.endsWith(".schem");
    }

    static String extension(Path p) {
        var s = p.getFileName().toString().toLowerCase(Locale.ROOT);
        if (s.endsWith(".litematic")) return "litematic";
        if (s.endsWith(".schem")) return "schem";
        return "nbt";
    }

    static String stem(Path p) {
        var s = p.getFileName().toString();
        int dot = s.lastIndexOf('.');
        return dot > 0 ? s.substring(0, dot) : s;
    }

    static List<FileEntry> listFiles(Path root) throws IOException {
        if (!Files.isDirectory(root)) return List.of();
        var entries = new ArrayList<FileEntry>();
        try (var stream = Files.walk(root, 4)) {
            stream.filter(Files::isRegularFile).filter(Blueprints::supports).forEach(p -> {
                try {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    entries.add(new FileEntry(p, rel, extension(p), Files.size(p)));
                } catch (IOException ignored) { }
            });
        }
        entries.sort(Comparator.comparing(FileEntry::relativeName, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    static Summary inspect(FileEntry entry) {
        try {
            var data = read(entry.path());
            return new Summary(
                    entry.path(), entry.relativeName(), entry.format(), entry.fileBytes(),
                    data.width(), data.height(), data.length(), data.cells().size(),
                    data.skippedBlocks(), data.skippedIds(), data.title(), null
            );
        } catch (IOException ex) {
            String key = ex.getMessage();
            String err = key != null && List.of("size", "missing_block", "version", "empty").contains(key) ? key : "file";
            return new Summary(entry.path(), entry.relativeName(), entry.format(), entry.fileBytes(),
                    0, 0, 0, 0, 0, List.of(), stem(entry.path()), err);
        } catch (RuntimeException ex) {
            return new Summary(entry.path(), entry.relativeName(), entry.format(), entry.fileBytes(),
                    0, 0, 0, 0, 0, List.of(), stem(entry.path()), "file");
        }
    }

    static Data read(Path file) throws IOException {
        if (!supports(file) || !Files.isRegularFile(file) || Files.size(file) > LIMIT) {
            throw new IOException("file");
        }
        var root = readRootNbt(file);
        if (root == null) throw new IOException("file");
        String ext = extension(file);
        String fallbackTitle = stem(file);
        Data data = switch (ext) {
            case "litematic" -> litematic(root, fallbackTitle);
            case "schem" -> schem(root, fallbackTitle);
            default -> structure(root, fallbackTitle);
        };
        if (data.cells().isEmpty()) throw new IOException("empty");
        return data;
    }

    private static CompoundTag readRootNbt(Path file) throws IOException {
        byte[] header = new byte[2];
        int read;
        try (var in = Files.newInputStream(file)) {
            read = in.read(header);
        }
        boolean gzip = read == 2 && (header[0] & 0xff) == 0x1f && (header[1] & 0xff) == 0x8b;
        if (gzip) {
            try (var in = Files.newInputStream(file)) {
                return NbtIo.readCompressed(in, NbtAccounter.create(LIMIT));
            }
        }
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            return NbtIo.read(in, NbtAccounter.create(LIMIT));
        }
    }

    private static void size(int x, int y, int z) throws IOException {
        if (x < 1 || x > 64 || y < 1 || y > 64 || z < 1 || z > 64) throw new IOException("size");
    }

    private static void add(
            Map<BlockPos, BlockState> map,
            BlockPos pos,
            PaletteEntry entry,
            int[] skippedCount,
            Set<String> skippedIds
    ) throws IOException {
        if (entry == null) throw new IOException("file");
        if (entry.state() == null) {
            skippedCount[0]++;
            if (skippedIds.size() < 24 && entry.missingId() != null && !entry.missingId().isBlank()) {
                skippedIds.add(entry.missingId());
            }
            return;
        }
        BlockState state = entry.state();
        if (!state.isAir() && !state.is(Blocks.STRUCTURE_VOID)) {
            map.put(pos, state);
            if (map.size() > Wire.MAX_CELLS) throw new IOException("size");
        }
    }

    private static PaletteEntry parseState(CompoundTag t) {
        String rawName = t.getString("Name").trim();
        var id = ResourceLocation.tryParse(rawName);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            return new PaletteEntry(null, rawName.isEmpty() ? "unknown" : rawName);
        }
        var state = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
        if (t.contains("Properties", Tag.TAG_COMPOUND)) {
            var props = t.getCompound("Properties");
            for (var key : props.getAllKeys()) {
                state = tryApplyProperty(state, key.trim(), props.getString(key).trim());
            }
        }
        return new PaletteEntry(state, null);
    }

    private static BlockState tryApplyProperty(BlockState state, String key, String val) {
        var p = state.getBlock().getStateDefinition().getProperty(key);
        if (p == null) return state;
        return tryValue(state, p, val);
    }

    private static <T extends Comparable<T>> BlockState tryValue(BlockState st, Property<T> p, String val) {
        var parsed = p.getValue(val);
        return parsed.map(v -> st.setValue(p, v)).orElse(st);
    }

    private static PaletteEntry parseSchemKey(String key) throws IOException {
        int bracket = key.indexOf('[');
        String name = (bracket < 0 ? key : key.substring(0, bracket)).trim();
        var tag = new CompoundTag();
        tag.putString("Name", name);
        if (bracket >= 0) {
            int close = key.lastIndexOf(']');
            if (close < bracket) throw new IOException("file");
            var props = new CompoundTag();
            String inner = key.substring(bracket + 1, close).trim();
            if (!inner.isEmpty()) {
                for (String pair : inner.split(",")) {
                    int sep = pair.indexOf('=');
                    if (sep < 1) continue;
                    props.putString(pair.substring(0, sep).trim(), pair.substring(sep + 1).trim());
                }
            }
            tag.put("Properties", props);
        }
        return parseState(tag);
    }

    private static int index(int x, int y, int z, int w, int l) {
        return (y * l + z) * w + x;
    }

    private static PaletteEntry[] palette(ListTag list) throws IOException {
        if (list.isEmpty() || list.size() > 65536) throw new IOException("file");
        var output = new PaletteEntry[list.size()];
        for (int i = 0; i < output.length; i++) {
            output[i] = parseState(list.getCompound(i));
        }
        return output;
    }

    private static PaletteEntry byIndex(PaletteEntry[] states, int i) throws IOException {
        if (i < 0 || i >= states.length || states[i] == null) throw new IOException("file");
        return states[i];
    }

    private static Data structure(CompoundTag n, String fallbackTitle) throws IOException {
        var sz = n.getList("size", Tag.TAG_INT);
        if (sz.size() != 3) throw new IOException("file");
        int w = sz.getInt(0), h = sz.getInt(1), l = sz.getInt(2);
        size(w, h, l);
        var states = n.getList("palette", Tag.TAG_COMPOUND);
        if (states.isEmpty() && n.contains("palettes", Tag.TAG_LIST)) {
            var pals = n.getList("palettes", Tag.TAG_LIST);
            if (!pals.isEmpty()) states = pals.getList(0);
        }
        var palette = palette(states);
        var map = new LinkedHashMap<BlockPos, BlockState>();
        int[] skipped = {0};
        var skippedIds = new LinkedHashSet<String>();
        for (Tag v : n.getList("blocks", Tag.TAG_COMPOUND)) {
            var b = (CompoundTag) v;
            var pos = b.getList("pos", Tag.TAG_INT);
            if (pos.size() != 3) throw new IOException("file");
            int x = pos.getInt(0), y = pos.getInt(1), z = pos.getInt(2);
            if (x < 0 || x >= w || y < 0 || y >= h || z < 0 || z >= l) throw new IOException("file");
            add(map, new BlockPos(x, y, z), byIndex(palette, b.getInt("state")), skipped, skippedIds);
        }
        String title = n.contains("name", Tag.TAG_STRING) && !n.getString("name").isBlank()
                ? n.getString("name") : fallbackTitle;
        return new Data(map, w, h, l, skipped[0], List.copyOf(skippedIds), title);
    }

    private static Data schem(CompoundTag n, String fallbackTitle) throws IOException {
        if (n.contains("Schematic", Tag.TAG_COMPOUND)) n = n.getCompound("Schematic");
        int ver = n.getInt("Version");
        if (ver == 0 && (n.contains("Blocks", Tag.TAG_COMPOUND) || n.contains("Palette", Tag.TAG_COMPOUND))) {
            ver = n.contains("Blocks", Tag.TAG_COMPOUND) ? 3 : 2;
        }
        if (ver < 2 || ver > 3) throw new IOException("version");
        int w = n.getInt("Width"), h = n.getInt("Height"), l = n.getInt("Length");
        size(w, h, l);
        var blocks = (ver == 3 && n.contains("Blocks", Tag.TAG_COMPOUND)) ? n.getCompound("Blocks") : n;
        var pal = blocks.getCompound("Palette");
        if (pal.isEmpty()) throw new IOException("empty");
        var states = new HashMap<Integer, PaletteEntry>();
        for (var key : pal.getAllKeys()) {
            int id = pal.getInt(key);
            if (id < 0 || id > 65536) throw new IOException("file");
            states.put(id, parseSchemKey(key));
        }
        byte[] bytes = blocks.contains("Data", Tag.TAG_BYTE_ARRAY)
                ? blocks.getByteArray("Data")
                : blocks.getByteArray("BlockData");
        int at = 0;
        var map = new LinkedHashMap<BlockPos, BlockState>();
        int[] skipped = {0};
        var skippedIds = new LinkedHashSet<String>();
        for (int y = 0; y < h; y++) {
            for (int z = 0; z < l; z++) {
                for (int x = 0; x < w; x++) {
                    int value = 0, shift = 0, b;
                    do {
                        if (at >= bytes.length || shift > 28) throw new IOException("file");
                        b = bytes[at++] & 255;
                        value |= (b & 127) << shift;
                        shift += 7;
                    } while ((b & 128) != 0);
                    add(map, new BlockPos(x, y, z), states.get(value), skipped, skippedIds);
                }
            }
        }
        String metaName = n.contains("Metadata", Tag.TAG_COMPOUND) ? n.getCompound("Metadata").getString("Name") : "";
        String title = !metaName.isBlank() ? metaName : fallbackTitle;
        return new Data(map, w, h, l, skipped[0], List.copyOf(skippedIds), title);
    }

    private static int get(CompoundTag p, String key) throws IOException {
        int x = p.getInt(key);
        if (x < -30_000_000 || x > 30_000_000) throw new IOException("size");
        return x;
    }

    private record Region(CompoundTag n, int x, int y, int z, int w, int h, int l) {}

    private static Data litematic(CompoundTag n, String fallbackTitle) throws IOException {
        int ver = n.getInt("Version");
        if (ver < 3 || ver > 7) throw new IOException("version");
        var regions = n.getCompound("Regions");
        if (regions.isEmpty() || regions.size() > 128) throw new IOException("size");
        var list = new ArrayList<Region>();
        int minX = Integer.MAX_VALUE, minY = minX, minZ = minX;
        int maxX = Integer.MIN_VALUE, maxY = maxX, maxZ = maxX;
        long scanned = 0;
        for (var key : regions.getAllKeys()) {
            var r = regions.getCompound(key);
            var p = r.getCompound("Position");
            var s = r.getCompound("Size");
            int sw = get(s, "x"), sh = get(s, "y"), sl = get(s, "z");
            int w = Math.abs(sw), h = Math.abs(sh), l = Math.abs(sl);
            size(w, h, l);
            int x = get(p, "x") + Math.min(0, sw + 1);
            int y = get(p, "y") + Math.min(0, sh + 1);
            int z = get(p, "z") + Math.min(0, sl + 1);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x + w);
            maxY = Math.max(maxY, y + h);
            maxZ = Math.max(maxZ, z + l);
            scanned += (long) w * h * l;
            if (scanned > 4L * 64 * 64 * 64) throw new IOException("size");
            list.add(new Region(r, x, y, z, w, h, l));
        }
        int totalW = maxX - minX, totalH = maxY - minY, totalL = maxZ - minZ;
        size(totalW, totalH, totalL);
        var map = new LinkedHashMap<BlockPos, BlockState>();
        int[] skipped = {0};
        var skippedIds = new LinkedHashSet<String>();
        for (var r : list) {
            var pal = palette(r.n.getList("BlockStatePalette", Tag.TAG_COMPOUND));
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pal.length - 1)));
            var raw = r.n.getLongArray("BlockStates");
            long expectedWords = ((long) r.w * r.h * r.l * bits + 63L) / 64L;
            if (raw.length < expectedWords) throw new IOException("file");
            long mask = (1L << bits) - 1L;
            for (int y = 0; y < r.h; y++) {
                for (int z = 0; z < r.l; z++) {
                    for (int x = 0; x < r.w; x++) {
                        long bitIndex = (long) index(x, y, z, r.w, r.l) * bits;
                        int word = (int) (bitIndex >>> 6);
                        int shift = (int) (bitIndex & 63L);
                        long v = raw[word] >>> shift;
                        if (shift + bits > 64 && word + 1 < raw.length) {
                            v |= raw[word + 1] << (64 - shift);
                        }
                        add(map, new BlockPos(r.x - minX + x, r.y - minY + y, r.z - minZ + z),
                                byIndex(pal, (int) (v & mask)), skipped, skippedIds);
                    }
                }
            }
        }
        String metaName = n.contains("Metadata", Tag.TAG_COMPOUND) ? n.getCompound("Metadata").getString("Name") : "";
        String title = !metaName.isBlank() ? metaName : fallbackTitle;
        return new Data(map, totalW, totalH, totalL, skipped[0], List.copyOf(skippedIds), title);
    }

    static String sanitizeFileName(String raw) {
        String s = raw == null ? "" : raw.trim();
        String lower = s.toLowerCase(Locale.ROOT);
        for (String ext : List.of(".nbt", ".schem", ".litematic")) {
            if (lower.endsWith(ext)) {
                s = s.substring(0, s.length() - ext.length()).trim();
                break;
            }
        }
        s = s.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1F]", "_");
        while (s.endsWith(".") || s.endsWith(" ")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.length() > 64) s = s.substring(0, 64).trim();
        if (s.isBlank()) {
            return "workshop-" + LocalDateTime.now().format(TS_FMT);
        }
        return s;
    }

    static Path resolveOutputPath(Path dir, String desiredName, String extension, boolean overwrite) throws IOException {
        Files.createDirectories(dir);
        String base = sanitizeFileName(desiredName);
        Path candidate = dir.resolve(base + "." + extension);
        if (overwrite || !Files.exists(candidate)) {
            return candidate;
        }
        for (int i = 1; i < 1000; i++) {
            Path numbered = dir.resolve(base + "_" + i + "." + extension);
            if (!Files.exists(numbered)) return numbered;
        }
        return dir.resolve(base + "_" + System.currentTimeMillis() + "." + extension);
    }

    static Path write(Path dir, Map<BlockPos, BlockState> plan, String extension) throws IOException {
        return write(dir, plan, extension, "", false);
    }

    static Path write(
            Path dir,
            Map<BlockPos, BlockState> plan,
            String extension,
            String desiredName,
            boolean overwrite
    ) throws IOException {
        if (plan.isEmpty()) throw new IOException("empty");
        if (plan.size() > Wire.MAX_CELLS) throw new IOException("size");
        int minX = Integer.MAX_VALUE, minY = minX, minZ = minX;
        int maxX = Integer.MIN_VALUE, maxY = maxX, maxZ = maxX;
        for (var p : plan.keySet()) {
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
        }
        int w = maxX - minX + 1, h = maxY - minY + 1, l = maxZ - minZ + 1;
        size(w, h, l);

        var sorted = new ArrayList<>(plan.entrySet());
        sorted.sort(Comparator.comparingInt((Map.Entry<BlockPos, BlockState> e) -> e.getKey().getY())
                .thenComparingInt(e -> e.getKey().getZ())
                .thenComparingInt(e -> e.getKey().getX()));

        var pal = new LinkedHashMap<BlockState, Integer>();
        pal.put(Blocks.AIR.defaultBlockState(), 0);
        int[] volume = new int[w * h * l];
        var cells = new ListTag();
        for (var entry : sorted) {
            int x = entry.getKey().getX() - minX;
            int y = entry.getKey().getY() - minY;
            int z = entry.getKey().getZ() - minZ;
            int id = pal.computeIfAbsent(entry.getValue(), s -> pal.size());
            volume[index(x, y, z, w, l)] = id;
            var cell = new CompoundTag();
            cell.put("pos", ints(x, y, z));
            cell.putInt("state", id);
            cells.add(cell);
        }

        String cleanTitle = sanitizeFileName(desiredName);
        var states = new ListTag();
        pal.keySet().forEach(s -> states.add(NbtUtils.writeBlockState(s)));
        var root = new CompoundTag();
        int version = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if (extension.equals("schem")) {
            root.putInt("Version", 2);
            root.putInt("DataVersion", version);
            root.putShort("Width", (short) w);
            root.putShort("Height", (short) h);
            root.putShort("Length", (short) l);
            root.putIntArray("Offset", new int[3]);
            root.putInt("PaletteMax", pal.size());
            var ids = new CompoundTag();
            pal.forEach((s, i) -> ids.putInt(stateKey(s), i));
            root.put("Palette", ids);
            var out = new ByteArrayOutputStream();
            for (int i : volume) {
                while ((i & ~127) != 0) {
                    out.write((i & 127) | 128);
                    i >>>= 7;
                }
                out.write(i);
            }
            root.putByteArray("BlockData", out.toByteArray());
            root.put("BlockEntities", new ListTag());
            var meta = new CompoundTag();
            meta.putString("Name", cleanTitle);
            meta.putString("Author", "Genesis Workshop");
            meta.putLong("Date", System.currentTimeMillis());
            root.put("Metadata", meta);
        } else if (extension.equals("litematic")) {
            root.putInt("Version", 6);
            root.putInt("SubVersion", 1);
            root.putInt("MinecraftDataVersion", version);
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pal.size() - 1)));
            long[] packed = new long[(volume.length * bits + 63) / 64];
            for (int i = 0; i < volume.length; i++) {
                int cursor = i * bits, word = cursor >>> 6, shift = cursor & 63;
                packed[word] |= (long) volume[i] << shift;
                if (shift + bits > 64) packed[word + 1] |= (long) volume[i] >>> (64 - shift);
            }
            var region = new CompoundTag();
            region.put("Position", xyz(0, 0, 0));
            region.put("Size", xyz(w, h, l));
            region.put("BlockStatePalette", states);
            region.putLongArray("BlockStates", packed);
            for (var key : List.of("TileEntities", "Entities", "PendingBlockTicks", "PendingFluidTicks")) {
                region.put(key, new ListTag());
            }
            var regions = new CompoundTag();
            regions.put(cleanTitle, region);
            root.put("Regions", regions);
            var meta = new CompoundTag();
            meta.putString("Name", cleanTitle);
            meta.putString("Author", "Genesis Workshop");
            meta.putInt("RegionCount", 1);
            meta.put("EnclosingSize", xyz(w, h, l));
            meta.putInt("TotalBlocks", sorted.size());
            meta.putInt("TotalVolume", volume.length);
            long now = System.currentTimeMillis();
            meta.putLong("TimeCreated", now);
            meta.putLong("TimeModified", now);
            root.put("Metadata", meta);
        } else {
            root.putInt("DataVersion", version);
            root.put("size", ints(w, h, l));
            root.put("palette", states);
            root.put("blocks", cells);
            root.put("entities", new ListTag());
        }

        Path target = resolveOutputPath(dir, cleanTitle, extension, overwrite);
        Path tmp = Files.createTempFile(dir, ".tmp-", "." + extension);
        try {
            NbtIo.writeCompressed(root, tmp);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static ListTag ints(int... a) {
        var t = new ListTag();
        for (int i : a) t.add(IntTag.valueOf(i));
        return t;
    }

    private static CompoundTag xyz(int x, int y, int z) {
        var t = new CompoundTag();
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        return t;
    }

    private static String stateKey(BlockState state) {
        var n = NbtUtils.writeBlockState(state);
        var props = n.getCompound("Properties");
        var name = n.getString("Name");
        if (props.isEmpty()) return name;
        var values = new StringJoiner(",", name + "[", "]");
        props.getAllKeys().stream().sorted().forEach(k -> values.add(k + "=" + props.getString(k)));
        return values.toString();
    }
}

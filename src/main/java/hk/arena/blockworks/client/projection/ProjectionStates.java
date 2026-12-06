package hk.arena.blockworks.client.projection;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Turns the wire form of a cell back into a {@link BlockState} for rendering.
 *
 * <p>Unknown blocks and unknown property values degrade instead of throwing: a projection that
 * references a mod the client does not have must still render, as a placeholder, rather than break
 * the whole overlay.</p>
 */
public final class ProjectionStates {

    /** How long a parsed state stays cached. The cache only matters for repeated draws. */
    private static final int MAX_CACHE = 4096;
    private static final Map<String, BlockState> CACHE = new HashMap<>();

    private ProjectionStates() {}

    /** Parses "namespace:block[prop=value,...]" without the command parser, so it never throws. */
    public static BlockState parse(String encoded) {
        if (encoded == null || encoded.isEmpty()) return Blocks.AIR.defaultBlockState();
        BlockState cached = CACHE.get(encoded);
        if (cached != null) return cached;
        BlockState parsed = parseUncached(encoded);
        if (CACHE.size() > MAX_CACHE) CACHE.clear();
        CACHE.put(encoded, parsed);
        return parsed;
    }

    private static BlockState parseUncached(String encoded) {
        String id = encoded;
        String properties = "";
        int open = encoded.indexOf('[');
        if (open >= 0 && encoded.endsWith("]")) {
            id = encoded.substring(0, open);
            properties = encoded.substring(open + 1, encoded.length() - 1);
        }
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return Blocks.AIR.defaultBlockState();
        Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(key);
        if (block.isEmpty()) return Blocks.BARRIER.defaultBlockState();
        BlockState state = block.get().defaultBlockState();
        if (properties.isEmpty()) return state;
        for (String pair : properties.split(",")) {
            int equals = pair.indexOf('=');
            if (equals <= 0) continue;
            String name = pair.substring(0, equals);
            String value = pair.substring(equals + 1);
            state = withProperty(state, name, value);
        }
        return state;
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static BlockState withProperty(BlockState state, String name, String value) {
        Property property = state.getBlock().getStateDefinition().getProperty(name);
        // An unknown property means the client's block definition differs; keep the default.
        if (property == null) return state;
        Optional<?> parsed = property.getValue(value);
        if (parsed.isEmpty()) return state;
        // setValue is declared on StateHolder and returns Object, so the cast is required.
        return (BlockState) state.setValue(property, (Comparable) parsed.get());
    }

    public static void clearCache() {
        CACHE.clear();
    }

    /**
     * Serialises a block state into the wire form: an identifier plus the property values by name.
     * Never a raw integer, so a projection survives a registry remap.
     */
    public static String encode(BlockState state) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        StringBuilder out = new StringBuilder(key.toString());
        boolean first = true;
        for (Property<?> property : state.getProperties()) {
            out.append(first ? '[' : ',').append(property.getName()).append('=')
                .append(nameOf(property, state));
            first = false;
        }
        if (!first) out.append(']');
        return out.toString();
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static String nameOf(Property property, BlockState state) {
        return property.getName(state.getValue(property));
    }
}

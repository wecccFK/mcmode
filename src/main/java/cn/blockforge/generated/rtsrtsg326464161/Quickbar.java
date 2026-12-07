package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The nine material slots pinned in the palette. They live next to the game instance so the same
 * materials can be called back with 1-9 after a restart.
 */
final class Quickbar {
    static final int SIZE = 9;
    private static final Item[] SLOTS = new Item[SIZE];
    private static boolean loaded;

    private Quickbar() {}

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("workshop_quickbar.properties");
    }

    static void load() {
        if (loaded) return;
        loaded = true;
        Path path = file();
        if (!Files.isReadable(path)) return;
        var properties = new Properties();
        try (var in = Files.newInputStream(path)) { properties.load(in); }
        catch (IOException ignored) { return; }
        for (int i = 0; i < SIZE; i++) {
            String id = properties.getProperty("slot" + (i + 1));
            if (id == null) continue;
            var key = ResourceLocation.tryParse(id);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) continue;
            Item item = BuiltInRegistries.ITEM.get(key);
            if (item != null && item != Items.AIR) SLOTS[i] = item;
        }
    }

    private static void save() {
        var properties = new Properties();
        for (int i = 0; i < SIZE; i++) {
            if (SLOTS[i] != null) properties.setProperty("slot" + (i + 1), BuiltInRegistries.ITEM.getKey(SLOTS[i]).toString());
        }
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            try (var out = Files.newOutputStream(path)) { properties.store(out, "Genesis Workshop material quick bar"); }
        } catch (IOException ignored) { }
    }

    static boolean any() {
        load();
        for (var item : SLOTS) if (item != null) return true;
        return false;
    }
    static Item item(int slot) {
        load();
        return slot >= 0 && slot < SIZE ? SLOTS[slot] : null;
    }
    static ItemStack stack(int slot) {
        Item item = item(slot);
        return item == null ? ItemStack.EMPTY : item.getDefaultInstance();
    }
    static int firstEmpty() {
        load();
        for (int i = 0; i < SIZE; i++) if (SLOTS[i] == null) return i;
        return -1;
    }
    static int indexOf(Item item) {
        load();
        for (int i = 0; i < SIZE; i++) if (SLOTS[i] == item) return i;
        return -1;
    }
    static void set(int slot, Item item) {
        load();
        if (slot < 0 || slot >= SIZE) return;
        SLOTS[slot] = item;
        save();
    }
    static void clear(int slot) {
        load();
        if (slot < 0 || slot >= SIZE) return;
        SLOTS[slot] = null;
        save();
    }
}

package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class MaterialChecklist {
    private static final int BOOK_ENTRIES_PER_PAGE = 5;

    private MaterialChecklist() {}

    static void giveChecklist(ServerPlayer player, Collection<BlockState> states, int totalBlocks, int escrow) {
        Map<Item, Integer> counts = new IdentityHashMap<>();
        for (BlockState state : states) {
            Item item = state.getBlock().asItem();
            int n = BuildOffice.requiredItemCount(state);
            if (item == Items.AIR || n <= 0) continue;
            counts.merge(item, n, Integer::sum);
        }
        if (counts.isEmpty()) return;

        List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(
                Comparator.<Map.Entry<Item, Integer>>comparingInt(Map.Entry::getValue)
                        .reversed()
                        .thenComparing(e -> new ItemStack(e.getKey()).getHoverName().getString())
        );

        ItemStack checklistItem = ItemStack.EMPTY;
        if (ModList.get().isLoaded("create")) {
            try {
                checklistItem = CreateChecklistBridge.createClipboard(sorted, totalBlocks, escrow);
            } catch (Throwable ignored) {
                checklistItem = ItemStack.EMPTY;
            }
        }
        if (checklistItem.isEmpty()) {
            checklistItem = createWrittenBook(sorted, totalBlocks, escrow);
        }

        player.getInventory().placeItemBackInInventory(checklistItem);
        player.displayClientMessage(GeneratedMod.text("checklist.given", sorted.size(), totalBlocks), false);
    }

    private static ItemStack createWrittenBook(List<Map.Entry<Item, Integer>> sorted, int totalBlocks, int escrow) {
        List<Filterable<Component>> pages = new ArrayList<>();
        MutableComponent page = Component.empty()
                .append(GeneratedMod.text("checklist.title", totalBlocks).copy().withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD))
                .append(Component.literal("\n"))
                .append(GeneratedMod.text("checklist.summary", totalBlocks, escrow).copy().withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal("\n\n"));

        int onPage = 0;
        for (var entry : sorted) {
            if (onPage >= BOOK_ENTRIES_PER_PAGE) {
                pages.add(Filterable.passThrough(page));
                page = Component.empty();
                onPage = 0;
            }
            Item item = entry.getKey();
            int amount = entry.getValue();
            ItemStack sample = new ItemStack(item);
            int maxStack = Math.max(1, sample.getMaxStackSize());
            int stacks = amount / maxStack;
            int rem = amount % maxStack;

            page.append(sample.getHoverName().copy().withStyle(ChatFormatting.DARK_BLUE))
                    .append(Component.literal("\n  ×" + amount + " (" + stacks + "组+" + rem + ")\n").withStyle(ChatFormatting.BLACK));
            onPage++;
        }
        pages.add(Filterable.passThrough(page));

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(
                DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(
                        Filterable.passThrough("施工材料清单"),
                        "创世工坊",
                        0,
                        pages,
                        true
                )
        );
        book.set(DataComponents.CUSTOM_NAME, GeneratedMod.text("checklist.title", totalBlocks));
        return book;
    }
}

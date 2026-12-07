package cn.blockforge.generated.rtsrtsg326464161;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.equipment.clipboard.ClipboardContent;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;
import com.simibubi.create.content.equipment.clipboard.ClipboardOverrides.ClipboardType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class CreateChecklistBridge {
    private static final int MAX_ENTRIES_PER_PAGE = 7;

    private CreateChecklistBridge() {}

    static ItemStack createClipboard(List<Map.Entry<Item, Integer>> sortedItems, int totalBlocks, int escrow) {
        List<List<ClipboardEntry>> pages = new ArrayList<>();
        List<ClipboardEntry> currentPage = new ArrayList<>();

        currentPage.add(new ClipboardEntry(
                false,
                GeneratedMod.text("checklist.summary", totalBlocks, escrow).copy().withStyle(ChatFormatting.DARK_AQUA)
        ));

        for (var entry : sortedItems) {
            if (currentPage.size() >= MAX_ENTRIES_PER_PAGE) {
                pages.add(currentPage);
                currentPage = new ArrayList<>();
            }
            Item item = entry.getKey();
            int amount = entry.getValue();
            ItemStack icon = new ItemStack(item);
            int maxStack = Math.max(1, icon.getMaxStackSize());
            int stacks = amount / maxStack;
            int rem = amount % maxStack;

            MutableComponent line = Component.empty()
                    .append(icon.getHoverName().copy().withStyle(ChatFormatting.DARK_BLUE))
                    .append(Component.literal(" ×" + amount).withStyle(ChatFormatting.BLACK))
                    .append(Component.literal(" (" + stacks + "组+" + rem + ")").withStyle(ChatFormatting.DARK_GRAY));

            currentPage.add(new ClipboardEntry(false, line).displayItem(icon, amount));
        }

        if (!currentPage.isEmpty()) {
            pages.add(currentPage);
        }

        ItemStack clipboard = AllBlocks.CLIPBOARD.asStack();
        clipboard.set(
                AllDataComponents.CLIPBOARD_CONTENT,
                new ClipboardContent(ClipboardType.WRITTEN, pages, false)
        );
        clipboard.set(DataComponents.CUSTOM_NAME, GeneratedMod.text("checklist.title", totalBlocks));
        return clipboard;
    }
}

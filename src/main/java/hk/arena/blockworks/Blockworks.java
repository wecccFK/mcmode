package hk.arena.blockworks;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@Mod(Blockworks.ID)
public final class Blockworks {
    public static final String ID = "blockworks";
    private static final String GUIDE_FLAG = "blockworks_guide_received_v1";

    public Blockworks(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(Blockworks::onLogin);
        NeoForge.EVENT_BUS.addListener(Blockworks::onClone);
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.getPersistentData().getBoolean(GUIDE_FLAG)) return;
        ItemStack guide = makeGuide();
        // A full inventory must not erase the only copy. Drop the remainder at the player.
        player.getInventory().add(guide);
        if (!guide.isEmpty()) player.drop(guide, false);
        player.getPersistentData().putBoolean(GUIDE_FLAG, true);
        player.sendSystemMessage(Component.literal("§6[方块营造局] §f施工手册已送达。按 N 打开营造总览，可在按键设置中修改。"));
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().getBoolean(GUIDE_FLAG)) {
            event.getEntity().getPersistentData().putBoolean(GUIDE_FLAG, true);
        }
    }

    public static ItemStack makeGuide() {
        List<Filterable<Component>> pages = List.of(
            page("方块营造局\n施工手册 · 创始版\n\n在空中规划，在地面营造。\n\n按 N 打开营造总览。\n可在控制设置中修改按键。\n\n版本：0.1.0-alpha.1\n本版为开发基础版。"),
            page("01 / 当前可用\n\n首次进入自动领取本书。\n死亡、重登不会重复发放。\n\n营造总览：查看版本、开发进度和使用说明。\n\n注意：本版还不能进入俯视视角或在世界中施工。"),
            page("02 / 规划与投影\n\n后续目标：俯视相机、墙体与地板工具、楼层切片、投影和材料清单。\n\n规划不消耗材料，也不直接改变世界。\n\n以上功能尚未开放。"),
            page("03 / 蓝图交换\n\n后续目标：导入 Create 结构 .nbt，转换为可编辑副本。\n\n支持增删、替换、撤销与再导出。\n\n箱内物品、机器资产不得随蓝图复制。\n当前尚未提供导入入口。"),
            page("04 / 工人合同\n\n后续目标：在营造告示牌雇人，支付绿宝石人工费。\n\n工人只使用已绑定容器中的真实材料。缺料停工，未用预付款可退。\n\n当前未实现工人系统。"),
            page("05 / 测试与安全\n\n请先备份存档，在测试世界体验。\n\n多人游戏需客户端和服务端都安装本模组。\n\n本书首次加入已存在的世界也会发放一次。\n\n感谢成为营造局第一批工程师。")
        );
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
            Filterable.passThrough("营造局 · 施工手册"), "方块营造局", 0, pages, true));
        return stack;
    }

    private static Filterable<Component> page(String text) {
        return Filterable.passThrough(Component.literal(text));
    }
}

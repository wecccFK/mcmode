package hk.arena.blockworks;

import java.util.List;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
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
        ModContent.register(modBus);
        NeoForge.EVENT_BUS.addListener(Blockworks::onLogin);
        NeoForge.EVENT_BUS.addListener(Blockworks::onClone);
        NeoForge.EVENT_BUS.addListener(Blockworks::onCommands);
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

    private static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("blockworks").then(Commands.literal("guide")
            .executes(context -> {
                ServerPlayer player=context.getSource().getPlayerOrException();
                long now=player.level().getGameTime();
                String key="blockworks_last_guide_request";
                if(player.getPersistentData().contains(key) && now-player.getPersistentData().getLong(key)<1200) {
                    context.getSource().sendFailure(Component.literal("请稍后再补领手册（冷却 60 秒）。"));return 0;
                }
                ItemStack book=makeGuide();player.getInventory().add(book);
                if(!book.isEmpty())player.drop(book,false);
                player.getPersistentData().putLong(key,now);
                player.sendSystemMessage(Component.literal("营造局：已补发当前版本施工手册。"));return 1;
            })));
    }

    public static ItemStack makeGuide() {
        List<Filterable<Component>> pages = List.of(
            page("方块营造局\n施工手册 · 创始版\n\n在空中规划，在地面营造。\n\n按 N 打开营造总览。\n可在控制设置中修改按键。\n\n版本：0.2.0-alpha.1\n本版为分层蓝图设计版。"),
            page("01 / 当前可用\n\n首次进入自动领取本书。\n死亡、重登不会重复发放。\n\n点击蓝图设计，可画图、擦除、切换楼层、撤销重做。\n\n本版尚无世界投影或工人。"),
            page("02 / 蓝图设计\n\n左键画方块，右键擦除；切换工具后拖动填矩形。\n中键移画布，滚轮缩放。\n层− / 层+ 切换高度。\n灰格为下一层的参考。\n规划不改变世界。"),
            page("03 / 蓝图交换\n\n交换目录：实例 schematics。\n在文件名栏填名称，不含 .nbt，点击导入或导出。\n\n当前仅支持普通结构与状态；方块数据和实体会经确认后忽略。Create 实机往返尚待验证。"),
            page("04 / 工人合同\n\n后续目标：在营造告示牌雇人，支付绿宝石人工费。\n\n工人只使用已绑定容器中的真实材料。缺料停工，未用预付款可退。\n\n当前未实现工人系统。"),
            page("05 / 测试与安全\n\n请先备份存档，在测试世界体验。\n\n多人游戏需客户端和服务端都安装本模组。\n\n本书首次加入已存在的世界也会发放一次。\n\n补领新版手册：\n/blockworks guide\n\n感谢成为营造局工程师。")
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

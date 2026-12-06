package hk.arena.blockworks.blueprint;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import hk.arena.blockworks.blueprint.Blueprint.*;

/** Experimental single-palette Java structure NBT. No entities, inventories or block-entity assets. */
public final class StructureCodec {
    public static final int MAX_BLOCKS=32768, MAX_SIZE=64, MAX_PALETTE=4096;
    public static final long MAX_FILE=4L*1024*1024, MAX_NBT=32L*1024*1024;
    public record Imported(Blueprint blueprint, int discardedBlockData, int discardedEntities) {}
    public static Imported read(Path path) throws IOException {
        if (Files.size(path)>MAX_FILE) throw new IOException("文件超过 4 MiB 限制");
        return decode(NbtIo.readCompressed(path,NbtAccounter.create(MAX_NBT)));
    }
    public static Imported decode(CompoundTag root) {
        if (!root.contains("size",Tag.TAG_LIST)||!root.contains("palette",Tag.TAG_LIST)||!root.contains("blocks",Tag.TAG_LIST))
            throw new IllegalArgumentException("不是受支持的单调色板结构文件");
        if (root.contains("palettes")) throw new IllegalArgumentException("暂不支持多调色板结构");
        if (root.contains("BlockworksProjectVersion") && root.getInt("BlockworksProjectVersion")!=1)
            throw new IllegalArgumentException("不支持的营造工程版本");
        if (root.getInt("DataVersion")>3955) throw new IllegalArgumentException("蓝图来自更高游戏版本，拒绝不安全降级");
        ListTag size=root.getList("size",Tag.TAG_INT);
        if(size.size()!=3) throw new IllegalArgumentException("缺少有效的结构 size");
        int w=size.getInt(0),h=size.getInt(1),d=size.getInt(2);
        if(w<1||h<1||d<1||w>MAX_SIZE||h>MAX_SIZE||d>MAX_SIZE)
            throw new IllegalArgumentException("当前蓝图尺寸需在 1–64 之间");
        ListTag palette=(ListTag)root.get("palette"), raw=(ListTag)root.get("blocks");
        if(palette.getElementType()!=Tag.TAG_COMPOUND || (!raw.isEmpty()&&raw.getElementType()!=Tag.TAG_COMPOUND))
            throw new IllegalArgumentException("结构列表元素类型错误");
        if(palette.isEmpty()||palette.size()>MAX_PALETTE||raw.size()>MAX_BLOCKS)
            throw new IllegalArgumentException("调色板或方块数量超出限制");
        List<State> states=new ArrayList<>();
        for(Tag tag:palette) {
            CompoundTag p=(CompoundTag)tag;
            String id=p.getString("Name");
            if(id.length()>256) throw new IllegalArgumentException("方块 ID 过长");
            CompoundTag properties=p.getCompound("Properties");
            if(properties.size()>32) throw new IllegalArgumentException("方块属性数量过多");
            Map<String,String> props=new TreeMap<>();
            for(String key:properties.getAllKeys()) {
                if(!properties.contains(key,Tag.TAG_STRING)||key.length()>64||properties.getString(key).length()>128)
                    throw new IllegalArgumentException("非法方块属性");
                props.put(key,properties.getString(key));
            }
            states.add(new State(id,props));
        }
        Map<Pos,State> entries=new HashMap<>();int discarded=0;
        for(Tag tag:raw) {
            CompoundTag block=(CompoundTag)tag;ListTag pos=block.getList("pos",Tag.TAG_INT);
            if(pos.size()!=3||!block.contains("state",Tag.TAG_INT)) throw new IllegalArgumentException("无效的方块记录");
            int index=block.getInt("state");
            if(index<0||index>=states.size()) throw new IllegalArgumentException("调色板索引越界");
            Pos at=new Pos(pos.getInt(0),pos.getInt(1),pos.getInt(2));
            if(entries.putIfAbsent(at,states.get(index))!=null) throw new IllegalArgumentException("重复的方块坐标");
            if(block.contains("nbt")) discarded++;
        }
        Blueprint blueprint=new Blueprint(w,h,d,MAX_BLOCKS);
        blueprint.edit(entries);blueprint.clearHistory();
        return new Imported(blueprint,discarded,root.getList("entities",Tag.TAG_COMPOUND).size());
    }
    public static CompoundTag encode(Blueprint blueprint,boolean project) {
        if(blueprint.width()>MAX_SIZE||blueprint.height()>MAX_SIZE||blueprint.depth()>MAX_SIZE||blueprint.snapshot().size()>MAX_BLOCKS)
            throw new IllegalArgumentException("蓝图超出交换限制");
        CompoundTag root=new CompoundTag();root.putInt("DataVersion",3955);
        if(project) root.putInt("BlockworksProjectVersion",1);
        root.put("size",ints(blueprint.width(),blueprint.height(),blueprint.depth()));
        LinkedHashMap<State,Integer> indices=new LinkedHashMap<>();ListTag blocks=new ListTag();
        var entries=new ArrayList<>(blueprint.snapshot().entrySet());
        entries.sort(Comparator.comparingInt((Map.Entry<Pos,State> e)->e.getKey().y())
            .thenComparingInt(e->e.getKey().z()).thenComparingInt(e->e.getKey().x()));
        for(var entry:entries) {
            int index=indices.computeIfAbsent(entry.getValue(),k->indices.size());
            CompoundTag block=new CompoundTag();Pos p=entry.getKey();
            block.put("pos",ints(p.x(),p.y(),p.z()));block.putInt("state",index);blocks.add(block);
        }
        if(indices.isEmpty()) indices.put(State.of("minecraft:air"),0);
        if(indices.size()>MAX_PALETTE) throw new IllegalArgumentException("调色板超出限制");
        ListTag palette=new ListTag();
        for(State s:indices.keySet()) {
            CompoundTag state=new CompoundTag();state.putString("Name",s.id());
            CompoundTag props=new CompoundTag();s.properties().forEach(props::putString);
            if(!s.properties().isEmpty()) state.put("Properties",props);palette.add(state);
        }
        root.put("palette",palette);root.put("blocks",blocks);root.put("entities",new ListTag());
        return root;
    }
    public static void write(Path path,Blueprint blueprint,boolean project) throws IOException {
        CompoundTag data=encode(blueprint,project);
        Path tmp=Files.createTempFile(path.getParent(),".blockworks-",".tmp");
        try {
            NbtIo.writeCompressed(data,tmp);
            try { Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch(AtomicMoveNotSupportedException e) { Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
    private static ListTag ints(int... values) {
        ListTag list=new ListTag();for(int v:values) list.add(IntTag.valueOf(v));return list;
    }
}

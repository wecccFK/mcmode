package hk.arena.blockworks.blueprint;

import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import hk.arena.blockworks.blueprint.Blueprint.*;
public final class StructureCodecTest {
    private static int checks;
    private static void check(boolean b) {checks++;if(!b)throw new AssertionError("Structure check "+checks);}
    private static void rejects(Runnable action) {boolean failed=false;try{action.run();}catch(IllegalArgumentException e){failed=true;}check(failed);}
    public static void main(String[] args) throws Exception {
        Blueprint blueprint=new Blueprint(16,12,8,32768);
        State stairs=new State("minecraft:oak_stairs",Map.of("facing","west","half","top","shape","straight","waterlogged","false"));
        blueprint.edit(Map.of(new Pos(0,0,0),State.of("minecraft:stone"),new Pos(3,5,7),stairs));
        CompoundTag encoded=StructureCodec.encode(blueprint,false);
        check(!encoded.contains("BlockworksProjectVersion"));
        var decoded=StructureCodec.decode(encoded);
        check(decoded.blueprint().snapshot().equals(blueprint.snapshot()));
        check(decoded.blueprint().width()==16&&decoded.blueprint().height()==12&&decoded.blueprint().depth()==8);
        check(!decoded.blueprint().undo());
        check(decoded.discardedBlockData()==0&&decoded.discardedEntities()==0);
        check(StructureCodec.encode(blueprint,true).getInt("BlockworksProjectVersion")==1);
        CompoundTag inventory=new CompoundTag();inventory.putString("Items","must not be copied");
        encoded.getList("blocks",Tag.TAG_COMPOUND).getCompound(0).put("nbt",inventory);
        ListTag entities=new ListTag();entities.add(new CompoundTag());encoded.put("entities",entities);
        var sanitized=StructureCodec.decode(encoded);
        check(sanitized.discardedBlockData()==1&&sanitized.discardedEntities()==1);
        CompoundTag output=StructureCodec.encode(sanitized.blueprint(),false);
        check(output.getList("entities",Tag.TAG_COMPOUND).isEmpty());
        check(!output.getList("blocks",Tag.TAG_COMPOUND).getCompound(0).contains("nbt"));
        CompoundTag invalid=output.copy();invalid.putInt("DataVersion",999999);rejects(()->StructureCodec.decode(invalid));
        CompoundTag multi=output.copy();multi.put("palettes",new ListTag());rejects(()->StructureCodec.decode(multi));
        CompoundTag missing=output.copy();missing.remove("blocks");rejects(()->StructureCodec.decode(missing));
        CompoundTag badIndex=output.copy();badIndex.getList("blocks",Tag.TAG_COMPOUND).getCompound(0).putInt("state",9999);rejects(()->StructureCodec.decode(badIndex));
        CompoundTag duplicate=output.copy();duplicate.getList("blocks",Tag.TAG_COMPOUND).add(duplicate.getList("blocks",Tag.TAG_COMPOUND).getCompound(0).copy());rejects(()->StructureCodec.decode(duplicate));
        CompoundTag oversized=output.copy();ListTag size=new ListTag();size.add(IntTag.valueOf(65));size.add(IntTag.valueOf(1));size.add(IntTag.valueOf(1));oversized.put("size",size);rejects(()->StructureCodec.decode(oversized));
        CompoundTag future=output.copy();future.putInt("BlockworksProjectVersion",2);rejects(()->StructureCodec.decode(future));
        Blueprint empty=new Blueprint(1,1,1,8);check(StructureCodec.decode(StructureCodec.encode(empty,true)).blueprint().blockCount()==0);
        Path dir=Files.createTempDirectory("blockworks-test-");Path file=dir.resolve("test.bw.nbt");
        try {
            StructureCodec.write(file,blueprint,true);
            check(StructureCodec.read(file).blueprint().snapshot().equals(blueprint.snapshot()));
            StructureCodec.write(file,empty,true);
            check(StructureCodec.read(file).blueprint().blockCount()==0);
            try(var files=Files.list(dir)){check(files.count()==1);}
        } finally {Files.deleteIfExists(file);Files.deleteIfExists(dir);}
        System.out.println("PASS: "+checks+" structure codec assertions");
    }
}

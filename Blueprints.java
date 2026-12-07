package cn.blockforge.generated.rtsrtsg326464161;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

final class Blueprints {
    record Data(Map<BlockPos,BlockState> cells,int width,int height,int length) {}
    private static final int[][] NO_POS = {};
    private static final long LIMIT=16L*1024*1024;
    static boolean supports(Path p) {
        var s=p.getFileName().toString().toLowerCase(Locale.ROOT);
        return s.endsWith(".nbt")||s.endsWith(".litematic")||s.endsWith(".schem");
    }
    static Data read(Path file) throws IOException {
        if (!supports(file) || Files.size(file)>LIMIT) throw new IOException("file");
        var root=NbtIo.readCompressed(file,NbtAccounter.create(LIMIT));
        String name=file.getFileName().toString().toLowerCase(Locale.ROOT);
        Data data=name.endsWith(".litematic")?litematic(root):name.endsWith(".schem")?schem(root):structure(root);
        if (data.cells.isEmpty()) throw new IOException("empty");
        return data;
    }
    private static void size(int x,int y,int z) throws IOException {
        if (x<1||x>64||y<1||y>64||z<1||z>64) throw new IOException("size");
    }
    private static void add(Map<BlockPos,BlockState> map,BlockPos pos,BlockState state) throws IOException {
        if (!state.isAir() && !state.is(net.minecraft.world.level.block.Blocks.STRUCTURE_VOID)) {
            map.put(pos,state);
            if(map.size()>Wire.MAX_CELLS) throw new IOException("size");
        }
    }
    private static BlockState state(CompoundTag t) throws IOException {
        var id=ResourceLocation.tryParse(t.getString("Name"));
        if (id==null || !BuiltInRegistries.BLOCK.containsKey(id)) throw new IOException("missing_block");
        var state=BuiltInRegistries.BLOCK.get(id).defaultBlockState();
        var props=t.getCompound("Properties");
        for (var key:props.getAllKeys()) state=property(state,key,props.getString(key));
        return state;
    }
    private static <T extends Comparable<T>> BlockState value(BlockState st,Property<T> p,String val) throws IOException {
        var parsed=p.getValue(val);
        if (parsed.isEmpty()) throw new IOException("missing_block");
        return st.setValue(p,parsed.get());
    }
    private static BlockState property(BlockState state,String key,String val) throws IOException {
        var p=state.getBlock().getStateDefinition().getProperty(key);
        if (p==null) throw new IOException("missing_block");
        return value(state,p,val);
    }
    private static int index(int x,int y,int z,int w,int l) { return (y*l+z)*w+x; }
    private static BlockState[] palette(ListTag list) throws IOException {
        if (list.isEmpty()||list.size()>65536) throw new IOException("file");
        var output=new BlockState[list.size()];
        for(int i=0;i<output.length;i++) output[i]=state(list.getCompound(i));
        return output;
    }
    private static BlockState byIndex(BlockState[] states,int i) throws IOException {
        if (i<0||i>=states.length||states[i]==null) throw new IOException("file");
        return states[i];
    }
    private static Data structure(CompoundTag n) throws IOException {
        var sz=n.getList("size",Tag.TAG_INT);
        if(sz.size()!=3) throw new IOException("file");
        int w=sz.getInt(0),h=sz.getInt(1),l=sz.getInt(2); size(w,h,l);
        var states=n.getList("palette",Tag.TAG_COMPOUND);
        if (states.isEmpty()) states=n.getList("palettes",Tag.TAG_LIST).getList(0);
        var palette=palette(states); var map=new LinkedHashMap<BlockPos,BlockState>();
        for(Tag v:n.getList("blocks",Tag.TAG_COMPOUND)) {
            var b=(CompoundTag)v;var pos=b.getList("pos",Tag.TAG_INT);
            if(pos.size()!=3) throw new IOException("file");
            int x=pos.getInt(0),y=pos.getInt(1),z=pos.getInt(2);
            if(x<0||x>=w||y<0||y>=h||z<0||z>=l) throw new IOException("file");
            add(map,new BlockPos(x,y,z),byIndex(palette,b.getInt("state")));
        }
        return new Data(map,w,h,l);
    }
    private static Data schem(CompoundTag n) throws IOException {
        if(n.contains("Schematic",Tag.TAG_COMPOUND)) n=n.getCompound("Schematic");
        int ver=n.getInt("Version"); if(ver<2||ver>3) throw new IOException("version");
        int w=n.getShort("Width")&65535,h=n.getShort("Height")&65535,l=n.getShort("Length")&65535;size(w,h,l);
        var blocks=ver==3?n.getCompound("Blocks"):n;
        var pal=blocks.getCompound("Palette");
        var states=new BlockState[pal.size()];
        for(var key:pal.getAllKeys()) {
            int id=pal.getInt(key); if(id<0||id>=states.length||states[id]!=null) throw new IOException("file");
            var tag=new CompoundTag(); int bracket=key.indexOf('[');
            tag.putString("Name",bracket<0?key:key.substring(0,bracket));
            if(bracket>=0) {
                if(!key.endsWith("]")) throw new IOException("file");
                var props=new CompoundTag();
                for(String pair:key.substring(bracket+1,key.length()-1).split(",")) {
                    int sep=pair.indexOf('='); if(sep<1) throw new IOException("file");
                    props.putString(pair.substring(0,sep),pair.substring(sep+1));
                }
                tag.put("Properties",props);
            }
            states[id]=state(tag);
        }
        byte[] bytes=blocks.getByteArray(ver==3?"Data":"BlockData");
        int at=0; var map=new LinkedHashMap<BlockPos,BlockState>();
        for(int y=0;y<h;y++) for(int z=0;z<l;z++) for(int x=0;x<w;x++) {
            int value=0,shift=0,b;
            do { if(at>=bytes.length||shift>21) throw new IOException("file"); b=bytes[at++]&255; value|=(b&127)<<shift;shift+=7; } while((b&128)!=0);
            add(map,new BlockPos(x,y,z),byIndex(states,value));
        }
        if (at!=bytes.length) throw new IOException("file");
        return new Data(map,w,h,l);
    }
    private static int get(CompoundTag p,String key) throws IOException {
        int x=p.getInt(key); if(x < -30_000_000 || x > 30_000_000) throw new IOException("size"); return x;
    }
    private record Region(CompoundTag n,int x,int y,int z,int w,int h,int l) {}
    private static Data litematic(CompoundTag n) throws IOException {
        if(n.getInt("Version")<4||n.getInt("Version")>7) throw new IOException("version");
        var regions=n.getCompound("Regions");
        if(regions.isEmpty()||regions.size()>128) throw new IOException("size");
        var list=new ArrayList<Region>();
        int minX=Integer.MAX_VALUE,minY=minX,minZ=minX,maxX=Integer.MIN_VALUE,maxY=maxX,maxZ=maxX;
        long scanned=0;
        for(var key:regions.getAllKeys()) {
            var r=regions.getCompound(key); var p=r.getCompound("Position"); var s=r.getCompound("Size");
            int sw=get(s,"x"),sh=get(s,"y"),sl=get(s,"z"),w=Math.abs(sw),h=Math.abs(sh),l=Math.abs(sl);size(w,h,l);
            int x=get(p,"x")+Math.min(0,sw+1),y=get(p,"y")+Math.min(0,sh+1),z=get(p,"z")+Math.min(0,sl+1);
            minX=Math.min(minX,x);minY=Math.min(minY,y);minZ=Math.min(minZ,z);
            maxX=Math.max(maxX,x+w);maxY=Math.max(maxY,y+h);maxZ=Math.max(maxZ,z+l);
            scanned+=w*h*l;if(scanned>4L*64*64*64) throw new IOException("size");
            list.add(new Region(r,x,y,z,w,h,l));
        }
        size(maxX-minX,maxY-minY,maxZ-minZ);
        var map=new LinkedHashMap<BlockPos,BlockState>();
        for(var r:list) {
            var pal=palette(r.n.getList("BlockStatePalette",Tag.TAG_COMPOUND));
            int bits=Math.max(2,32-Integer.numberOfLeadingZeros(pal.length-1));
            var raw=r.n.getLongArray("BlockStates");
            if(raw.length!=(r.w*r.h*r.l*bits+63)/64) throw new IOException("file");
            for(int y=0;y<r.h;y++) for(int z=0;z<r.l;z++) for(int x=0;x<r.w;x++) {
                int i=index(x,y,z,r.w,r.l)*bits,word=i>>>6,shift=i&63;
                long v=raw[word]>>>shift;
                if(shift+bits>64) v|=raw[word+1]<<(64-shift);
                add(map,new BlockPos(r.x-minX+x,r.y-minY+y,r.z-minZ+z),byIndex(pal,(int)(v&((1L<<bits)-1))));
            }
        }
        return new Data(map,maxX-minX,maxY-minY,maxZ-minZ);
    }
    static Path write(Path dir,Map<BlockPos,BlockState> plan,String extension) throws IOException {
        if(plan.isEmpty()) throw new IOException("empty");
        int minX=Integer.MAX_VALUE,minY=minX,minZ=minX,maxX=Integer.MIN_VALUE,maxY=maxX,maxZ=maxX;
        for(var p:plan.keySet()) {
            minX=Math.min(minX,p.getX());minY=Math.min(minY,p.getY());minZ=Math.min(minZ,p.getZ());
            maxX=Math.max(maxX,p.getX());maxY=Math.max(maxY,p.getY());maxZ=Math.max(maxZ,p.getZ());
        }
        int w=maxX-minX+1,h=maxY-minY+1,l=maxZ-minZ+1;size(w,h,l);
        var pal=new LinkedHashMap<BlockState,Integer>();
        var air=net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();pal.put(air,0);
        int[] volume=new int[w*h*l];var cells=new ListTag();
        for(var entry:plan.entrySet()) {
            int x=entry.getKey().getX()-minX,y=entry.getKey().getY()-minY,z=entry.getKey().getZ()-minZ;
            int id=pal.computeIfAbsent(entry.getValue(),s->pal.size());
            volume[index(x,y,z,w,l)]=id;
            var cell=new CompoundTag();cell.put("pos",ints(x,y,z));cell.putInt("state",id);cells.add(cell);
        }
        var states=new ListTag();pal.keySet().forEach(s->states.add(NbtUtils.writeBlockState(s)));
        var root=new CompoundTag();int version=SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if(extension.equals("schem")) {
            root.putInt("Version",2);root.putInt("DataVersion",version);
            root.putShort("Width",(short)w);root.putShort("Height",(short)h);root.putShort("Length",(short)l);
            root.putIntArray("Offset",new int[3]);root.putInt("PaletteMax",pal.size());
            var ids=new CompoundTag();pal.forEach((s,i)->ids.putInt(stateKey(s),i));root.put("Palette",ids);
            var out=new ByteArrayOutputStream();
            for(int i:volume){while((i&~127)!=0){out.write((i&127)|128);i>>>=7;}out.write(i);}
            root.putByteArray("BlockData",out.toByteArray());root.put("BlockEntities",new ListTag());
        } else if(extension.equals("litematic")) {
            root.putInt("Version",6);root.putInt("SubVersion",1);root.putInt("MinecraftDataVersion",version);
            int bits=Math.max(2,32-Integer.numberOfLeadingZeros(pal.size()-1));
            long[] packed=new long[(volume.length*bits+63)/64];
            for(int i=0;i<volume.length;i++){int cursor=i*bits,word=cursor>>>6,shift=cursor&63;packed[word]|=(long)volume[i]<<shift;if(shift+bits>64)packed[word+1]|=(long)volume[i]>>>(64-shift);}
            var region=new CompoundTag();region.put("Position",xyz(0,0,0));region.put("Size",xyz(w,h,l));
            region.put("BlockStatePalette",states);region.putLongArray("BlockStates",packed);
            for(var key:List.of("TileEntities","Entities","PendingBlockTicks","PendingFluidTicks"))region.put(key,new ListTag());
            var regions=new CompoundTag();regions.put("Workshop",region);root.put("Regions",regions);
            var meta=new CompoundTag();meta.putString("Name","Workshop");meta.putString("Author","Genesis Workshop");meta.putInt("RegionCount",1);
            meta.put("EnclosingSize",xyz(w,h,l));meta.putInt("TotalBlocks",plan.size());meta.putInt("TotalVolume",volume.length);
            meta.putLong("TimeCreated",System.currentTimeMillis());meta.putLong("TimeModified",System.currentTimeMillis());root.put("Metadata",meta);
        } else {
            root.putInt("DataVersion",version);root.put("size",ints(w,h,l));root.put("palette",states);root.put("blocks",cells);root.put("entities",new ListTag());
        }
        Files.createDirectories(dir);
        var path=Files.createTempFile(dir,"workshop-","."+extension);
        try { NbtIo.writeCompressed(root,path); } catch(IOException e) { Files.deleteIfExists(path);throw e; }
        return path;
    }
    private static ListTag ints(int... a){var t=new ListTag();for(int i:a)t.add(IntTag.valueOf(i));return t;}
    private static CompoundTag xyz(int x,int y,int z){var t=new CompoundTag();t.putInt("x",x);t.putInt("y",y);t.putInt("z",z);return t;}
    private static String stateKey(BlockState state){
        var n=NbtUtils.writeBlockState(state);var props=n.getCompound("Properties");var name=n.getString("Name");
        if(props.isEmpty())return name;
        var values=new StringJoiner(",",name+"[","]");props.getAllKeys().stream().sorted().forEach(k->values.add(k+"="+props.getString(k)));return values.toString();
    }
}

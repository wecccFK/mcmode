package hk.arena.blockworks.client;

import hk.arena.blockworks.blueprint.Blueprint;
import hk.arena.blockworks.blueprint.StructureCodec;

/** Client-only design document; never executes server/world edits. */
public final class BlueprintWorkspace {
    public static Blueprint document=new Blueprint(32,32,32,StructureCodec.MAX_BLOCKS);
    public static boolean dirty;
    public static String name="cottage";
    private BlueprintWorkspace() {}
}

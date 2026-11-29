package net.aste.just_scale_it;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

/** Guards the unload/save boundary without bootstrapping a Minecraft world. */
public final class PocketSaveSafetyTest {
    private static ClassNode read(String name)throws Exception {
        try(var in=PocketSaveSafetyTest.class.getClassLoader().getResourceAsStream(name+".class")) {
            if(in==null)throw new AssertionError(name);
            var node=new ClassNode();new ClassReader(in.readAllBytes()).accept(node,0);return node;
        }
    }
    public static void main(String[] args)throws Exception {
        String base="net/aste/just_scale_it/";
        var mixin=read(base+"mixin/pocket/PocketBlockEntityMixin");
        var save=mixin.methods.stream().filter(m->m.name.equals("just_scale_it$writePocket")).findFirst().orElseThrow();
        boolean writesFactor=false;
        for(var instruction:save.instructions)if(instruction instanceof MethodInsnNode call) {
            // An allowlist makes indirect capability/world probes fail too. Saving only reads
            // the presence flag and writes the cached factor; no level/storage interaction.
            boolean safe=(call.owner.equals(base+"pocket/PocketRules")&&call.name.equals("present"))
                    ||(call.owner.equals("net/minecraft/nbt/CompoundTag")&&call.name.equals("putDouble"));
            if(!safe)throw new AssertionError("Unsafe call during pocket save: "+call.owner+"."+call.name);
            writesFactor|=call.name.equals("putDouble");
        }
        if(!writesFactor)throw new AssertionError("Cached factor must still be saved");
        var integration=read(base+"pocket/PocketIntegration");
        var sync=integration.methods.stream().filter(m->m.name.equals("syncSide")).findFirst().orElseThrow();
        int probes=0;
        for(var instruction:sync.instructions)if(instruction instanceof MethodInsnNode call&&call.name.equals("getCapability")) {
            if(!call.desc.contains("Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;"))
                throw new AssertionError("Capability discovery must supply the existing block state/entity");
            probes++;
        }
        if(probes!=2)throw new AssertionError("Both FE and fluid probes must use supplied state/entity");
        System.out.println("Pocket save safety: cached NBT only; FE/fluid discovery uses supplied block entity");
    }
}

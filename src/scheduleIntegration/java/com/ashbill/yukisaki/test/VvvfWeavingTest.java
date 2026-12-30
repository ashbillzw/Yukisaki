package com.ashbill.yukisaki.test;

import com.ashbill.yukisaki.compat.vvvf.TrainSyncModel;
import io.netty.buffer.Unpooled;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.lwjgl.openal.AL10;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import com.ashbill.yukisaki.compat.vvvf.TrainVoice;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.Opcodes;

final class VvvfWeavingTest {
    static void run() throws Exception {
        var records = List.of(new TrainSyncModel.Update(new UUID(1, 2), -1, 0, false, 100),
                new TrainSyncModel.Update(new UUID(3, 4), 12.5, 4, true, 200),
                new TrainSyncModel.Update(new UUID(5, 6), 0, 1, false, 100));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            TrainSyncModel.encode(new TrainSyncModel(records), buf);
            if (buf.readableBytes() != 17 + 26 + 25 || !TrainSyncModel.decode(buf).updates().equals(records))
                throw new AssertionError("VVVF .12 packet mismatch");
        } finally {
            buf.release();
        }

        String entity = "com.simibubi.create.content.trains.entity.";
        for (String target : new String[]{
                entity + "TrainStatus", entity + "CarriageContraptionEntity", entity + "CarriageSounds",
                entity + "Train", "com.simibubi.create.content.contraptions.AbstractContraptionEntity",
                "createvvvfsim.FSmoother", "createvvvfsim.TrainData",
                "createvvvfsim.Configs", "createvvvfsim.CommonEvents", "createvvvfsim.ServerEvents",
                "createvvvfsim.ClientEvents", "createvvvfsim.TrainStatus", "genengine.VVVFSoundGen",
                "genengine.SoundEngine", "mixer.RemasteredMixer", "mixer.PerfectedMixer"}) {
            byte[] bytes = ScheduleMixinHost.transform(target);
            var node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            if (!new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains("com/ashbill/yukisaki/compat/vvvf"))
                throw new AssertionError("Missing VVVF integration: " + target);
            if (target.equals("genengine.SoundEngine")) checkCompletions(node);
            if (target.equals("createvvvfsim.FSmoother")) checkFilters(node);
            if (target.equals(entity + "CarriageContraptionEntity")) {
                var tick = node.methods.stream().filter(m -> m.name.equals("tickContraption")).findFirst().orElseThrow();
                int hooks = 0;
                for (var insn : tick.instructions)
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                            && (call.name.contains("yukisaki$sound") || call.name.contains("yukisaki$particles"))) hooks++;
                if (hooks != 2) throw new AssertionError("Missing sound/particle hooks: " + hooks);
            }
            if (target.equals(entity + "TrainStatus") && node.methods.stream().noneMatch(m -> m.name.equals("sendEvent")))
                throw new AssertionError("Upstream event mixin missing");
            for (var method : node.methods) {
                if (!method.name.equals("sendEvent")) continue;
                for (var insn : method.instructions)
                    if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD && f.name.equals("speed"))
                        throw new AssertionError("VVVF can still overwrite speed");
            }
            System.out.println("Verified VVVF mixins: " + target);
        }
    }

    // Run the woven callback without starting the upstream mixer or opening a sound device.
    public static final class Buffers {
        public static final Object mix_lock = new Object();
        public static final boolean is_run = true;
        public static final int source_id = 7, buffer_cnt = 4;
        public static final ByteBuffer[] out_buffer = new ByteBuffer[buffer_cnt];
        static boolean valid;
        static int processed, feeds;

        public static boolean alIsSource(int id) { return valid && id == source_id; }
        public static int alGetSourcei(int id, int key) {
            if (!alIsSource(id) || key != AL10.AL_BUFFERS_PROCESSED) throw new AssertionError("Bad queue query");
            return processed;
        }
        public static void feed(ByteBuffer buffer) {
            if (!valid || processed == 0 || buffer != out_buffer[feeds % buffer_cnt])
                throw new AssertionError("Invalid VVVF dequeue or skipped buffer");
            feeds++;
            processed = 0; // After an underrun, restarting playback reuses all queued buffers.
        }
    }

    private static void checkCompletions(ClassNode node) throws Exception {
        String fixture = Buffers.class.getName().replace('.', '/');
        node.methods.removeIf(m -> m.name.equals("<clinit>"));
        for (var m : node.methods) {
            if (!m.name.equals("mixTask") && !m.name.contains("skipStaleCompletion")) continue;
            for (var insn : m.instructions) {
                if (insn instanceof FieldInsnNode f && !f.name.equals("tail_ptr")
                        && (f.owner.equals(node.name) || f.owner.equals("utils/ALlib"))) f.owner = fixture;
                if (insn instanceof MethodInsnNode c && (c.owner.equals("org/lwjgl/openal/AL10")
                        || c.owner.equals("utils/ALlib"))) c.owner = fixture;
            }
        }
        var callback = define(node).getMethod("mixTask");
        for (int i = 0; i < Buffers.buffer_cnt; i++) Buffers.out_buffer[i] = ByteBuffer.allocate(1);
        Buffers.feeds = 0;
        Buffers.valid = false;
        callback.invoke(null);
        Buffers.valid = true;
        Buffers.processed = 4;
        for (int i = 0; i < 4; i++) callback.invoke(null);
        if (Buffers.feeds != 1) throw new AssertionError("Stale completions after VVVF restart");
        Buffers.processed = 1;
        callback.invoke(null);
        if (Buffers.feeds != 2) throw new AssertionError("Valid completion lost after restart");
    }

    private static Class<?> define(ClassNode node) {
        var writer = new ClassWriter(0);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        return new ClassLoader(VvvfWeavingTest.class.getClassLoader()) {
            Class<?> define() { return defineClass(null, bytes, 0, bytes.length); }
        }.define();
    }

    private static void checkFilters(ClassNode node) throws Exception {
        // Supply only the sample window. Forge config isn't loaded in this isolated JVM.
        node.methods.removeIf(m -> m.name.equals("<clinit>"));
        node.fields.stream().filter(f -> f.name.equals("speeds_length")).findFirst().orElseThrow().value = 5;
        var type = define(node);
        var reset = type.getMethod("reloadF", double.class);
        var step = type.getMethod("smoothF", double.class);
        var a = (TrainVoice.Drive) type.getConstructor().newInstance();
        var b = (TrainVoice.Drive) type.getConstructor().newInstance();
        a.yukisaki$limits(50, 1, 3);
        b.yukisaki$limits(20, 2, 1);
        reset.invoke(a, 0d);
        reset.invoke(b, 99d);
        for (int i = 0; i < 3; i++) {
            double up = (double) step.invoke(a, 40d);
            double down = (double) step.invoke(b, 0d);
            if (up != (i < 2 ? 0 : 0.02) || down != (i < 2 ? 1 : 0.9))
                throw new AssertionError("Shared drive limits or invalid reset: " + up + ", " + down);
        }
        if (Math.abs(a.yukisaki$traction(0.02, true) - 0.006) > 1e-9
                || Math.abs(b.yukisaki$traction(0.9, true) - 0.99) > 1e-9)
            throw new AssertionError("Incorrect traction smoothing");
    }
}

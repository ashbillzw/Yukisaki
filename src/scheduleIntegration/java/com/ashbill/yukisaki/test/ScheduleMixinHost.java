package com.ashbill.yukisaki.test;

import cpw.mods.jarhandling.SecureJar;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.jar.JarFile;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.VersionInfo;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.fml.loading.moddiscovery.ModFileParser;
import net.minecraftforge.fml.loading.moddiscovery.ModInfo;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.EnvironmentStateTweaker;
import org.spongepowered.asm.mixin.Mixins;

/** Applies the shipped Mixin configuration to the mapped Create class without starting a game. */
public final class ScheduleMixinHost {
    static byte[] transform(String target) throws IOException {
        byte[] bytes = Launch.classLoader.getClassBytes(target);
        for (var transformer : Launch.classLoader.getTransformers())
            bytes = transformer.transform(target, target, bytes);
        return bytes;
    }

    private static void checkSleepHook(String target, String... methods) throws IOException {
        var node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(transform(target)).accept(node, 0);
        var missing = new ArrayList<>(List.of(methods));
        for (var method : node.methods)
            for (var insn : method.instructions)
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals(node.name)
                        && (call.name.contains("yukisaki$activePlayers") || call.name.contains("yukisaki$refreshSleep")))
                    missing.remove(method.name);
        if (!missing.isEmpty()) throw new AssertionError(target + " missing sleep hooks: " + missing);
        System.out.println("Verified sleep hooks: " + target);
    }

    private static void checkBlazeStove() throws IOException {
        String target = "plus.dragons.createcentralkitchen.content.contraptions.blazeStove.BlazeStoveBlockEntity";
        var node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(transform(target)).accept(node, 0);
        var calls = new ArrayList<String>();
        for (var method : node.methods)
            for (var insn : method.instructions)
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.equals("vectorwing/farmersdelight/common/utility/ItemUtils"))
                    calls.add(call.name);
        if (calls.contains("isInventoryEmpty") || !calls.containsAll(List.of("doesInventoryHaveItems", "dropItems")))
            throw new AssertionError("Unexpected Blaze Stove calls: " + calls);
        System.out.println("Verified Central Kitchen Blaze Stove: " + calls);
    }

    private static void checkEditor(byte[] gui) {
        var node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(gui).accept(node, 0);
        var missing = new ArrayList<>(List.of("render", "action"));
        for (var method : node.methods)
            for (var insn : method.instructions)
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.equals("com/ashbill/yukisaki/schedule/client/EnRoutePanel"))
                    missing.remove(call.name);
        if (!missing.isEmpty()) throw new AssertionError("Missing EnRoutePanel calls: " + missing);
    }

    private static void checkMusic(String name, String... hooks) throws IOException {
        var node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(transform("com.github.tartaricacid.netmusic." + name)).accept(node, 0);
        var missing = new ArrayList<>(List.of(hooks));
        for (var method : node.methods) {
            missing.remove(method.name);
            for (var insn : method.instructions)
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.equals("com/ashbill/yukisaki/schedule/music/MusicBroadcast"))
                    missing.remove(call.name);
        }
        if (!missing.isEmpty()) throw new AssertionError(name + " missing: " + missing);
        System.out.println("Verified Net Music mixins: " + name);
    }

    public static void main(String[] args) throws Exception {
        // Supply the mod list used by the production config plugin in this isolated JVM.
        FMLPaths.loadAbsolutePaths(Path.of("").toAbsolutePath());
        var version = FMLLoader.class.getDeclaredField("versionInfo");
        version.setAccessible(true);
        version.set(null, new VersionInfo(args[2], args[3], "", "net.minecraftforge"));
        var create = new ModFile(SecureJar.from(Path.of(args[1])), null, ModFileParser::modsTomlParser);
        var mods = new ArrayList<>(List.of(create));
        boolean audio = args.length > 6;
        for (int i = 4; i < args.length; i++)
            mods.add(new ModFile(SecureJar.from(Path.of(args[i])), null, ModFileParser::modsTomlParser));
        LoadingModList.of(mods, mods.stream().flatMap(m -> m.getModInfos().stream()).map(ModInfo.class::cast).toList(), null);

        List<URL> urls = new ArrayList<>();
        for (String path : System.getProperty("java.class.path").split(File.pathSeparator))
            urls.add(Path.of(path).toUri().toURL());
        try (var jar = new JarFile(args[0])) {
            String manifest = jar.getManifest().getMainAttributes().getValue("MixinConfigs");
            if (manifest == null) throw new AssertionError("Missing MixinConfigs in " + args[0]);
            var configs = List.of(manifest.split("\\s*,\\s*"));
            Launch.classLoader = new LaunchClassLoader(urls.toArray(URL[]::new)) {
                @Override public InputStream getResourceAsStream(String name) {
                    if (!configs.contains(name)) return super.getResourceAsStream(name);
                    var entry = jar.getJarEntry(name);
                    if (entry == null) throw new AssertionError("Missing packaged Mixin config: " + name);
                    try { return jar.getInputStream(entry); }
                    catch (IOException e) { throw new UncheckedIOException(e); }
                }
            };
            Launch.classLoader.addClassLoaderExclusion("net.minecraftforge.");
            Launch.classLoader.addClassLoaderExclusion("com.ashbill.yukisaki.mixin.YukisakiMixinPlugin");
            Launch.blackboard = new HashMap<>();
            Launch.blackboard.put("TweakClasses", new ArrayList<String>());
            Launch.blackboard.put("Tweaks", new ArrayList<>());
            Thread.currentThread().setContextClassLoader(Launch.classLoader);
            MixinBootstrap.init();
            var side = audio ? org.spongepowered.asm.mixin.MixinEnvironment.Side.CLIENT
                    : org.spongepowered.asm.mixin.MixinEnvironment.Side.SERVER;
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().setSide(side);
            org.spongepowered.asm.mixin.MixinEnvironment.getDefaultEnvironment().setSide(side);
            if (audio) Mixins.addConfiguration("create_vvvf_simulator.mixins.json");
            configs.forEach(Mixins::addConfiguration);
            new EnvironmentStateTweaker().getLaunchArguments();

            if (audio) {
                transform("com.simibubi.create.content.decoration.slidingDoor.SlidingDoorMovementBehaviour");
                transform("com.simibubi.create.content.trains.entity.Train");
                HeatReadTest.run();
                checkBlazeStove();
                VvvfWeavingTest.run();
                checkMusic("network.NetworkHandler", "route");
                checkMusic("network.message.MusicToClientMessage", "yukisaki$getTimeSecond", "yukisaki$getUrl",
                        "yukisaki$getRawUrl", "yukisaki$getSongName");
                checkMusic("compat.tlm.message.MaidMusicToClientMessage", "yukisaki$getEntityId", "yukisaki$getUrl",
                        "yukisaki$getTimeSecond", "yukisaki$getRawUrl", "yukisaki$getSongName");
                checkMusic("compat.tlm.message.MaidStopMusicMessage", "yukisaki$getEntityId");
                checkMusic("client.audio.NetMusicSound", "yukisaki$setElapsedTicks");
                for (String type : List.of("ScheduleScreen", "destination.ChangeThrottleInstruction")) {
                    String target = "com.simibubi.create.content.trains.schedule." + type;
                    byte[] gui = transform(target);
                    if (type.equals("ScheduleScreen")) checkEditor(gui);
                    System.out.println("Verified schedule editor mixins: " + type + " " + gui.length);
                }
                return;
            }
            checkSleepHook("com.corosus.watut.PlayerStatusManagerServer", "handleIdleState");
            checkSleepHook("net.minecraft.server.players.SleepStatus", "update", "areEnoughDeepSleeping");
            String pkg = "com.simibubi.create.content.trains.schedule.";
            Class<?> anchor = Class.forName(pkg + "ScheduleRuntime$State", false, ScheduleMixinHost.class.getClassLoader());
            var lookup = MethodHandles.privateLookupIn(anchor, MethodHandles.lookup());
            for (String target : List.of(pkg + "ScheduleEntry", pkg + "ScheduleRuntime")) {
                lookup.defineClass(transform(target));
            }
            ScheduleAuditRegression.checkHooks();
            ScheduleEntryRegression.run();
            ScheduleAuditRegression.run();
        }
    }
}

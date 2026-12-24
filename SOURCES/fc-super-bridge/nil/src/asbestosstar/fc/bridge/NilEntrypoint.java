package asbestosstar.fc.bridge;

import asbestosstar.bootstrap.BootstrapCommon;
import asbestosstar.bootstrap.minecraft.MinecraftCommonStartup;
import asbestosstar.bootstrap.sm.util.SpongeMixinUtils;
import java.io.IOException;
import java.lang.instrument.*;
import java.nio.file.*;
import java.security.ProtectionDomain;
import java.util.*;
import java.util.jar.JarFile;

/** Standalone NilLoader premain, before the agent freezes its transformer list. */
public final class NilEntrypoint implements Runnable {
    @Override public void run() {
        for (String host : List.of("net/fabricmc/loader/api/FabricLoader", "cpw/mods/modlauncher/Launcher",
                "net/neoforged/fml/loading/FMLLoader")) {
            if (ClassLoader.getSystemResource(host + ".class") != null) return;
        }
        try {
            // NilLoader 1.4.1 exposes registration but not its Instrumentation handle.
            var field = Class.forName("nilloader.NilAgent").getDeclaredField("instrumentation");
            field.setAccessible(true);
            var agent = (Instrumentation) field.get(null);
            var dir = Files.createTempDirectory("fc-nil-");
            dir.toFile().deleteOnExit();
            // Resolve the host logger before JBoss Modules' queued LoggerFinder becomes visible.
            System.getLogger(NilEntrypoint.class.getName());
            Path platform = extract(dir, "vanilla");
            append(agent, platform);
            var runtime = new ArrayList<Path>();
            for (String name : List.of("asm", "asm-tree", "asm-analysis", "asm-commons", "asm-util", "fabric-mixin"))
                runtime.add(extract(dir, "boot/" + name));
            String side = ClassLoader.getSystemResource("net/minecraft/client/main/Main.class") == null ? "server" : "client";
            var configs = new LinkedHashSet<String>();
            var names = new LinkedHashSet<String>();
            var candidates = new LinkedHashMap<Path, Declarations>();
            // vanilla.bin replaces the first (host-provided Extras) platform payload.
            for (Path path : Payload.GAME.stream().skip(1).toList()) {
                append(agent, path);
                Declarations.read(path, side).ifPresent(d -> {
                    candidates.put(path, d);
                    configs.addAll(d.mixins());
                    if (!d.requiresAgent()) names.addAll(d.transformers());
                });
            }
            Path mods = Path.of("mods");
            if (Files.isDirectory(mods)) try (var files = Files.list(mods)) {
                for (Path path : files.filter(Files::isRegularFile).filter(Declarations::isModArchive).sorted().toList()) {
                    var mod = Declarations.read(path, side);
                    if (mod.isEmpty()) continue;
                    append(agent, path);
                    candidates.put(path, mod.get());
                    configs.addAll(mod.get().mixins());
                    if (!mod.get().requiresAgent()) names.addAll(mod.get().transformers());
                }
            }
            publishMetadata(candidates);
            if (side.equals("client")) publishClientAssets(platform, candidates.keySet());
            Startup.initialize(agent, runtime, names, configs);
        } catch (Exception | LinkageError failure) {
            throw new IllegalStateException("Cannot initialize FeatureCreep on standalone NilLoader 1.4.1", failure);
        }
    }

    // NilLoader 1.4.1 burns mods before premain. Replace only its immutable snapshot,
    // never the entrypoint or class-source registries. FC still owns startup.
    private static void publishMetadata(Map<Path, Declarations> candidates) throws ReflectiveOperationException {
        if (candidates.isEmpty()) return;
        var modsField = Class.forName("nilloader.NilAgent").getDeclaredField("mods");
        modsField.setAccessible(true);
        var mods = (Map<?, ?>) modsField.get(null);
        var metadata = Class.forName("nilloader.api.NilMetadata").getConstructor(String.class, String.class,
                String.class, String.class, String.class, Map.class, java.io.File.class);
        var snapshot = new LinkedHashMap<Object, Object>(mods);
        var sources = new HashMap<String, Path>();
        for (var entry : candidates.entrySet()) {
            var d = entry.getValue();
            if (mods.containsKey(d.id())) continue; // Existing native metadata wins.
            var previous = sources.putIfAbsent(d.id(), entry.getKey());
            if (previous != null) throw new IllegalArgumentException("Duplicate FeatureCreep ID " + d.id()
                    + " in " + previous + " and " + entry.getKey());
            snapshot.put(d.id(), metadata.newInstance(d.id(), d.displayName(), "", "", d.version(),
                    Map.of(), entry.getKey().toAbsolutePath().toFile()));
        }
        if (sources.isEmpty()) return;
        var impl = mods.getClass().getDeclaredField("impl");
        impl.setAccessible(true);
        impl.set(mods, Map.copyOf(snapshot));
    }

    static void publishClientAssets(Path platform, Collection<Path> modules) throws IOException {
        var archives = new LinkedHashSet<Path>();
        archives.add(platform.toRealPath());
        for (Path path : modules) archives.add(path.toRealPath());
        int count = 0;
        for (Path path : archives) {
            try (var jar = new JarFile(path.toFile())) {
                if (jar.stream().anyMatch(e -> !e.isDirectory() && e.getName().startsWith("assets/")))
                    System.setProperty("featurecreep.nil.assets." + count++, path.toString());
            }
        }
        System.setProperty("featurecreep.nil.assets.count", Integer.toString(count));
    }

    private static void append(Instrumentation agent, Path jar) throws IOException {
        agent.appendToSystemClassLoaderSearch(new JarFile(jar.toFile()));
    }

    private static Path extract(Path dir, String name) throws IOException {
        Path out = dir.resolve(Path.of(name).getFileName() + ".jar");
        out.toFile().deleteOnExit();
        try (var in = NilEntrypoint.class.getResourceAsStream("/META-INF/featurecreep/" + name + ".bin")) {
            if (in == null) throw new IOException("Missing NilLoader runtime component: " + name);
            Files.copy(in, out);
        }
        return out;
    }

    // Link bootstrap classes only after vanilla.bin is visible to the application loader.
    private static final class Startup {
        static void initialize(Instrumentation agent, List<Path> runtime, Set<String> names, Set<String> configs) throws Exception {
            BootstrapCommon.instrument = agent;
            BootstrapCommon.agent_activated = true;
            SpongeMixinUtils.installRuntimeJars(runtime);
            System.setProperty("featurecreep.nil.bridge", "true");
            if (!names.isEmpty()) {
                var chain = new ByteChain(names);
                // NilAgent's transformer is already installed, so this runs after Mixin.
                agent.addTransformer(new ClassFileTransformer() {
                    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type,
                            ProtectionDomain domain, byte[] bytes) {
                        if (loader != ClassLoader.getSystemClassLoader() || name == null || type != null
                                || !chain.accepts(name.replace('/', '.'))) return null;
                        return chain.transform(loader, name, bytes, ignored -> {});
                    }
                });
                for (String name : names) System.setProperty("featurecreep.nil.transformer." + name, "true");
            }
            SpongeMixinUtils.setStandaloneConfigs(configs);
            MinecraftCommonStartup.bootstrap();
        }
    }
}

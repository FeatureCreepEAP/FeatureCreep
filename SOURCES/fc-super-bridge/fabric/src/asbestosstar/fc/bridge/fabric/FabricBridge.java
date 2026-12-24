package asbestosstar.fc.bridge.fabric;

import asbestosstar.fc.bridge.*;
import java.io.IOException;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.metadata.*;
import org.spongepowered.asm.mixin.Mixins;

/** Loader constructs language adapters before it resolves the platform Mixin resource. */
public final class FabricBridge implements LanguageAdapter, PreLaunchEntrypoint {
    private static final Set<String> configs = new LinkedHashSet<>();
    private static final Set<String> transformers = new LinkedHashSet<>();
    private record Pending(Path path, Declarations declaration) {}
    private static final Map<String, Pending> pending = new LinkedHashMap<>();
    private static final Set<Path> archives = new LinkedHashSet<>();
    private static boolean ready, launched;

    public FabricBridge() throws IOException {
        if (ready) return; // preLaunch constructs a second instance
        var loader = FabricLoader.getInstance();
        String side = loader.getEnvironmentType().name().toLowerCase(Locale.ROOT);
        for (Path path : Payload.GAME) {
            FabricLauncherBase.getLauncher().addToClassPath(path);
            archives.add(path.toRealPath());
            Declarations.read(path, side).ifPresent(d -> {
                queue(loader, path, d);
                collect(d);
            });
        }
        var nativePaths = new HashSet<Path>();
        for (var mod : loader.getAllMods()) {
            var origin = mod.getOrigin();
            if (origin.getKind() == net.fabricmc.loader.api.metadata.ModOrigin.Kind.PATH)
                for (Path p : origin.getPaths()) nativePaths.add(p.toAbsolutePath().normalize());
        }
        Path mods = loader.getGameDir().resolve("mods");
        if (Files.isDirectory(mods)) try (var files = Files.list(mods)) {
            for (Path path : files.filter(Files::isRegularFile).sorted().toList()) {
                String name = path.getFileName().toString();
                if (name.startsWith(".") || !Declarations.isModArchive(path)) continue;
                var declaration = Declarations.read(path, side);
                if (declaration.isEmpty()) continue;
                if (!nativePaths.contains(path.toAbsolutePath().normalize())) {
                    try (var jar = new JarFile(path.toFile(), false)) {
                        if (jar.getEntry("fabric.mod.json") != null) continue; // excluded by Loader
                    }
                    queue(loader, path, declaration.get());
                    FabricLauncherBase.getLauncher().addToClassPath(path);
                }
                archives.add(path.toRealPath());
                collect(declaration.get());
            }
        }
        ready = true;
        System.setProperty("featurecreep.fabric.bridge", "true");
    }

    private static void queue(FabricLoader loader, Path path, Declarations d) {
        if (loader.isModLoaded(d.id()))
            throw new IllegalStateException("FC ID already registered by Fabric: " + d.id() + " in " + path);
        var previous = pending.putIfAbsent(d.id(), new Pending(path, d));
        if (previous != null)
            throw new IllegalStateException("Duplicate FC ID " + d.id() + ": " + previous.path() + " and " + path);
    }

    // Language adapter construction iterates Loader's mods list. Wait until preLaunch
    // before adding containers; dependency resolution has already finished by then.
    private static void registerContainers() {
        if (pending.isEmpty()) return;
        var loader = FabricLoader.getInstance();
        try {
            var create = ModCandidateImpl.class.getDeclaredMethod("createPlain", List.class,
                    LoaderModMetadata.class, boolean.class, Collection.class);
            var add = loader.getClass().getDeclaredMethod("addMod", ModCandidateImpl.class);
            create.setAccessible(true);
            add.setAccessible(true);
            var versions = new VersionOverrides();
            var dependencies = new DependencyOverrides(loader.getConfigDir());
            var candidates = new ArrayList<ModCandidateImpl>();
            for (var item : pending.values()) {
                var d = item.declaration();
                if (loader.isModLoaded(d.id())) throw new IllegalStateException("Fabric ID collision: " + d.id());
                // Let Loader validate the exact ID and parse non-semantic versions as usual.
                String json = "{\"schemaVersion\":1,\"id\":" + quote(d.id()) + ",\"name\":" + quote(d.displayName())
                        + ",\"version\":" + quote(d.version()) + "}";
                var input = new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                var metadata = ModMetadataParser.parseMetadata(input, item.path().toString(), List.of(),
                        versions, dependencies, loader.isDevelopmentEnvironment());
                candidates.add((ModCandidateImpl) create.invoke(null, List.of(item.path()), metadata, false, List.of()));
            }
            for (var candidate : candidates) add.invoke(loader, candidate);
            System.out.println("[FC Fabric] Registered containers: " + pending.keySet());
            pending.clear();
        } catch (ReflectiveOperationException | ParseMetadataException e) {
            throw new IllegalStateException("Cannot register FC containers with Fabric Loader", e);
        }
    }

    // Fabric API enumerates containers, not the extra GAME jars added to Knot.
    // Publish only unowned archives across the loader/game classloader boundary.
    static void publishClientAssets(FabricLoader loader) throws IOException {
        var owned = new HashSet<Path>();
        if (loader.isModLoaded("fabric-resource-loader-v1")) {
            for (var mod : loader.getAllMods()) {
                var origin = mod.getOrigin();
                if (origin.getKind() == net.fabricmc.loader.api.metadata.ModOrigin.Kind.PATH)
                    for (Path path : origin.getPaths())
                        if (Files.isRegularFile(path)) owned.add(path.toRealPath());
            }
        }
        int count = 0;
        for (Path path : archives) {
            if (owned.contains(path)) continue;
            try (var jar = new JarFile(path.toFile(), false)) {
                if (jar.stream().anyMatch(e -> !e.isDirectory() && e.getName().startsWith("assets/")))
                    System.setProperty("featurecreep.fabric.assets." + count++, path.toString());
            }
        }
        System.setProperty("featurecreep.fabric.assets.count", Integer.toString(count));
    }

    private static String quote(String value) {
        var out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            if (c < 32 || c == '"' || c == '\\') out.append(String.format("\\u%04x", (int)c));
            else out.append(c);
        }
        return out.append('"').toString();
    }

    private static void collect(Declarations declaration) {
        configs.addAll(declaration.mixins());
        if (!declaration.requiresAgent()) transformers.addAll(declaration.transformers());
    }

    @Override public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        return LanguageAdapter.getDefault().create(mod, value, type);
    }

    @Override public void onPreLaunch() {
        if (launched) return;
        launched = true;
        registerContainers();
        var loader = FabricLoader.getInstance();
        if (loader.getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
            try {
                publishClientAssets(loader);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException("Cannot discover FeatureCreep client assets", e);
            }
        }
        var known = new LinkedHashSet<String>();
        Mixins.getConfigs().forEach(config -> known.add(config.getName()));
        for (String config : configs) if (known.add(config)) Mixins.addConfiguration(config);
        known.add("featurecreepimpl.mixins.json");
        System.setProperty("featurecreep.bridge.mixins", String.join(",", known));
        if (transformers.isEmpty()) return;
        try {
            install(FabricLauncherBase.getLauncher().getTargetClassLoader());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.err.println("[FC Fabric] Knot dispatch unavailable; retaining agent fallback: " + e);
            return;
        }
        for (String name : transformers) System.setProperty("featurecreep.fabric.transformer." + name, "true");
        System.out.println("[FC Fabric] Knot post-Mixin transformers: " + transformers);
    }

    private static void install(ClassLoader loader) throws ReflectiveOperationException {
        Field delegate = loader.getClass().getDeclaredField("delegate");
        delegate.setAccessible(true);
        Object knot = delegate.get(loader);
        Field field = knot.getClass().getDeclaredField("mixinTransformer");
        field.setAccessible(true);
        Class<?> api = field.getType();
        Object original = field.get(knot);
        if (!api.isInterface() || !api.isInstance(original) || Modifier.isFinal(field.getModifiers()))
            throw new IllegalStateException("Unsupported Knot transformer");
        Method bytes = api.getMethod("transformClassBytes", String.class, String.class, byte[].class);
        var chain = new ByteChain(transformers);
        Object proxy = Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[]{api}, (self, method, args) -> {
            Object result;
            try { result = method.invoke(original, args); }
            catch (InvocationTargetException e) { throw e.getCause(); }
            if (method.equals(bytes) && args[2] != null && result instanceof byte[] input && args[1] instanceof String name
                    && !name.startsWith("asbestosstar.fc.bridge.") && chain.accepts(name)) {
                byte[] changed = chain.transform(loader, name.replace('.', '/'), input, ignored -> {});
                if (changed != null) return changed;
            }
            return result;
        });
        field.set(knot, proxy);
        if (field.get(knot) != proxy) throw new IllegalStateException("Knot rejected proxy");
    }
}

package asbestosstar.fc.bridge.forge;

import cpw.mods.jarhandling.SecureJar;
import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;
import asbestosstar.fc.bridge.Declarations;
import asbestosstar.fc.bridge.Payload;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.jar.JarFile;

import java.util.jar.Manifest;

public final class ForgeBridge implements ITransformationService {
    @Override public String name() { return "featurecreep"; }
    @Override public void onLoad(IEnvironment environment, Set<String> others) {}
    @Override public void initialize(IEnvironment environment) {}

    // ModLauncher requires fixed targets; FC's generic byte callbacks don't supply them.
    @Override public List<ITransformer> transformers() { return List.of(); }

    @Override public List<Resource> beginScanning(IEnvironment environment) {
        String target = environment.getProperty(IEnvironment.Keys.LAUNCHTARGET.get())
                .orElse("").toLowerCase(Locale.ROOT);
        if (!target.contains("client") && !target.contains("server")) return List.of();
        Path mods = environment.getProperty(IEnvironment.Keys.GAMEDIR.get()).orElse(Path.of(".")).resolve("mods");
        if (!Files.isDirectory(mods)) return List.of();
        try {
            var names = new LinkedHashSet<String>();
            var resources = scan(mods, target.contains("server") ? "server" : "client", names);
            if (!names.isEmpty()) ForgeDispatch.install(environment, names);
            return resources;
        } catch (IOException e) {
            throw new UncheckedIOException("FeatureCreep discovery failed in " + mods, e);
        }
    }

    private static boolean isNative(JarFile jar) throws IOException {
        var manifest = jar.getManifest();
        return jar.getEntry("META-INF/mods.toml") != null || (manifest != null &&
                "MOD".equalsIgnoreCase(manifest.getMainAttributes().getValue("FMLModType")));
    }

    public static boolean isNative(Path path) {
        try (var jar = new JarFile(path.toFile(), false)) { return isNative(jar); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static List<Path> candidates(Path mods) throws IOException {
        var candidates = new ArrayList<>(Payload.GAME);
        try (var paths = Files.list(mods)) {
            candidates.addAll(paths.filter(Files::isRegularFile)
                    .filter(Declarations::isModArchive).sorted().toList());
        }
        return candidates;
    }

    public static boolean containerCandidate(JarFile jar) throws IOException {
        return !isNative(jar) && jar.getEntry("META-INF/services/" + ITransformationService.class.getName()) == null
                && (jar.getManifest() == null || jar.getManifest().getMainAttributes().getValue("FMLModType") == null);
    }

    static List<Resource> scan(Path mods, String side) throws IOException {
        return scan(mods, side, new LinkedHashSet<>());
    }

    private static List<Resource> scan(Path mods, String side, Set<String> names) throws IOException {
        boolean agent = false;
        List<SecureJar> game = new ArrayList<>();
        Set<String> configs = new LinkedHashSet<>();
        Set<String> nativeConfigs = new HashSet<>();
        Set<String> ids = new HashSet<>();
        // Only the universal envelope supplies the FML locator. Standalone scans still own GAME.
        boolean locator = ForgeBridge.class.getResource("/asbestosstar/fc/bridge/ForgeLocator.class") != null;
        for (Path path : candidates(mods)) {
            boolean container;
            boolean nativeMod;
            try (JarFile jar = new JarFile(path.toFile(), false)) {
                Manifest manifest = jar.getManifest();
                if (manifest != null) {
                    var attributes = manifest.getMainAttributes();
                    String existing = attributes.getValue("MixinConfigs");
                    if (existing != null) Arrays.stream(existing.split(",")).map(String::trim).forEach(nativeConfigs::add);
                }
                nativeMod = isNative(jar);
                container = locator && containerCandidate(jar);
                if (jar.getEntry("META-INF/services/" + ITransformationService.class.getName()) != null) continue;
            }
            var declaration = Declarations.read(path, side);
            if (!nativeMod && (declaration.isPresent() ? !container : Payload.GAME.contains(path)))
                game.add(SecureJar.from(path));
            if (declaration.isEmpty()) continue;
            var mod = declaration.get();
            if (!ids.add(mod.id())) throw new IOException("Duplicate FeatureCreep id " + mod.id() + " in " + path);
            configs.addAll(mod.mixins());
            agent |= mod.requiresAgent();
            names.addAll(mod.transformers());
        }
        if (agent) names.clear(); // Instrumentation installs the whole chain.
        configs.removeAll(nativeConfigs);
        if (!configs.isEmpty()) game.add(SecureJar.from(MixinManifest.create(configs)));
        return game.isEmpty() ? List.of() : List.of(new Resource(IModuleLayerManager.Layer.GAME, game));
    }

}

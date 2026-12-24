package asbestosstar.fc.bridge.sponge;

import asbestosstar.fc.bridge.Declarations;
import asbestosstar.fc.bridge.Payload;
import asbestosstar.fc.bridge.forge.ForgeDispatch;
import asbestosstar.fc.bridge.forge.MixinManifest;
import org.spongepowered.plugin.Environment;
import org.spongepowered.plugin.blackboard.Keys;
import org.spongepowered.plugin.builtin.jvm.JVMPluginResource;
import org.spongepowered.plugin.discovery.PluginResourceLocator;
import org.spongepowered.plugin.discovery.UnknownResourceStrategy;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

/** Supplies FC resources before SpongeVanilla constructs ModLauncher's GAME layer. */
public final class SpongeBridge implements PluginResourceLocator {
    private List<Result> resources;
    @Override public String name() { return "featurecreep"; }

    @Override public synchronized Collection<Result> locatePluginResources(Environment env) throws Exception {
        if (resources != null) return resources;
        var candidates = new LinkedHashSet<>(Payload.GAME);
        for (Path dir : env.blackboard().get(Keys.PLUGIN_DIRECTORIES)) {
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                files.filter(Files::isRegularFile).filter(Declarations::isModArchive)
                        .sorted().forEach(candidates::add);
            }
        }
        var ids = new HashSet<String>();
        var plugins = new ArrayList<Declarations>();
        var configs = new LinkedHashSet<String>();
        var nativeConfigs = new LinkedHashSet<String>();
        var names = new LinkedHashSet<String>();
        var result = new ArrayList<Result>();
        Path modules = null;
        boolean agent = false;
        for (Path path : candidates) {
            try (var jar = new JarFile(path.toFile(), false)) {
                if (jar.getEntry("META-INF/featurecreep/game.list") != null) continue;
                var declaration = Declarations.read(path, "server");
                if (declaration.isEmpty() && !Payload.GAME.contains(path)) continue;
                if (declaration.isPresent()) {
                    // Only runnable FC payloads belong in the module scan, not the platform agent or libraries.
                    if (Payload.GAME.contains(path)) {
                        if (modules == null) {
                            modules = Files.createTempDirectory("fc-sponge-mods-");
                            modules.toFile().deleteOnExit();
                        }
                        Path module = Files.copy(path, modules.resolve(path.getFileName()));
                        module.toFile().deleteOnExit();
                    }
                    var mod = declaration.get();
                    if (!ids.add(mod.id())) throw new IOException("Duplicate FeatureCreep id " + mod.id() + " in " + path);
                    if (jar.getEntry("META-INF/sponge_plugins.json") == null) {
                        if (!mod.id().matches("[a-z][a-z0-9_]{1,63}"))
                            throw new IOException("Invalid Sponge plugin ID " + mod.id() + " in " + path);
                        plugins.add(mod);
                    }
                    configs.addAll(mod.mixins());
                    names.addAll(mod.transformers());
                    agent |= mod.requiresAgent();
                }
                var manifest = jar.getManifest();
                if (manifest != null) {
                    String existing = manifest.getMainAttributes().getValue("MixinConfigs");
                    if (existing != null) Arrays.stream(existing.split(",")).map(String::trim).forEach(nativeConfigs::add);
                }
            }
            result.add(resource(env, path));
        }
        if (modules != null) System.setProperty("featurecreep.sponge.modules", modules.toString());
        if (!plugins.isEmpty()) result.add(resource(env, pluginMetadata(plugins)));
        configs.removeAll(nativeConfigs);
        if (!configs.isEmpty()) result.add(resource(env, MixinManifest.create(configs)));
        if (!agent && !names.isEmpty()) ForgeDispatch.installSponge(names);
        configs.addAll(nativeConfigs);
        System.setProperty("featurecreep.bridge.mixins", String.join(",", configs));
        System.setProperty("featurecreep.sponge.bridge", "true");
        System.out.println("[FC Sponge] GAME resources: " + result.size() + ", mixins: " + configs);
        return resources = List.copyOf(result);
    }

    // Sponge's java_plain loader accepts metadata-only plugins. FC owns every entrypoint.
    private static Path pluginMetadata(List<Declarations> plugins) throws IOException {
        var json = new StringJoiner(",", "{\"global\":{\"loader\":{\"name\":\"java_plain\",\"version\":\"1.0\"},"
                + "\"license\":\"NOASSERTION\"},\"plugins\":[", "]}");
        for (var mod : plugins) {
            json.add("{\"id\":\"" + mod.id() + "\",\"name\":" + quote(mod.displayName())
                    + ",\"version\":" + quote(mod.version()) + "}");
        }
        Path file = Files.createTempFile("fc-sponge-plugins-", ".jar");
        file.toFile().deleteOnExit();
        var manifest = new java.util.jar.Manifest();
        manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
        manifest.getMainAttributes().putValue("Automatic-Module-Name", "asbestosstar.fc.sponge.metadata");
        try (var jar = new java.util.jar.JarOutputStream(Files.newOutputStream(file), manifest)) {
            jar.putNextEntry(new java.util.jar.JarEntry("META-INF/sponge_plugins.json"));
            jar.write(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return file;
    }

    private static String quote(String text) {
        var result = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            if (c < 32) result.append(String.format("\\u%04x", (int) c));
            else {
                if (c == '\"' || c == '\\') result.append('\\');
                result.append(c);
            }
        }
        return result.append('\"').toString();
    }

    private static Result resource(Environment env, Path path) throws Exception {
        return new Result(JVMPluginResource.create(env, path), new UnknownResourceStrategy(false, true));
    }
}

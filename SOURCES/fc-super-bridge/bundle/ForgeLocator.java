package asbestosstar.fc.bridge;

import asbestosstar.fc.bridge.forge.ForgeBridge;
import java.util.Map;
import java.util.Optional;
import cpw.mods.jarhandling.JarMetadata;
import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.module.ModuleDescriptor;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import net.minecraftforge.forgespi.language.IConfigurable;
import net.minecraftforge.forgespi.locating.IModLocator;

public final class ForgeLocator extends AbstractModProvider implements IModLocator {
    @Override public String name() { return "FeatureCreep GAME payload"; }

    @Override public List<ModFileOrException> scanMods() {
        var files = new ArrayList<ModFileOrException>();
        String side = FMLLoader.getDist().isClient() ? "client" : "server";
        try {
            // Only Forge should offer these dependencies to JarJar, never NeoForge.
            try (var in = ForgeLocator.class.getResourceAsStream("/META-INF/featurecreep/forge-jarjar.bin")) {
                if (in != null) {
                    var dir = java.nio.file.Files.createTempDirectory("fc-forge-");
                    dir.toFile().deleteOnExit();
                    var carrier = dir.resolve("featurecreep-forge-deps.jar");
                    carrier.toFile().deleteOnExit();
                    java.nio.file.Files.copy(in, carrier);
                    files.add(createMod(carrier));
                }
            }
            for (var path : ForgeBridge.candidates(FMLPaths.MODSDIR.get())) {
                if (Payload.GAME.contains(path) && ForgeBridge.isNative(path)) {
                    files.add(createMod(path));
                    continue;
                }
                try (var jar = new JarFile(path.toFile(), false)) {
                    if (!ForgeBridge.containerCandidate(jar)) continue;
                }
                var fc = Declarations.read(path, side).orElse(null);
                if (fc == null) continue;
                var jar = SecureJar.from(source -> new Metadata(source, fc.containerId(), fc.version()), path);
                files.add(new ModFileOrException(new ModFile(jar, this, file -> describe((ModFile) file, fc), "MOD"), null));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Forge FC discovery", e);
        }
        return files;
    }

    // Low-code containers participate in FML discovery but do not invoke FC entrypoints.
    private static ModFileInfo describe(ModFile file, Declarations fc) {
        var mod = new Config(Map.of("modId", fc.containerId(), "displayName", fc.displayName(),
                "version", fc.version()), List.of());
        var config = new Config(Map.of("modLoader", "lowcodefml", "loaderVersion", "[1,)",
                "license", "Unspecified"), List.of(mod));
        return new ModFileInfo(file, config, ignored -> {}, List.of());
    }

    private record Config(Map<String, String> values, List<Config> mods) implements IConfigurable {
        @Override @SuppressWarnings("unchecked")
        public <T> Optional<T> getConfigElement(String... path) {
            return path.length == 1 ? Optional.ofNullable((T) values.get(path[0])) : Optional.empty();
        }
        @Override public List<Config> getConfigList(String... path) {
            return path.length == 1 && "mods".equals(path[0]) ? mods : List.of();
        }
    }

    private record Metadata(SecureJar jar, String name, String version) implements JarMetadata {
        @Override public ModuleDescriptor descriptor() {
            var builder = ModuleDescriptor.newAutomaticModule(name).packages(jar.getPackages());
            for (var service : jar.getProviders()) {
                if (!service.providers().isEmpty()) builder.provides(service.serviceName(), service.providers());
            }
            return builder.build();
        }
    }
}

package asbestosstar.fc.bridge.neo;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlParser;
import asbestosstar.fc.bridge.Declarations;
import asbestosstar.fc.bridge.Payload;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.moddiscovery.ModFile;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;
import net.neoforged.fml.loading.moddiscovery.ModJarMetadata;
import net.neoforged.fml.loading.moddiscovery.NightConfigWrapper;
import net.neoforged.fml.loading.moddiscovery.readers.JarModsDotTomlModFileReader;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.IModFileReader;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/** Supply in-memory metadata without rewriting the mod jar or loading any mod code. */
public final class FeatureReader implements IModFileReader {
    private static final String TOML = JarModsDotTomlModFileReader.MODS_TOML;

    @Override public int getPriority() { return DEFAULT_PRIORITY + 1; }

    static Declarations declarations(Path path) {
        if (!Files.isRegularFile(path)) return null;
        var side = FMLLoader.getCurrent().getDist().isClient() ? "client" : "server";
        try {
            return Declarations.read(path, side).orElse(null);
        } catch (IOException e) {
            throw new UncheckedIOException("Reading FeatureCreep metadata: " + path, e);
        }
    }

    @Override public IModFile read(JarContents jar, ModFileDiscoveryAttributes attributes) {
        var fc = declarations(jar.getPrimaryPath());
        if (fc == null) {
            if (!jar.containsFile(TOML) && Payload.GAME.contains(jar.getPrimaryPath()))
                return IModFile.create(jar, JarModsDotTomlModFileReader::manifestParser, IModFile.Type.GAMELIBRARY, attributes);
            return null;
        }
        Config config;
        if (jar.containsFile(TOML)) {
            if (fc.mixins().isEmpty()) return null;
            try (var stream = jar.openFile(TOML)) {
                config = new TomlParser().parse(stream);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        } else {
            if (jar.getManifest().getMainAttributes().getValue("FMLModType") != null) return null;
            config = Config.inMemory();
            config.set("license", "Unspecified");
            var mod = config.createSubConfig();
            mod.set("modId", fc.containerId());
            mod.set("displayName", fc.displayName());
            mod.set("version", fc.version());
            config.set("mods", List.of(mod));
        }
        List<Config> nativeMixins = config.getOrElse("mixins", List.of());
        var mixins = new ArrayList<>(nativeMixins);
        var missing = new LinkedHashSet<>(fc.mixins());
        for (var entry : nativeMixins) missing.remove(entry.get("config"));
        if (missing.isEmpty() && jar.containsFile(TOML)) return null;
        for (String name : missing) {
            var entry = config.createSubConfig();
            entry.set("config", name);
            mixins.add(entry);
        }
        config.set("mixins", mixins);
        System.out.println("[FC Neo] " + fc.id() + " added mixins " + missing);
        // FML resolves the GAME module by mod ID, not by the extracted jar filename.
        var metadata = new ModJarMetadata();
        var modFile = new ModFile(jar, metadata, file -> {
            var wrapper = new NightConfigWrapper(config);
            return new ModFileInfo((ModFile) file, wrapper, wrapper::setFile);
        }, attributes);
        metadata.setModFile(modFile);
        return modFile;
    }
}

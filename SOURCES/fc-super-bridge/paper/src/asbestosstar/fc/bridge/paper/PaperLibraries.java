package asbestosstar.fc.bridge.paper;

import asbestosstar.fc.bridge.Payload;
import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.JarLibrary;

public final class PaperLibraries implements PluginLoader {
    @Override public void classloader(PluginClasspathBuilder builder) {
        if (Payload.GAME.isEmpty()) throw new IllegalStateException("Missing FeatureCreep GAME runtime");
        for (var path : Payload.GAME) builder.addLibrary(new JarLibrary(path));
    }
}

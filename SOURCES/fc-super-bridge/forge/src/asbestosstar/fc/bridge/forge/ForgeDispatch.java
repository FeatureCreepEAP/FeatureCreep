package asbestosstar.fc.bridge.forge;

import cpw.mods.modlauncher.Launcher;
import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import asbestosstar.fc.bridge.ByteChain;
import java.util.*;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/** ModLauncher 10.2: BOOT service discovery has already finished when SERVICE scans mods. */
public final class ForgeDispatch implements ILaunchPluginService {
    private final IModuleLayerManager layers;
    private final ByteChain chain;

    private ForgeDispatch(IModuleLayerManager layers, Set<String> names) {
        this.layers = layers;
        chain = new ByteChain(names);
    }

    private static Object read(Object owner, String name) throws ReflectiveOperationException {
        var field = owner.getClass().getDeclaredField(name);
        if (!field.trySetAccessible()) throw new IllegalAccessException(field.toString());
        return field.get(owner);
    }

    static void install(IEnvironment env, Set<String> names) {
        install(env, names, "Forge");
    }

    public static void installSponge(Set<String> names) {
        install(Launcher.INSTANCE.environment(), names, "Sponge");
    }

    @SuppressWarnings("unchecked")
    private static void install(IEnvironment env, Set<String> names, String host) {
        try {
            var plugin = new ForgeDispatch(env.findModuleLayerManager().orElseThrow(), names);
            var plugins = (Map<String, ILaunchPluginService>) read(read(Launcher.INSTANCE, "launchPlugins"), "plugins");
            if (plugins.putIfAbsent(plugin.name(), plugin) != null) throw new IllegalStateException("plugin name conflict");
            try {
                if (env.findLaunchPlugin(plugin.name()).orElse(null) != plugin) throw new IllegalStateException("plugin not visible");
            } catch (RuntimeException e) {
                plugins.remove(plugin.name(), plugin);
                throw e;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.err.println("[FC " + host + "] Transformer hook unavailable; agent required: " + e);
            return;
        }
        for (String name : names) System.setProperty("featurecreep." + host.toLowerCase(Locale.ROOT) + ".transformer." + name, "true");
        System.out.println("[FC " + host + "] Registered load-time transformers " + names);
    }

    @Override public String name() { return "featurecreep_bytes"; }
    @Override public EnumSet<Phase> handlesClass(Type type, boolean empty) {
        return !empty && chain.accepts(type.getClassName()) ? EnumSet.of(Phase.AFTER) : EnumSet.noneOf(Phase.class);
    }
    @Override public EnumSet<Phase> handlesClass(Type type, boolean empty, String reason) {
        return "classloading".equals(reason) ? handlesClass(type, empty) : EnumSet.noneOf(Phase.class);
    }
    @Override public int processClassWithFlags(Phase phase, ClassNode node, Type type, String reason) {
        var game = layers.getLayer(IModuleLayerManager.Layer.GAME).orElse(null);
        if (game == null) return ComputeFlags.NO_REWRITE;
        var loader = game.modules().iterator().next().getClassLoader();
        return chain.apply(loader, node, ignored -> {}) ? ComputeFlags.SIMPLE_REWRITE : ComputeFlags.NO_REWRITE;
    }
}

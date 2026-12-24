package fcprobe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Optional;

/** Test-only XML mod. Check live containers, not just GAME module names. */
@Mixin(targets = "net.minecraft.server.MinecraftServer", remap = false)
abstract class ContainerProbe {
    @Inject(method = "runServer", at = @At("HEAD"))
    private void fc$checkContainers(CallbackInfo callback) throws ReflectiveOperationException {
        String host = System.getProperty("fcprobe.host", "fml");
        if (!host.equals("fml")) {
            boolean sponge = host.equals("sponge"), nil = host.equals("nil");
            if (!sponge && !nil && !host.equals("fabric")) throw new AssertionError(host);
            Class<?> api = Class.forName(sponge ? "org.spongepowered.api.Sponge" : nil ?
                    "nilloader.api.NilModList" : "net.fabricmc.loader.api.FabricLoader");
            Object manager = null;
            if (!nil) {
                var get = api.getMethod(sponge ? "pluginManager" : "getInstance");
                manager = get.invoke(null);
                api = get.getReturnType();
            }
            var lookup = api.getMethod(sponge ? "plugin" : nil ? "getById" : "getModContainer", String.class);
            if (((Optional<?>) lookup.invoke(manager, "fc_examplemod")).isPresent()) throw new AssertionError("Prefixed alias");
            Object found = ((Optional<?>) lookup.invoke(manager, "examplemod")).orElseThrow();
            if (nil && !Boolean.TRUE.equals(api.getMethod("isLoaded", String.class).invoke(null, "examplemod")))
                throw new AssertionError("NilLoader missing mod");
            var accessor = nil ? null : Class.forName(sponge ? "org.spongepowered.plugin.PluginContainer" :
                    "net.fabricmc.loader.api.ModContainer").getMethod(sponge ? "metadata" : "getMetadata");
            Class<?> type = nil ? found.getClass() : accessor.getReturnType();
            int matches = 0;
            for (Object entry : (Iterable<?>) api.getMethod(sponge ? "plugins" : nil ? "getAll" : "getAllMods").invoke(manager)) {
                Object data = nil ? entry : accessor.invoke(entry);
                Object key = nil ? type.getField("id").get(data) : type.getMethod(sponge ? "id" : "getId").invoke(data);
                if ("examplemod".equals(key)) {
                    if (entry != found) throw new AssertionError("Inconsistent native lookup");
                    matches++;
                }
            }
            Object data = nil ? found : accessor.invoke(found);
            Object name = nil ? type.getField("name").get(data) : type.getMethod(sponge ? "name" : "getName").invoke(data);
            if (sponge) name = ((Optional<?>) name).orElseThrow();
            Object version = nil ? type.getField("version").get(data) : type.getMethod(sponge ? "version" : "getVersion").invoke(data);
            if (matches != 1 || !"Example Mod".equals(name) || !"1.0".equals(version.toString()))
                throw new AssertionError(matches + " entries for " + name + " " + version);
            System.out.println("[container verified] examplemod " + name + " " + version);
            return;
        }
        boolean neo = Boolean.getBoolean("fcprobe.neo");
        String base = neo ? "net.neoforged." : "net.minecraftforge.";
        Class<?> list = Class.forName(base + "fml.ModList");
        Object receiver = neo ? list.getMethod("get").invoke(null) : null;
        Class<?> info = Class.forName(base + (neo ? "neoforgespi" : "forgespi") + ".language.IModInfo");
        String id = "examplemod";
        if (((Optional<?>) list.getMethod("getModContainerById", String.class)
                .invoke(receiver, "fc_examplemod")).isPresent())
            throw new AssertionError("Unexpected prefixed tutorial alias");
        Object container = ((Optional<?>) list.getMethod("getModContainerById", String.class)
                .invoke(receiver, id)).orElseThrow();
        Object metadata = Class.forName(base + "fml.ModContainer").getMethod("getModInfo").invoke(container);
        int count = 0;
        for (Object mod : (Iterable<?>) list.getMethod("getMods").invoke(receiver)) {
            if (id.equals(info.getMethod("getModId").invoke(mod))) count++;
        }
        if (count != 1 || !"Example Mod".equals(info.getMethod("getDisplayName").invoke(metadata)))
            throw new AssertionError("Unexpected tutorial metadata: " + metadata + ", count=" + count);
        System.out.println("[container verified] " + id + " Example Mod " + info.getMethod("getVersion").invoke(metadata));
    }
}

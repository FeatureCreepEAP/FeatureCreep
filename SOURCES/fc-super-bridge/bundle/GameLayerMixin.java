package examplemod.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.Main", remap = false)
public abstract class GameLayerMixin {
    @Inject(method = "main([Ljava/lang/String;)V", at = @At("HEAD"), require = 1)
    private static void fc$checkGame(String[] args, CallbackInfo ci) throws ReflectiveOperationException {
        var main = Class.forName("net.minecraft.server.Main");
        var game = main.getModule().getLayer();
        var loader = main.getClassLoader();
        if (loader == null || game == ModuleLayer.boot()) throw new AssertionError(main);
        // Knot uses an unnamed module rather than a JPMS GAME layer.
        if (game == null && !loader.getClass().getName().equals("net.fabricmc.loader.impl.launch.knot.KnotClassLoader"))
            throw new AssertionError(loader);
        for (String name : new String[]{"layerprobe.Marker", "examplemod.ExampleMod", "asbestosstar.bootstrap.FeatureCreepMain"}) {
            var type = Class.forName(name, false, loader);
            if (type.getModule().getLayer() != game || type.getClassLoader() != loader)
                throw new AssertionError(name + " outside Minecraft GAME");
            System.out.println("[GAME verified] " + name + " " + type.getModule() + " " + loader);
        }
        var value = Class.forName("layerprobe.Marker", true, loader).getMethod("value").invoke(null);
        if (!"MODIFIED".equals(value)) throw new AssertionError(value);
        System.out.println("[byte verified] " + value);
        if (game == null) return;
        for (Module m : game.modules()) if (m.getPackages().contains("asbestosstar.fc.bridge"))
            throw new AssertionError("bridge leaked into GAME");
    }
}

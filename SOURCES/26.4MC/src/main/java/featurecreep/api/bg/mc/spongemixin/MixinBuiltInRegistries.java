package featurecreep.api.bg.mc.spongemixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import featurecreep.api.bg.mc.FeatureCreepMC;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.BuiltinRegistryBuilder;

@Mixin(BuiltinRegistryBuilder.class)
public abstract class MixinBuiltInRegistries {

    // Paper moves the call into bootStrap(Runnable). Both hosts finish
    // creating contents here, before the individual registries freeze.
    @Inject(method = "createContents()V", at = @At("RETURN"), remap = false, require = 1)
    private void afterCreateContents(CallbackInfo ci) {
        // The separate client builder runs after the common registries have frozen.
        if (((BuiltinRegistryBuilder) (Object) this).build() == BuiltInRegistries.REGISTRY) {
            FeatureCreepMC.init();
        }
    }
}
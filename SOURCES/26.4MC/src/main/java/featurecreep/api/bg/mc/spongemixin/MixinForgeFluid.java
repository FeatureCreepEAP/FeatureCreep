package featurecreep.api.bg.mc.spongemixin;

import featurecreep.api.bg.mc.ForgeWaterFluids;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Fluid.class)
abstract class MixinForgeFluid {
    // Only change the vanilla fallback lookup, not the registered fluid or native overrides.
    @ModifyArg(method = "getFluidType", remap = false, index = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraftforge/common/ForgeHooks;getVanillaFluidType(Lnet/minecraft/world/level/material/Fluid;)Lnet/minecraftforge/fluids/FluidType;"))
    private Fluid featurecreep$waterType(Fluid fluid) {
        return ForgeWaterFluids.contains(fluid) ? Fluids.WATER : fluid;
    }
}

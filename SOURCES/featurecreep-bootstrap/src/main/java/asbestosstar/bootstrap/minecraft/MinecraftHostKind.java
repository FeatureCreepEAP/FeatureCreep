package asbestosstar.bootstrap.minecraft;

/** Minecraft launch environment detected by the FeatureCreep bootstrap. */
public enum MinecraftHostKind {
    FABRIC(true, true),
    FORGE(true, true),
    NEOFORGE(true, true),
    SPONGE(true, true),
    RIFT(false, true),
    NIL(false, true),
    VANILLA(false, false);

    private final boolean hostOwnsMixin;
    private final boolean hostHasTransformerPipeline;

    MinecraftHostKind(boolean hostOwnsMixin, boolean hostHasTransformerPipeline) {
        this.hostOwnsMixin = hostOwnsMixin;
        this.hostHasTransformerPipeline = hostHasTransformerPipeline;
    }

    /** Forge hosts keep mod jars on the transforming game loader, not the application loader. */
    public boolean usesForgeGameLayer() { return this == FORGE || this == NEOFORGE; }

    /** Fabric, Sponge and NilLoader need an active bridge to supply module jars before bootstrap. */
    public boolean usesHostGameLoader() {
        return usesForgeGameLayer()
                || (this == SPONGE && Boolean.getBoolean("featurecreep.sponge.bridge"))
                || (this == FABRIC && Boolean.getBoolean("featurecreep.fabric.bridge"))
                || (this == NIL && Boolean.getBoolean("featurecreep.nil.bridge"));
    }

    boolean hasBridgeTransformer(String name) {
        if (!usesHostGameLoader()) return false;
        return switch (this) {
            case SPONGE -> Boolean.getBoolean("featurecreep.sponge.transformer." + name);
            case NIL -> Boolean.getBoolean("featurecreep.nil.transformer." + name);
            case FABRIC -> Boolean.getBoolean("featurecreep.fabric.transformer." + name);
            case FORGE -> Boolean.getBoolean("featurecreep.forge.transformer." + name);
            case NEOFORGE -> Boolean.getBoolean("featurecreep.neo.transformer." + name);
            default -> false;
        };
    }

    /** True when FeatureCreep must use the Mixin installation already supplied by the host. */
    public boolean hostOwnsMixin() { return hostOwnsMixin; }

    /** True when a host transformation pipeline can be used instead of JVM Instrumentation. */
    public boolean hostHasTransformerPipeline() { return hostHasTransformerPipeline; }
}

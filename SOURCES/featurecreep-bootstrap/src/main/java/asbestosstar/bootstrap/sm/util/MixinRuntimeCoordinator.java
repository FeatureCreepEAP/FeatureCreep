package asbestosstar.bootstrap.sm.util;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.ProtectionDomain;
import java.util.List;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.Collections;
import java.io.IOException;

import asbestosstar.bootstrap.BootstrapCommon;
import asbestosstar.bootstrap.minecraft.MinecraftHostKind;

/**
 * Selects the safest available Mixin integration for the active superloader.
 * Host-owned Mixin installations are always reused and never downloaded/replaced.
 */
public final class MixinRuntimeCoordinator {
    private MixinRuntimeCoordinator() {}

    /**
     * Whether the Mixin path itself requires Instrumentation. Only standalone
     * vanilla does; Fabric/Forge/NeoForge/Sponge own Mixin, while Rift/Nil expose
     * transformation chains of their own.
     */
    public static boolean mixinsRequireInstrumentation(MinecraftHostKind host) {
        return host == MinecraftHostKind.VANILLA && (hasPlatformConfig() || SpongeMixinUtils.hasDeclaredMixinConfigs());
    }

    private static boolean hasPlatformConfig() {
        return MixinRuntimeCoordinator.class.getResource("/" + SpongeMixinUtils.IMPLEMENTATION_CONFIG) != null;
    }

    public static void initialize(MinecraftHostKind host) {
        if (host != MinecraftHostKind.NIL && !mixinsRequireInstrumentation(host) && !SpongeMixinUtils.hasDeclaredMixinConfigs()) return;

        switch (host) {
            case FABRIC, FORGE, NEOFORGE, SPONGE -> useHostOwnedMixin(host);
            case RIFT -> bootstrapRift();
            case NIL -> bootstrapNil();
            case VANILLA -> bootstrapVanilla();
        }
    }

    private static void useHostOwnedMixin(MinecraftHostKind host) {
        // Deliberately never resolve, download, or construct a second Mixin runtime.
        if (!SpongeMixinUtils.isMixinPresent()) {
            System.err.println("[FeatureCreep] " + host + " was detected but its Mixin runtime is not visible; FeatureCreep will not download a replacement.");
            return;
        }
        var registered = SpongeMixinUtils.hostConfigs(host);
        // NeoForge registers the bootstrap config from neoforge.mods.toml.
        if (host != MinecraftHostKind.NEOFORGE && !registered.contains(SpongeMixinUtils.BOOTSTRAP_CONFIG)) {
            SpongeMixinUtils.registerBootstrapMixinConfig();
        }
        SpongeMixinUtils.injectSpongeMixins(registered);
    }

    private static void bootstrapRift() {
        // Rift exposes a LaunchWrapper transformer chain. Prefer the Mixin copy Rift
        // already carries; if the particular Rift fork does not carry one, resolve
        // standalone Mixin without touching JVM Instrumentation.
        if (!SpongeMixinUtils.isMixinPresent() && !StandaloneMixinResolver.ensureAvailable()) {
            System.err.println("[FeatureCreep] Rift was detected but no Mixin runtime could be made available.");
            return;
        }
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            Class<?> bootstrap = SpongeMixinUtils.mixinClass("org.spongepowered.asm.launch.MixinBootstrap");
            bootstrap.getMethod("init").invoke(null);

            Class<?> launch = Class.forName("net.minecraft.launchwrapper.Launch", false, cl);
            Field classLoaderField = launch.getField("classLoader");
            Object launchClassLoader = classLoaderField.get(null);
            Class<?> tweakerClass = SpongeMixinUtils.mixinClass("org.spongepowered.asm.launch.MixinTweaker");
            Object tweaker = tweakerClass.getConstructor().newInstance();
            for (Method m : tweakerClass.getMethods()) {
                if (m.getName().equals("injectIntoClassLoader") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isInstance(launchClassLoader)) {
                    m.invoke(tweaker, launchClassLoader);
                    break;
                }
            }
            SpongeMixinUtils.registerBootstrapMixinConfig();
            SpongeMixinUtils.injectSpongeMixins();
        } catch (Throwable t) {
            System.err.println("[FeatureCreep] Rift Mixin bootstrap failed: " + t);
        }
    }

    private static boolean nilRegistered;

    private static synchronized void bootstrapNil() {
        if (nilRegistered) return;
        if (!standaloneMixinBootstrap(true)) {
            throw new IllegalStateException("NilLoader requires the standalone Mixin and MixinExtras runtime");
        }
        Object transformer = SpongeMixinUtils.activeTransformer();
        if (transformer == null) throw new IllegalStateException("No active Mixin transformer for NilLoader");
        try {
            Class<?> ct = Class.forName("nilloader.api.ClassTransformer", false,
                    Thread.currentThread().getContextClassLoader());
            ct.getMethod("register", ct).invoke(null, nilProxy(ct, transformer));
            nilRegistered = true;
            System.out.println("[FeatureCreep] Installed Mixin bridge into NilLoader ClassTransformer pipeline.");
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException("Failed to register Mixin during NilLoader premain",
                    e instanceof InvocationTargetException ite ? ite.getCause() : e);
        }
    }

    static Object nilProxy(Class<?> api, Object transformer) {
        return Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[] { api }, (proxy, method, args) -> {
            if (method.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
            return switch (method.getName()) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> "FeatureCreep NilLoader Mixin transformer";
                case "transform" -> {
                    String name = (String) args[args.length - 2];
                    byte[] input = (byte[]) args[args.length - 1];
                    if (name == null || input == null) yield input;
                    String path = name.replace('.', '/');
                    if (excluded(path) || path.startsWith("nilloader/") || path.startsWith("org/objectweb/asm/")
                            || path.startsWith("com/llamalad7/") || path.startsWith("asbestosstar/fc/bridge/")) yield input;
                    try {
                        byte[] output = SpongeMixinUtils.transform(transformer, path, input);
                        if (output == null || output == input) yield input;
                        SyntheticClassDefiner.placeReferenced(output, transformer);
                        yield output;
                    } catch (Exception e) {
                        throw new IllegalStateException("NilLoader Mixin transformation failed for " + name,
                                e instanceof InvocationTargetException ite ? ite.getCause() : e);
                    }
                }
                default -> throw new UnsupportedOperationException(method.toString());
            };
        });
    }

    private static void bootstrapVanilla() {
        Instrumentation instrumentation = BootstrapCommon.instrument;
        if (instrumentation == null) {
            System.err.println("[FeatureCreep] Vanilla Mixin configs require startup Instrumentation. The generated launcher/server configuration should supply -javaagent; standalone Mixin bootstrap was not started.");
            return;
        }

        if (!standaloneMixinBootstrap(false)) throw new IllegalStateException("Cannot initialize vanilla Mixin runtime");
        Object transformer = SpongeMixinUtils.activeTransformer();
        if (transformer == null) return;
        SpongeMixinUtils.debugMixinState(transformer,
                "net/minecraft/core/registries/BuiltInRegistries",
                "net/minecraft/client/gui/screens/TitleScreen");

        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(Module module, ClassLoader loader, String className, Class<?> classBeingRedefined,
                    ProtectionDomain protectionDomain, byte[] classfileBuffer) throws IllegalClassFormatException {
                if (className == null || classfileBuffer == null || excluded(className)) return null;
                if (className.equals("net/minecraft/client/gui/screens/TitleScreen")
                        || className.equals("net/minecraft/core/registries/BuiltInRegistries")) {
                    System.out.println("[FeatureCreep] Mixin transformer saw " + className);
                }
                try {
                    byte[] out = SpongeMixinUtils.transform(transformer, className, classfileBuffer);
                    if (out != null && out != classfileBuffer) {
                        SyntheticClassDefiner.placeReferenced(out, transformer);
                    }
                    if (className != null
                            && (className.equals("net/minecraft/client/gui/screens/TitleScreen")
                            || className.equals("net/minecraft/core/registries/BuiltInRegistries"))) {
                        System.out.println("[FeatureCreep] Mixin result " + className
                                + ": input=" + classfileBuffer.length + " output="
                                + (out == null ? "null" : out.length)
                                + " changed=" + (out != classfileBuffer));
                    }
                    return out == classfileBuffer ? null : out;
                } catch (Throwable t) {
                    if (className != null
                            && (className.equals("net/minecraft/client/gui/screens/TitleScreen")
                            || className.equals("net/minecraft/core/registries/BuiltInRegistries"))) {
                        System.err.println("[FeatureCreep] Mixin transform exception for " + className
                                + " using " + transformer.getClass().getName() + " from "
                                + transformer.getClass().getClassLoader() + ": " + t);
                        t.printStackTrace(System.err);
                    }
                    throw new IllegalClassFormatException("Mixin transform failed for " + className + ": " + t);
                }
            }
        }, false);
        System.out.println("[FeatureCreep] Installed standalone Vanilla Mixin transformer through declared transform need.");
    }

    private static boolean standaloneMixinBootstrap(boolean requireExtras) {
        if (!StandaloneMixinResolver.ensureAvailable()) {
            System.err.println("[FeatureCreep] Standalone Mixin runtime could not be made available.");
            return false;
        }
        Thread thread = Thread.currentThread();
        ClassLoader previousLoader = thread.getContextClassLoader();
        try {
            // Mixin discovers IMixinService implementations through the thread
            // context loader. Keep bootstrap and its service providers in the
            // same standalone class space; otherwise the application classpath
            // exposes the stock LaunchWrapper/ModLauncher providers first and
            // ServiceLoader tries to link their unavailable host classes.
            ClassLoader standaloneLoader = SpongeMixinUtils.standaloneMixinClassLoader();
            if (standaloneLoader != null) {
                thread.setContextClassLoader(standaloneLoader);
            }
            System.setProperty("mixin.service", "asbestosstar.bootstrap.sm.mixinhost.StandaloneMixinService");
            Class<?> bootstrap = SpongeMixinUtils.mixinClass("org.spongepowered.asm.launch.MixinBootstrap");
            // Follow the Fabric/Sponge lifecycle: init the service first, add
            // configurations while its service is active, then inject the
            // transformer so its processor prepares the complete config set.
            bootstrap.getMethod("init").invoke(null);
            SpongeMixinUtils.advanceToDefaultPhase();
            SpongeMixinUtils.activeTransformer();
            SpongeMixinUtils.initMixinExtras(requireExtras);
            SpongeMixinUtils.registerBootstrapMixinConfig();
            SpongeMixinUtils.injectStandaloneMixins();
            Method inject = bootstrap.getDeclaredMethod("inject");
            if (!inject.canAccess(null)) inject.setAccessible(true);
            inject.invoke(null);
            return true;
        } catch (Throwable t) {
            Throwable failure = t;
            if (t instanceof InvocationTargetException invocation && invocation.getCause() != null) {
                failure = invocation.getCause();
            }
            System.err.println("[FeatureCreep] Standalone Mixin bootstrap failed: " + failure);
            failure.printStackTrace(System.err);
            return false;
        } finally {
            thread.setContextClassLoader(previousLoader);
        }
    }

    private static boolean excluded(String name) {
        return name.startsWith("java/") || name.startsWith("jdk/") || name.startsWith("sun/")
                || name.startsWith("org/spongepowered/asm/") || name.startsWith("asbestosstar/bootstrap/")
                || name.startsWith("featurecreep/loader/");
    }
}

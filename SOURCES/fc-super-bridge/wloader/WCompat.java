package asbestosstar.fc.bridge.wloader;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.instrument.*;
import java.security.ProtectionDomain;
import java.util.concurrent.*;

/** Load before the pinned W 1.3 agent. Never modify the upstream jar. */
public final class WCompat implements ClassFileTransformer {
    private final boolean server;
    private WCompat(boolean server) { this.server = server; }
    public static void premain(String side, Instrumentation instrumentation) {
        instrumentation.addTransformer(new WCompat("server".equals(side)));
    }

    // W's shutdown hook cannot run if its logging executor keeps the JVM alive.
    public static ScheduledExecutorService logger() {
        return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("WLogger").factory());
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type,
                                      ProtectionDomain domain, byte[] bytes) {
        ClassTransform change;
        if (server && "com/wzz/w_loader/hook/VanillaHooks".equals(name)) {
            // Reflective callback binding verifies the title screen lambda even on dedicated servers.
            change = ClassTransform.dropping(e -> e instanceof MethodModel m &&
                    m.methodName().stringValue().contains("onTitleScreenInit"));
        } else if ("com/wzz/w_loader/logger/WLogger".equals(name)) {
            change = ClassTransform.transformingMethodBodies((builder, e) -> {
                if (e instanceof InvokeInstruction i && i.owner().asInternalName().equals("java/util/concurrent/Executors")
                        && i.name().equalsString("newSingleThreadScheduledExecutor")
                        && i.type().equalsString("()Ljava/util/concurrent/ScheduledExecutorService;")) {
                    builder.invokestatic(ClassDesc.of(WCompat.class.getName()), "logger", MethodTypeDesc.ofDescriptor(i.type().stringValue()));
                } else builder.with(e);
            });
        } else return null;
        var cf = ClassFile.of();
        return cf.transformClass(cf.parse(bytes), change);
    }
}

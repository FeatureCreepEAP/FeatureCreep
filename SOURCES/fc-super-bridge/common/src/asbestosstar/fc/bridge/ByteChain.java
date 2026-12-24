package asbestosstar.fc.bridge;

import java.lang.instrument.*;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Consumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Lazy GAME-only transformer chain shared by both early host adapters. */
public final class ByteChain {
    private final List<String> names;
    private final ThreadLocal<Boolean> busy = new ThreadLocal<>();
    private volatile List<ClassFileTransformer> instances;

    public ByteChain(Collection<String> names) { this.names = List.copyOf(names); }
    public boolean accepts(String name) { return busy.get() == null && !names.contains(name); }

    private synchronized List<ClassFileTransformer> initialize(ClassLoader loader) throws ReflectiveOperationException {
        if (instances == null) {
            var result = new ArrayList<ClassFileTransformer>();
            for (String name : names) {
                result.add(Class.forName(name, true, loader).asSubclass(ClassFileTransformer.class)
                        .getDeclaredConstructor().newInstance());
            }
            instances = List.copyOf(result);
        }
        return instances;
    }

    /** Knot already supplies class bytes. Null means no transformer returned a replacement. */
    public byte[] transform(ClassLoader loader, String target, byte[] bytes, Consumer<String> audit) {
        if (busy.get() != null) return null;
        busy.set(true);
        try {
            var chain = instances;
            if (chain == null) chain = initialize(loader);
            boolean changed = false;
            for (var transformer : chain) {
                var result = transformer.transform(null, loader, target, null, null, bytes);
                if (result == null) continue;
                bytes = result;
                changed = true;
                audit.accept(transformer.getClass().getName());
            }
            if (!changed) return null;
            if (!target.equals(new ClassReader(bytes).getClassName()))
                throw new IllegalArgumentException("Transformer renamed " + target);
            return bytes;
        } catch (ReflectiveOperationException | IllegalClassFormatException e) {
            throw new IllegalStateException("FC transformation failed for " + target + " with " + names, e);
        } finally {
            busy.remove();
        }
    }

    public boolean apply(ClassLoader loader, ClassNode node, Consumer<String> audit) {
        if (busy.get() != null) return false;
        var writer = new ClassWriter(0);
        node.accept(writer);
        byte[] bytes = transform(loader, node.name, writer.toByteArray(), audit);
        if (bytes == null) return false;
        try {
            var updated = new ClassNode();
            new ClassReader(bytes).accept(updated, 0);
            // FML retains the node identity; visiting it again would append duplicate members.
            for (var field : ClassNode.class.getFields()) {
                if (!Modifier.isStatic(field.getModifiers())) field.set(node, field.get(updated));
            }
            return true;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot update " + node.name, e);
        }
    }
}

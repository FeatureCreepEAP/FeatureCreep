package asbestosstar.fc.bridge.neo;

import asbestosstar.fc.bridge.ByteChain;
import java.util.LinkedHashSet;
import java.util.List;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforgespi.transformation.ClassProcessor;
import net.neoforged.neoforgespi.transformation.ClassProcessorProvider;
import net.neoforged.neoforgespi.transformation.ProcessorName;

public final class FeatureProcessors implements ClassProcessorProvider {
    @Override public void createProcessors(Context context, Collector collector) {
        var names = new LinkedHashSet<String>();
        for (var info : FMLLoader.getCurrent().getLoadingModList().getModFiles()) {
            var fc = FeatureReader.declarations(info.getFile().getFilePath());
            if (fc == null) continue;
            // Instrumentation installs the whole FC chain. Never register it twice.
            if (fc.requiresAgent()) return;
            names.addAll(fc.transformers());
        }
        if (names.isEmpty()) return;
        collector.add(new Processor(List.copyOf(names)));
        for (String name : names) System.setProperty("featurecreep.neo.transformer." + name, "true");
        System.out.println("[FC Neo] Registered load-time transformers " + names);
    }

    private static final class Processor implements ClassProcessor {
        private final ByteChain chain;
        Processor(List<String> names) { chain = new ByteChain(names); }
        @Override public ProcessorName name() { return new ProcessorName("featurecreep", "transformers"); }
        @Override public boolean handlesClass(SelectionContext context) {
            return !context.empty() && chain.accepts(context.type().getClassName());
        }
        @Override public ComputeFlags processClass(TransformationContext context) {
            return chain.apply(FMLLoader.getCurrent().getCurrentClassLoader(), context.node(),
                    name -> context.audit("transformer", name)) ? ComputeFlags.SIMPLE_REWRITE : ComputeFlags.NO_REWRITE;
        }
    }
}

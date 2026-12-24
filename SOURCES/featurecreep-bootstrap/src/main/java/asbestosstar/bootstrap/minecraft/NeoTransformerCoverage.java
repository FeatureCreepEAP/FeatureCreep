package asbestosstar.bootstrap.minecraft;

import featurecreep.loader.FCModuleProperties;
import java.util.Map;
import java.util.function.Predicate;

/** Suppress the loader's aggregate hotswap flag only for a fully covered load-time chain. */
final class NeoTransformerCoverage {
    private NeoTransformerCoverage() {}

    static boolean covers(Iterable<? extends Map<String,String>> descriptors, Predicate<String> registered) {
        boolean found = false;
        for (var props : descriptors) {
            if (FCModuleProperties.getBoolean(props, FCModuleProperties.CAN_REDEFINE_CLASSES, false)
                    || FCModuleProperties.getBoolean(props, FCModuleProperties.CAN_RETRANSFORM_CLASSES, false)
                    || FCModuleProperties.get(props, FCModuleProperties.PREMAIN_CLASS) != null
                    || FCModuleProperties.get(props, FCModuleProperties.AGENT_CLASS) != null) return false;
            String scope = FCModuleProperties.get(props, FCModuleProperties.TRANSFORMER_SCOPE);
            if (scope != null && "module".equalsIgnoreCase(scope.trim())) continue;
            for (String name : FCModuleProperties.getTransformerClasses(props)) {
                if (!registered.test(name)) return false;
                found = true;
            }
        }
        return found;
    }
}

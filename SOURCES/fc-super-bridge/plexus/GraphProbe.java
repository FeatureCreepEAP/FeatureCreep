package examplemod;

import asbestosstar.fc.bridge.plexus.FeatureCreepPlexus;
import dev.plexusmodloader.api.content.block.BlockDefinition;
import dev.plexusmodloader.api.content.item.ItemDefinition;
import java.nio.charset.StandardCharsets;

/** Test-only native declarations from the tutorial graph, not gameplay implementations. */
public final class GraphProbe {
    public static void main(String[] args) throws Exception {
        Class.forName("examplemod.stress.Entry").getMethod("verify").invoke(null);
        var content = FeatureCreepPlexus.currentContext().content();
        try (var in = GraphProbe.class.getResourceAsStream("content.txt")) {
            for (var node : ContentGraph.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8))) {
                // Plexus reserves a block's identifier even when noItem() is set.
                String id = "examplemod_" + node.registry() + "_" + node.path();
                if (node.registry().equals("block")) {
                    // The graph already declares a separate item for each block.
                    content.block(id, BlockDefinition.builder().noItem().build());
                } else {
                    content.item(id, ItemDefinition.builder().build());
                }
            }
        }
        System.out.println("[plexusprobe] FC main executed");
    }
}

package asbestosstar.fc.bridge.fabric;

import featurecreep.api.bg.FabricClientPacks;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackRepository;

/** Run against the extracted GAME payload and an XML-only tutorial release. */
public final class FabricAssetsProbe {
    private static <T> T stub(Class<T> api, Map<String,Object> values) {
        return api.cast(Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[]{api}, (p,m,a) -> {
            if (!values.containsKey(m.getName())) throw new AssertionError(m);
            return values.get(m.getName());
        }));
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        Path platform = Path.of(args[0]).toRealPath(), tutorial = Path.of(args[1]).toRealPath();
        Path tmp = Files.createTempDirectory("fc-assets");
        Path fixture = tmp.resolve("probe.jar"), alias = tmp.resolve("alias.jar");
        try {
            Files.createSymbolicLink(alias, tutorial);
            var png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
            var files = Map.of("textures/item/test.png", png,
                "items/test.json", "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"probe:item/test\"}}".getBytes(),
                "models/item/test.json", "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"probe:item/test\"}}".getBytes());
            try (var zip = new ZipOutputStream(Files.newOutputStream(fixture))) {
                for (var e : files.entrySet()) {
                    zip.putNextEntry(new ZipEntry("assets/probe/" + e.getKey()));
                    zip.write(e.getValue());
                }
            }
            var field = FabricBridge.class.getDeclaredField("archives");
            field.setAccessible(true);
            ((Set<Path>)field.get(null)).addAll(List.of(platform, tutorial, fixture.toRealPath()));
            var origin = stub(ModOrigin.class, Map.of("getKind", ModOrigin.Kind.PATH, "getPaths", List.of(alias)));
            var mod = stub(ModContainer.class, Map.of("getOrigin", origin));
            for (String mode : List.of("fabric", "fabric-api", "nil")) {
                boolean api = mode.equals("fabric-api");
                if (mode.equals("nil")) {
                    var publish = Class.forName("asbestosstar.fc.bridge.NilEntrypoint")
                            .getDeclaredMethod("publishClientAssets", Path.class, Collection.class);
                    publish.setAccessible(true);
                    publish.invoke(null, Path.of(args[2]), List.of(tutorial, alias, fixture));
                } else {
                    FabricBridge.publishClientAssets(stub(FabricLoader.class, Map.of("isModLoaded", api, "getAllMods", List.of(mod))));
                }
                var repo = new PackRepository(FabricClientPacks.INSTANCE);
                for (int i = 0; i < 2; i++) {
                    repo.reload();
                    var packs = repo.openAllSelected();
                    try {
                        if (packs.size() != (api ? 2 : 3)) throw new AssertionError(repo.getSelectedIds());
                        for (var e : files.entrySet()) check(packs, "probe", e.getKey(), e.getValue(), true);
                        check(packs, "featurecreep", "items/amethyst.json", null, true);
                        check(packs, "examplemod", "items/core.json", null, !api);
                        check(packs, "examplemod", "models/item/core.json", null, !api);
                    } finally { packs.forEach(PackResources::close); }
                }
                System.out.println("PASS resource source=" + mode + " " + repo.getSelectedIds());
            }
        } finally {
            Files.deleteIfExists(alias);
            Files.deleteIfExists(fixture);
            Files.delete(tmp);
        }
    }

    private static void check(List<PackResources> packs, String ns, String path, byte[] expected, boolean present) throws Exception {
        var type = PackType.CLIENT_RESOURCES;
        var id = Identifier.fromNamespaceAndPath(ns, path);
        List<Identifier> found = new ArrayList<>();
        for (var pack : packs) {
            if (!pack.getNamespaces(type).contains(ns)) continue;
            pack.listResources(type, ns, path.split("/")[0], (key, stream) -> found.add(key));
            var resource = pack.getResource(type, id);
            if (resource == null) continue;
            for (int i = 0; i < 2; i++) try (var in = resource.get()) {
                var bytes = in.readAllBytes();
                if (!present || bytes.length == 0 || expected != null && !Arrays.equals(expected, bytes)) throw new AssertionError(id);
            }
        }
        if (Collections.frequency(found, id) != (present ? 1 : 0)) throw new AssertionError(id + " " + found);
    }
}

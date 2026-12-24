package asbestosstar.fc.bridge;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import javax.xml.parsers.*;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

/** Metadata only: the service layer must never resolve game or FC loader classes. */
public record Declarations(String id, String displayName, String version, List<String> mixins, List<String> transformers, boolean requiresAgent) {
    /** Shared Forge/NeoForge identity. Reject collisions rather than inventing aliases. */
    public String containerId() {
        if (!id.matches("[a-z][a-z0-9_]{1,63}"))
            throw new IllegalArgumentException("FeatureCreep-Mod-Id must be a valid FML ID: " + id);
        return id;
    }

    public static boolean isModArchive(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".fpm") || (name.endsWith(".jar") && !name.endsWith(".nil.jar"));
    }

    public static Optional<Declarations> read(Path path, String side) throws IOException {
        if (path.getFileSystem() != FileSystems.getDefault() || !isModArchive(path)) return Optional.empty();
        var p = new TreeMap<String,String>(String.CASE_INSENSITIVE_ORDER);
        try (var jar = new JarFile(path.toFile(), false)) {
            var manifest = jar.getManifest();
            if (manifest != null) manifest.getMainAttributes().forEach((k,v) -> p.put(k.toString(), v.toString()));
            var flat = jar.getEntry("fcflat.properties");
            if (flat != null) try (var in = jar.getInputStream(flat)) {
                var props = new Properties();
                props.load(in);
                props.forEach((k,v) -> p.put(k.toString(), v.toString().trim()));
            }
            var xml = jar.getEntry("modules/module.xml");
            if (xml == null) xml = jar.getEntry("module.xml");
            if (xml != null) try (var in = jar.getInputStream(xml)) {
                var factory = DocumentBuilderFactory.newDefaultNSInstance();
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                var root = factory.newDocumentBuilder().parse(in).getDocumentElement();
                var properties = root.getElementsByTagNameNS("*", "property");
                for (int i = 0; i < properties.getLength(); i++) {
                    var item = (Element) properties.item(i);
                    if ("properties".equals(item.getParentNode().getLocalName()) && item.getParentNode().getParentNode() == root)
                        p.put(item.getAttribute("name"), item.getAttribute("value").trim());
                }
            } catch (ParserConfigurationException | SAXException e) {
                throw new IOException("Invalid module metadata in " + path, e);
            }
            String id = p.getOrDefault("FeatureCreep-Mod-Id", flat == null ? "" : p.getOrDefault("modid", ""));
            String dist = p.getOrDefault("FeatureCreep-Side", p.getOrDefault("side", "both")).toLowerCase(Locale.ROOT);
            if (id.isBlank() || id.startsWith("featurecreep-minecraft-") || !List.of("", "both", "any", side).contains(dist)
                    || !"minecraft".equalsIgnoreCase(p.getOrDefault("FeatureCreep-Target-Game", "minecraft"))) return Optional.empty();
            boolean agent = Boolean.parseBoolean(p.get("Can-Redefine-Classes")) || Boolean.parseBoolean(p.get("Can-Retransform-Classes"))
                    || !p.getOrDefault("Premain-Class", "").isBlank() || !p.getOrDefault("Agent-Class", "").isBlank();
            return Optional.of(new Declarations(id, p.getOrDefault("FeatureCreep-Name", id),
                    p.getOrDefault("FeatureCreep-Version", p.getOrDefault("Implementation-Version", "1.0")),
                    values(p,"MixinConfigs", "SpongeMixinConfig", "FeatureCreep-Mixin-Configs"),
                    "module".equalsIgnoreCase(p.get("FeatureCreep-Transformer-Scope")) ? List.of() :
                    values(p,"FeatureCreep-Transformer-Classes", "Transformer-Class", "transformerclass"), agent));
        }
    }

    private static List<String> values(Map<String,String> props, String... keys) {
        var result = new LinkedHashSet<String>();
        for (String key : keys) for (String s : props.getOrDefault(key, "").split("[,;\\s]+")) if (!s.isEmpty()) result.add(s);
        return List.copyOf(result);
    }
}

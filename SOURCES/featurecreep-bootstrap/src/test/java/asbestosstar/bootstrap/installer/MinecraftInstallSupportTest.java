package asbestosstar.bootstrap.installer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MinecraftInstallSupportTest {
    private static final List<String> RUNTIME_ARTIFACTS = List.of(
            "com/asbestosstar/featurecreep-loader/12.4/featurecreep-loader-12.4.jar",
            "com/asbestosstar/featurecreep-api/12.4/featurecreep-api-12.4.jar",
            "com/asbestosstar/featurecreep-bootstrap/12.4/featurecreep-bootstrap-12.4.jar",
            "org/jboss/modules/jboss-modules/2.3.0/jboss-modules-2.3.0.jar",
            "net/fabricmc/sponge-mixin/0.17.4+mixin.0.8.7/sponge-mixin-0.17.4+mixin.0.8.7.jar",
            "io/github/llamalad7/mixinextras-common/0.5.5/mixinextras-common-0.5.5.jar",
            "org/ow2/asm/asm/9.8/asm-9.8.jar",
            "org/ow2/asm/asm-analysis/9.8/asm-analysis-9.8.jar",
            "org/ow2/asm/asm-commons/9.8/asm-commons-9.8.jar",
            "org/ow2/asm/asm-tree/9.8/asm-tree-9.8.jar",
            "org/ow2/asm/asm-util/9.8/asm-util-9.8.jar");
    private static final String GAME_ARTIFACT = "com/asbestosstar/featurecreepmc-26.1.2/12.4/featurecreepmc-26.1.2-12.4.jar";

    @TempDir Path temp;

    @Test
    void solarisProfilesAreStandaloneAndPlatformSpecific() throws Exception {
        for (String arch : List.of("sparcv9", "SPARC64", "sun4v")) {
            assertTrue(SolarisLwjgl.matches("SunOS", arch));
            assertTrue(SolarisLwjgl.matches("Solaris", arch));
            assertTrue(!SolarisLwjgl.matches("Linux", arch));
        }
        assertTrue(!SolarisLwjgl.matches("SunOS", "amd64"));
    }

    @Test
    void futureVersionUsesSharedPathsAndChecksMetadata() throws Exception {
        String data = """
            {"id":"27.1","arguments":{"jvm":[]},"downloads":{"client":{"url":"https://example.org/client","sha1":"abc"}},
             "libraries":[{"name":"org.lwjgl:lwjgl:3.4.3-mojang:unsafe"},{"name":"org.lwjgl:lwjgl:3.4.3-mojang:natives-linux"},
             {"name":"org.lwjgl:lwjgl-new:3.5.1"},{"name":"other:lib:1","sha1":"keep"}]}
            """;
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
        byte[] index = ("{\"versions\":[{\"id\":\"27.1\",\"url\":\"https://example.org/version\",\"sha1\":\"" + hash + "\"}]}").getBytes(StandardCharsets.UTF_8);
        var profile = SolarisProfile.resolve("27.1", uri -> uri.equals(SolarisProfile.MANIFEST) ? index : bytes, org.junit.jupiter.api.Assertions::fail);
        assertEquals(3, profile.ports().size());
        assertTrue(profile.template().contains("lwjgl/3.4.3/lwjgl-3.4.3-natives-solaris-sparc64.jar"));
        assertTrue(profile.template().contains("lwjgl-new-3.5.1.jar"));
        assertTrue(profile.template().contains("keep") && !profile.template().contains("org.lwjgl:"));
        assertThrows(IOException.class, () -> SolarisProfile.resolve("27.1", uri -> index, org.junit.jupiter.api.Assertions::fail));
        var warnings = new java.util.ArrayList<String>();
        var offline = SolarisProfile.resolve("27.1", uri -> { throw new IOException("offline"); }, warnings::add);
        assertTrue(offline == null && warnings.getFirst().contains("without Solaris"));
        assertThrows(IOException.class, () -> SolarisLwjgl.install(temp, "27.1", temp.toUri(), temp.resolve("profile.jar"), new java.util.ArrayList<>(), profile));
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="fc.solaris.mirror", matches=".+")
    void stagedSolarisClient() throws Exception {
        Path mirror = Path.of(System.getProperty("fc.solaris.mirror"));
        Path m2 = temp.resolve("m2");
        for (String rel : RUNTIME_ARTIFACTS) write(m2.resolve(rel));
        Path mc = Path.of(System.getProperty("fc.solaris.output", temp.resolve("mc").toString()));
        List<SolarisProfile.Port> shared = null;
        for (String v : List.of("26.1.2", "26.2", "26.3", "26.4")) {
            var plan = SolarisProfile.build(v, SolarisProfile.parse(Files.readAllBytes(mirror.resolveSibling(v + ".json"))));
            if (v.equals("26.3")) { shared = plan.ports(); continue; }
            if (v.equals("26.4")) { assertEquals(shared, plan.ports()); continue; }
            assertEquals(v.equals("26.2") ? 24 : 16, plan.ports().size());
            write(m2.resolve(GAME_ARTIFACT.replace("26.1.2", v)));
            var result = MinecraftInstallSupport.installResolvedClient(mc, v, new ArtifactResolver(m2), mirror.toUri(), plan);
            String json = Files.readString(result.metadata());
            SolarisProfile.parse(Files.readAllBytes(result.metadata()));
            assertTrue(!json.contains("@FC_") && json.contains("-javaagent:"));
            assertTrue(!json.contains("inheritsFrom") && !json.contains("org.lwjgl:"));
            assertTrue(json.contains("-Dorg.lwjgl.librarypath=${library_directory}/featurecreep/solaris-sparc64/" + v));
            for (var port : plan.ports()) {
                assertTrue(json.contains(SolarisLwjgl.BASE + port.path()));
                assertEquals(-1L, Files.mismatch(mirror.resolve(port.path()), mc.resolve("libraries").resolve(port.path())));
            }
            try (var files = Files.list(mc.resolve("libraries/featurecreep/solaris-sparc64/" + v))) {
                assertEquals(plan.ports().stream().filter(SolarisProfile.Port::nativeJar).count(), files.count());
            }
        }
    }

    @Test
    void installedClientUsesStartupAgentAndCompleteMixinAsmRuntime() throws Exception {
        Path m2 = temp.resolve("m2");
        for (String rel : RUNTIME_ARTIFACTS) write(m2.resolve(rel));
        write(m2.resolve(GAME_ARTIFACT));

        Path mc = temp.resolve("minecraft");
        var result = MinecraftInstallSupport.installClient(mc, "26.1.2", new ArtifactResolver(m2), null);
        assertTrue(Files.readString(result.metadata()).contains("inheritsFrom"));
        String json = Files.readString(result.metadata());

        assertTrue(json.contains("-javaagent:${library_directory}/com/asbestosstar/featurecreep-bootstrap/12.4/featurecreep-bootstrap-12.4.jar"));
        assertTrue(json.contains("-Dfeaturecreep.launch.managed=true"));
        assertTrue(json.contains("org.jboss.modules:jboss-modules:2.3.0"));
        assertTrue(Files.isRegularFile(mc.resolve("libraries/org/jboss/modules/jboss-modules/2.3.0/jboss-modules-2.3.0.jar")));
        assertTrue(json.contains("org.ow2.asm:asm:9.8"));
        assertTrue(json.contains("org.ow2.asm:asm-analysis:9.8"));
        assertTrue(json.contains("org.ow2.asm:asm-commons:9.8"));
        assertTrue(json.contains("org.ow2.asm:asm-tree:9.8"));
        assertTrue(json.contains("org.ow2.asm:asm-util:9.8"));
    }

    @Test
    void installedServerIsLaunchableFromItsOwnDirectory() throws Exception {
        Path m2 = temp.resolve("m2-server");
        for (String rel : RUNTIME_ARTIFACTS) write(m2.resolve(rel));
        write(m2.resolve(GAME_ARTIFACT));

        // A pre-staged server jar makes MinecraftServerResolver return without touching Mojang.
        Path server = temp.resolve("server");
        Files.createDirectories(server);
        try (var zip = new ZipOutputStream(Files.newOutputStream(server.resolve("minecraft_server.26.1.2.jar")))) {
            entry(zip, "legacy", "direct");
        }

        var result = MinecraftInstallSupport.installServer(server, "26.1.2", new ArtifactResolver(m2));

        String sh = Files.readString(server.resolve("run-featurecreep-server.sh"));
        String bat = Files.readString(server.resolve("run-featurecreep-server.bat"));
        assertTrue(sh.contains("cd \"$(dirname \"$0\")\" || exit 1"));
        assertTrue(bat.contains("cd /d \"%~dp0\""));
        assertTrue(sh.contains("-javaagent:libraries/com/asbestosstar/featurecreep-bootstrap/12.4/featurecreep-bootstrap-12.4.jar"));
        assertTrue(bat.contains("-javaagent:libraries\\com\\asbestosstar\\featurecreep-bootstrap\\12.4\\featurecreep-bootstrap-12.4.jar"));
        for (String script : List.of(sh, bat)) {
            assertTrue(script.contains("-Dfeaturecreep.launch.managed=true"));
            assertTrue(script.contains("asbestosstar.bootstrap.minecraft.VanillaMinecraftServerLauncher"));
            assertTrue(script.contains("minecraft_server.26.1.2.jar"));
        }
        assertTrue(sh.contains("libraries/" + GAME_ARTIFACT));
        assertTrue(bat.contains("libraries/" + GAME_ARTIFACT));
        assertTrue(Files.isRegularFile(server.resolve("libraries/" + GAME_ARTIFACT)));
        for (String rel : RUNTIME_ARTIFACTS) {
            assertTrue(Files.isRegularFile(server.resolve("libraries/" + rel)), rel);
        }
        String config = Files.readString(result.metadata());
        assertTrue(config.contains("\"minecraftServerJar\": \"minecraft_server.26.1.2.jar\""));
        assertTrue(config.contains("-Dfeaturecreep.launch.managed=true"));
        assertEquals(server.resolve("featurecreep-server.json"), result.metadata());
        assertTrue(Files.readString(server.resolve("eula.txt")).contains("eula=false"));
        assertTrue(Files.isDirectory(server.resolve("mods")));
    }

    private static void write(Path p) throws Exception {
        Files.createDirectories(p.getParent());
        Files.write(p, new byte[] { 1 });
    }

    @Test
    void scriptsAndMetadataUseNestedRuntime() throws Exception {
        Path m2 = temp.resolve("m2");
        for (String rel : RUNTIME_ARTIFACTS) write(m2.resolve(rel));
        write(m2.resolve(GAME_ARTIFACT));
        bundle("lib/dep.jar", "payload");
        MinecraftInstallSupport.installServer(temp, "26.1.2", new ArtifactResolver(m2));
        String lib = "minecraft-runtime/libraries/lib/dep.jar";
        String game = "minecraft-runtime/versions/v/game.jar";
        assertEquals("payload", Files.readString(temp.resolve(lib)));
        assertEquals("payload", Files.readString(temp.resolve(game)));
        assertTrue(Files.readString(temp.resolve("run-featurecreep-server.sh")).contains(lib + ":" + game));
        assertTrue(Files.readString(temp.resolve("run-featurecreep-server.bat")).contains(lib + ";" + game));
        String config = Files.readString(temp.resolve("featurecreep-server.json"));
        assertTrue(config.contains(lib) && config.contains(game));
    }

    @Test
    void badHashPreservesPreviousLibraryAndTraversalIsRejected() throws Exception {
        Path jar = bundle("dep.jar", "payload");
        MinecraftServerBundle.unpack(jar);
        bundle("dep.jar", "corrupt");
        assertThrows(IOException.class, () -> MinecraftServerBundle.unpack(jar));
        assertEquals("payload", Files.readString(temp.resolve("minecraft-runtime/libraries/dep.jar")));
        bundle("../escape.jar", "payload");
        assertThrows(IOException.class, () -> MinecraftServerBundle.unpack(jar));
    }

    private Path bundle(String lib, String data) throws Exception {
        Path jar = temp.resolve("minecraft_server.26.1.2.jar");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest("payload".getBytes(StandardCharsets.UTF_8)));
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            entry(zip, "META-INF/versions.list", hash + "\tv\tv/game.jar");
            entry(zip, "META-INF/versions/v/game.jar", "payload");
            entry(zip, "META-INF/libraries.list", hash + "\tdep\t" + lib);
            entry(zip, "META-INF/libraries/" + lib, data);
        }
        return jar;
    }

    private static void entry(ZipOutputStream zip, String name, String data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

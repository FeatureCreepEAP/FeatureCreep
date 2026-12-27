package asbestosstar.bootstrap.installer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class GitHubReleaseAssetsTest {
    private static final String RELEASE = "https://github.com/FeatureCreepEAP/";
    private static final ArtifactCoordinate GAME = new ArtifactCoordinate(
            "com.asbestosstar", "featurecreepmc-26.4", "12.4", ArtifactResolver.CENTRAL);
    private static final String VANILLA = "featurecreep-12.4-26.4MC.fc1-vanilla-installer.jar";

    @Test
    void firstPartyArtifactsUseMatchingRepositoryAndTag() {
        for (String artifact : new String[] {"featurecreep-loader", "featurecreep-api", "featurecreep-bootstrap"}) {
            String project = artifact.equals("featurecreep-bootstrap") ? "FeatureCreep" : artifact;
            var coordinate = new ArtifactCoordinate("com.asbestosstar", artifact, "12.4", ArtifactResolver.CENTRAL);
            assertEquals(RELEASE + project + "/releases/download/v12.4/" + artifact + "-12.4.jar",
                    ArtifactResolver.urlOf(coordinate));
        }
        var coordinate = new ArtifactCoordinate("org.ow2.asm", "asm", "9.8", ArtifactResolver.CENTRAL);
        assertEquals(ArtifactResolver.CENTRAL + (ArtifactResolver.CENTRAL.endsWith("/") ? "" : "/")
                + "org/ow2/asm/asm/9.8/asm-9.8.jar", ArtifactResolver.urlOf(coordinate));
    }

    @Test
    void selectsOnlyVanillaAssetForExactTagAndMinecraftVersion() throws IOException {
        assertEquals("https://api.github.com/repos/FeatureCreepEAP/FeatureCreep/releases/tags/v12.4",
                GitHubReleaseAssets.gameReleaseApi(GAME).toString());
        String release = release("v12.4", "featurecreep-12.4-26.4.1MC.fc1-vanilla-installer.jar",
                "featurecreep-12.4-26.4MC.fc1-modloaders.noarch.fpm.jar",
                "featurecreep-12.3-26.4MC.fc1-vanilla-installer.jar", VANILLA);
        assertEquals(RELEASE + "FeatureCreep/releases/download/v12.4/" + VANILLA,
                GitHubReleaseAssets.selectGameUrl(GAME, release));
    }

    @Test
    void rejectsWrongTagMissingAmbiguousAndMalformedResponses() {
        assertThrows(IOException.class, () -> GitHubReleaseAssets.selectGameUrl(GAME, release("v12.3", VANILLA)));
        assertThrows(IOException.class, () -> GitHubReleaseAssets.selectGameUrl(GAME, release("v12.4")));
        assertThrows(IOException.class, () -> GitHubReleaseAssets.selectGameUrl(GAME,
                release("v12.4", VANILLA, VANILLA.replace("fc1", "fc2"))));
        assertThrows(IOException.class, () -> GitHubReleaseAssets.selectGameUrl(GAME, "{\"tag_name\":\"v12.4\"}"));
    }

    private static String release(String tag, String... assets) {
        var entries = java.util.Arrays.stream(assets).map(name -> "{\"name\":\"" + name + "\"}").toList();
        return "{\"tag_name\":\"" + tag + "\",\"assets\":[" + String.join(",", entries) + "]}";
    }
}

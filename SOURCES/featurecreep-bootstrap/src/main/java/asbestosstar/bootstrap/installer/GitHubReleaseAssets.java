package asbestosstar.bootstrap.installer;

import java.io.IOException;
import java.net.URI;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/** Maps first-party installer artifacts to assets in their exact version's GitHub Release. */
final class GitHubReleaseAssets {
    private static final String PROJECT = "FeatureCreep";
    private static final String OWNER = "FeatureCreepEAP";
    private static final String GAME_PREFIX = "featurecreepmc-";

    private GitHubReleaseAssets() {}

    static boolean isGame(ArtifactCoordinate coordinate) {
        return isFirstParty(coordinate) && coordinate.artifactId().startsWith(GAME_PREFIX)
                && coordinate.artifactId().substring(GAME_PREFIX.length()).matches("[0-9]+(?:\\.[0-9]+)+");
    }

    static String fixedDownloadUrl(ArtifactCoordinate coordinate) {
        if (!isFirstParty(coordinate)) return null;
        String repo = switch (coordinate.artifactId()) {
            case "featurecreep-loader", "featurecreep-api" -> coordinate.artifactId();
            case "featurecreep-bootstrap" -> PROJECT;
            default -> null;
        };
        return repo == null ? null : downloadUrl(repo, coordinate.version(), coordinate.artifactId() + "-" + coordinate.version() + ".jar");
    }

    static URI gameReleaseApi(ArtifactCoordinate coordinate) {
        requireGame(coordinate);
        return URI.create("https://api.github.com/repos/" + OWNER + "/" + PROJECT + "/releases/tags/v" + coordinate.version());
    }

    static String selectGameUrl(ArtifactCoordinate coordinate, String releaseJson) throws IOException {
        Pattern expected = gameAssetPattern(coordinate);
        String match = null;
        try {
            var release = JsonParser.parseString(releaseJson).getAsJsonObject();
            if (!("v" + coordinate.version()).equals(stringValue(release.get("tag_name")))) {
                throw new IOException("GitHub returned the wrong release tag for " + coordinate.notation());
            }
            for (var asset : release.getAsJsonArray("assets")) {
                String name = stringValue(asset.getAsJsonObject().get("name"));
                if (name == null || !expected.matcher(name).matches()) continue;
                if (match != null) throw new IOException("Multiple matching vanilla installer assets for " + coordinate.notation());
                match = name;
            }
        } catch (JsonParseException | IllegalStateException | ClassCastException | NullPointerException e) {
            throw new IOException("Invalid GitHub release response for " + coordinate.notation(), e);
        }
        if (match == null) throw new IOException("No matching vanilla installer asset for " + coordinate.notation());
        return downloadUrl(PROJECT, coordinate.version(), match);
    }

    private static String stringValue(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static Pattern gameAssetPattern(ArtifactCoordinate coordinate) {
        requireGame(coordinate);
        String stem = "featurecreep-" + coordinate.version() + "-" + coordinate.artifactId().substring(GAME_PREFIX.length());
        return Pattern.compile(Pattern.quote(stem) + "MC\\.fc[0-9]+-vanilla-installer\\.jar");
    }

    private static void requireGame(ArtifactCoordinate coordinate) {
        if (!isGame(coordinate)) throw new IllegalArgumentException("Not a first-party game coordinate: " + coordinate.notation());
    }

    private static boolean isFirstParty(ArtifactCoordinate coordinate) {
        return "com.asbestosstar".equals(coordinate.groupId()) && coordinate.version().matches("[0-9]+(?:\\.[0-9]+)*");
    }

    private static String downloadUrl(String repo, String version, String name) {
        return "https://github.com/" + OWNER + "/" + repo + "/releases/download/v" + version + "/" + name;
    }
}

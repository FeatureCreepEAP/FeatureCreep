package asbestosstar.bootstrap.minecraft;

import java.io.File;
import java.util.Locale;

/** External Minecraft mods only; nested payloads and dependencies have their own formats. */
public final class ModArchives {
    private ModArchives() {}

    public static boolean accepts(File file) {
        if (file == null || !file.isFile()) return false;
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".fpm") || (name.endsWith(".jar") && !name.endsWith(".nil.jar"));
    }
}

# W 1.3 + FeatureCreep 12.4 (Minecraft 26.1.2, macOS)

This is a separate dual-loader launch configuration, not native Mixin support in W. Use JDK 25. The agent order is WCompat, unmodified W 1.3, then the FeatureCreep bootstrap. WCompat makes the W logging worker a daemon and removes client title-screen callbacks on dedicated servers before W reflects over VanillaHooks. Do not substitute another W version without retesting.

Use a separate TLauncher game directory containing the staged client's versions and libraries. Refresh local versions and select `W-1.3-FeatureCreep-26.1.2`. Let the launcher fetch vanilla assets. Keep the working directory equal to the game directory because W scans relative `mods/`. Use `./run-w-server.sh nogui` for the server, not the plain FeatureCreep script. Both installations start with empty mods directories. W reads its own mod.json JARs; FeatureCreep handles FC metadata and SpongePowered Mixin configs. W's own scanner is independent of FC's archive filters.


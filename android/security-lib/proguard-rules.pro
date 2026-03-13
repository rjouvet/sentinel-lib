# Internal ProGuard rules for the Sentinel library module.
# -------------------------------------------------
# IMPORTANT: Keep rules for the public API surface belong in consumer-rules.pro
# (that file is bundled inside the AAR and applied to integrators automatically).
# This file controls obfuscation of internal implementation classes only.
# -------------------------------------------------

# Obfuscate all internal Kotlin classes aggressively.
# R8 full mode handles renaming; no additional keep rules needed here.

# Keep JNI method names so the native library can find them.
# The native function signatures use the fully-qualified class name.
-keepclasseswithmembernames class io.idnow.sentinel.bridge.AndroidBridge {
    native <methods>;
}

# Keep native method names in any internal class (defensive rule for future bridges)
-keepclasseswithmembernames class io.idnow.sentinel.** {
    native <methods>;
}

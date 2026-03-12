# Internal ProGuard rules for the Sentinel library module.
# Keep rules for the public API surface belong in consumer-rules.pro (bundled in AAR).
# This file controls obfuscation of internal implementation classes.

# Obfuscate all internal classes aggressively (default — R8 will handle this)
# No additional keep rules needed here; all public API keeps are in consumer-rules.pro.

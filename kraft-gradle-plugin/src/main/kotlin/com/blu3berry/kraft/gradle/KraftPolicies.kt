package com.blu3berry.kraft.gradle

/**
 * `kraft { unmappedTargets = … }`: what Kraft does with a target property that has no mapping
 * source. Emitted as the KSP option `kraft.unmappedTargets`. Mirrors the processor's
 * `UnmappedTargetPolicy` (the plugin does not depend on the processor).
 */
enum class UnmappedTargetPolicy {
    /** The processor default: use the default value, or pass null with KRAFT-W009. */
    IGNORE,

    /** Same code, plus warning KRAFT-W012 for every such property. */
    WARN,

    /** Error KRAFT-E072 for every such property that is not explicitly ignored or mapped. */
    STRICT,
}

/**
 * `kraft { nullCollections = … }`: what Kraft does with a nullable source collection mapped
 * into a non-null one. Emitted as the KSP option `kraft.nullCollections`. Mirrors the
 * processor's `NullCollectionPolicy`.
 */
enum class NullCollectionPolicy {
    /** The processor default: fall back to an empty collection (`?: emptyList()`). */
    EMPTY,

    /** Error KRAFT-E073 instead of the empty fallback. */
    ERROR,
}

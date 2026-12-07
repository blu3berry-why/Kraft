package com.blu3berry.kraft.model.descriptor

import com.blu3berry.kraft.processor.util.KraftKspConstants

/**
 * What Kraft does with a target property that no rule maps (no source property, rename,
 * ignore entry, `@MapUsing` or `@MapConstant`), set project-wide by `kraft.unmappedTargets`.
 */
enum class UnmappedTargetPolicy {
    /** Today's behaviour: a defaulted target keeps its default, a nullable one gets `null` and `KRAFT-W009`. */
    IGNORE,

    /** Same generated code, plus `KRAFT-W012` for every such target (instead of `KRAFT-W009`). */
    WARN,

    /** Every such target that has a default or is nullable fails with `KRAFT-E072`. */
    STRICT,
}

/**
 * What Kraft does with a nullable source container mapped into a non-null one, set
 * project-wide by `kraft.nullCollections`.
 */
enum class NullCollectionPolicy {
    /** Today's behaviour: fall back to the target's empty value (`?: emptyList()`). */
    EMPTY,

    /** Fail with `KRAFT-E073` instead of generating the empty fallback. */
    ERROR,
}

/**
 * The project-wide target policies in effect for a mapper. Carried on every
 * [MappingContext], so a per-mapper override only needs to build a different value.
 */
data class TargetPolicies(
    val unmappedTargets: UnmappedTargetPolicy = UnmappedTargetPolicy.IGNORE,
    val nullCollections: NullCollectionPolicy = NullCollectionPolicy.EMPTY,
) {
    companion object {
        /** `IGNORE` / `EMPTY`: identical output to a build without either option. */
        val DEFAULT = TargetPolicies()

        /**
         * Reads `kraft.unmappedTargets` and `kraft.nullCollections` from [options],
         * case-insensitively. An absent or blank option is its default.
         *
         * @throws IllegalArgumentException with the `KRAFT-E074` message for any other value.
         */
        fun parseFromOptions(options: Map<String, String>): TargetPolicies = TargetPolicies(
            unmappedTargets = parse(
                options, KraftKspConstants.OPTION_UNMAPPED_TARGETS, UnmappedTargetPolicy.IGNORE
            ),
            nullCollections = parse(
                options, KraftKspConstants.OPTION_NULL_COLLECTIONS, NullCollectionPolicy.EMPTY
            ),
        )

        private inline fun <reified E : Enum<E>> parse(options: Map<String, String>, key: String, default: E): E {
            val raw = options[key]?.trim()
            if (raw.isNullOrEmpty()) return default
            val values = enumValues<E>()
            return values.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw IllegalArgumentException(invalidOptionMessage(key, raw, values.map { it.name }))
        }

        private fun invalidOptionMessage(key: String, value: String, valid: List<String>): String {
            val setting = key.removePrefix("kraft.")
            val example = valid[1]
            return """
                KSP option '$key' has the value '$value', which is not one of ${valid.joinToString()}.

                How to fix:
                  ✓ With the Kraft Gradle plugin: kraft { $setting = $example }
                  ✓ Or as a raw KSP option: ksp { arg("$key", "$example") }
                  ✓ Or remove the option to use the default, ${valid.first()}.
            """.trimIndent()
        }
    }
}

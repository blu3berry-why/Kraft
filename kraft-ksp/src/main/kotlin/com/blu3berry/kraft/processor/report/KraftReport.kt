package com.blu3berry.kraft.processor.report

/**
 * The `kraft.report` file's content: what the processor discovered in one compilation.
 * Rendered by [render] as deterministic JSON. See `docs/user-guide/processor-report.md`.
 *
 * New sections are added as new top-level keys (such as `policies` and the per-mapper
 * coverage in `mappers`, roadmap #34) without changing the existing ones. [SCHEMA_VERSION] only goes up when an
 * existing key changes meaning or shape.
 */
data class KraftReport(
    val moduleId: String?,
    val converters: List<ReportConverter>,
    val enumPairs: List<ReportEnumPair>,
    val sides: List<ReportSide>,
    val sideAliases: List<ReportAlias>,
    val policies: ReportPolicies? = null,
    val mappers: List<ReportMapper> = emptyList(),
) {
    /** Renders the report as two-space-indented JSON with a trailing newline. */
    fun render(): String = JsonWriter.render(
        JsonWriter.obj(
            "schemaVersion" to SCHEMA_VERSION,
            "moduleId" to moduleId,
            "converters" to converters.map { it.toJson() },
            "enumPairs" to enumPairs.map { it.toJson() },
            "sides" to sides.map { it.toJson() },
            "sideAliases" to sideAliases.map { it.toJson() },
            "policies" to policies?.toJson(),
            "mappers" to mappers.map { it.toJson() },
        )
    )

    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/** One converter the generated code can call. [module] is set for classpath delegates only. */
data class ReportConverter(
    val source: String,
    val target: String,
    val function: String,
    val origin: String,
    val module: String?,
    val isClasspathDelegate: Boolean,
) {
    internal fun toJson(): Map<String, Any?> = buildMap {
        put("source", source)
        put("target", target)
        put("function", function)
        put("origin", origin)
        if (isClasspathDelegate) put("module", module)
    }
}

/** One enum mapping. [declaredBy] is the `@MapEnum` declaration, null for an auto-derived pair. */
data class ReportEnumPair(
    val source: String,
    val target: String,
    val function: String,
    val derivation: String,
    val declaredBy: String?,
) {
    internal fun toJson(): Map<String, Any?> = buildMap {
        put("source", source)
        put("target", target)
        put("function", function)
        put("derivation", derivation)
        if (declaredBy != null) put("declaredBy", declaredBy)
    }
}

/** One configured side. */
data class ReportSide(
    val slot: String,
    val name: String,
    val packagePattern: String,
    val template: String,
    val emitMode: String,
) {
    internal fun toJson(): Map<String, Any?> = JsonWriter.obj(
        "slot" to slot,
        "name" to name,
        "packagePattern" to packagePattern,
        "template" to template,
        "emitMode" to emitMode,
    )
}

/** One emitted alias function: `fun <receiver>.<alias>(): <target>`. */
data class ReportAlias(
    val receiver: String,
    val alias: String,
    val target: String?,
    val side: String?,
    val mapper: String,
) {
    internal fun toJson(): Map<String, Any?> = JsonWriter.obj(
        "receiver" to receiver,
        "alias" to alias,
        "target" to target,
        "side" to side,
        "mapper" to mapper,
    )
}

/** The target policies in effect: `kraft.unmappedTargets` and `kraft.nullCollections`, defaults included. */
data class ReportPolicies(
    val unmappedTargets: String,
    val nullCollections: String,
) {
    internal fun toJson(): Map<String, Any?> = JsonWriter.obj(
        "unmappedTargets" to unmappedTargets,
        "nullCollections" to nullCollections,
    )
}

/**
 * One generated class mapper and where each of its target properties got its value.
 * [declaredBy] is the `@MapConfig` object or the `@MapFrom` / `@MapTo` class, null for a nested
 * mapper Kraft generated implicitly.
 */
data class ReportMapper(
    val source: String,
    val target: String,
    val declaredBy: String?,
    val properties: List<ReportProperty>,
) {
    internal fun toJson(): Map<String, Any?> = JsonWriter.obj(
        "source" to source,
        "target" to target,
        "declaredBy" to declaredBy,
        "properties" to properties.map { it.toJson() },
    )
}

/**
 * One target property: [from] is how it gets its value, [source] the source property it
 * reads (when it reads one), [function] the converter function or `@MapConstant` member called.
 */
data class ReportProperty(
    val target: String,
    val from: String,
    val source: String? = null,
    val function: String? = null,
) {
    internal fun toJson(): Map<String, Any?> = buildMap {
        put("target", target)
        put("from", from)
        if (source != null) put("source", source)
        if (function != null) put("function", function)
    }
}

package com.blu3berry.kraft.processor.scanner

import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.validate
import com.blu3berry.kraft.config.AliasEmitMode
import com.blu3berry.kraft.model.TypeInfo
import com.blu3berry.kraft.model.descriptor.SealedBranch
import com.blu3berry.kraft.model.descriptor.SealedBranchKind
import com.blu3berry.kraft.model.descriptor.SealedMappingDescriptor
import com.blu3berry.kraft.processor.diagnostics.KraftDiagnostic
import com.blu3berry.kraft.processor.diagnostics.report
import com.blu3berry.kraft.processor.util.KraftKspConstants
import com.blu3berry.kraft.processor.util.findAnnotation
import com.blu3berry.kraft.processor.util.getEnumArgOrDefault
import com.blu3berry.kraft.processor.util.getKClassArgOrNull
import com.blu3berry.kraft.processor.util.getStringArgOrNull
import com.blu3berry.kraft.processor.util.isSealedMappable

/**
 * What [SealedMappingScanner] found.
 *
 * @param descriptors Valid sealed pairs, one per declaration.
 * @param claimed     Every declaration whose pair involves a sealed target, valid or not. The class
 *                    and config scanners' results for these declarations are dropped, so the
 *                    class path never reports a missing constructor for a sealed pair.
 */
data class SealedScanResult(
    val descriptors: List<SealedMappingDescriptor>,
    val claimed: Set<KSClassDeclaration>,
) {
    /** [results] without those declared by a [claimed] declaration; [host] names that declaration. */
    fun <T> withoutClaimed(results: List<T>, host: (T) -> KSClassDeclaration): List<T> =
        results.filter { host(it) !in claimed }
}

/**
 * Finds `@MapConfig`, `@MapFrom` and `@MapTo` declarations whose source and target are both sealed,
 * and pairs their direct subtypes: an explicit `fieldMappings` entry first, then the same simple
 * name. Unpaired source subtypes are `KRAFT-E075`; shapes Kraft does not map are `KRAFT-E077`.
 *
 * A pair whose target is sealed but whose source is not is reported here (`KRAFT-E077`) before the
 * class path asks the sealed target for a constructor. A sealed source with a concrete target is
 * not claimed: it stays on the class path.
 */
class SealedMappingScanner(
    private val resolver: Resolver,
    private val logger: KSPLogger,
) {
    private data class Declared(
        val host: KSClassDeclaration,
        val annotationName: String,
        val source: KSClassDeclaration,
        val target: KSClassDeclaration,
        val renames: List<Pair<String, String>>,
        val annotation: KSAnnotation,
    )

    fun scan(): SealedScanResult {
        val declared = declaredPairs()
        val descriptors = mutableListOf<SealedMappingDescriptor>()
        val claimed = mutableSetOf<KSClassDeclaration>()
        for (pair in declared) {
            val sourceSealed = isSealedType(pair.source)
            val targetSealed = isSealedType(pair.target)
            if (!targetSealed) continue
            claimed += pair.host
            if (!sourceSealed) {
                unsupported(pair, "source '${pair.source.simpleName.asString()}' is not a sealed type")
                continue
            }
            build(pair)?.let { descriptors += it }
        }
        return SealedScanResult(descriptors, claimed)
    }

    private fun isSealedType(decl: KSClassDeclaration) = Modifier.SEALED in decl.modifiers

    private fun declaredPairs(): List<Declared> {
        val result = mutableListOf<Declared>()
        resolver.getSymbolsWithAnnotation(KraftKspConstants.FQ_MAP_CONFIG)
            .filter { it.validate() }
            .filterIsInstance<KSClassDeclaration>()
            .filter { it.classKind == ClassKind.OBJECT }
            .forEach { host ->
                val ann = host.findAnnotation(KraftKspConstants.FQ_MAP_CONFIG) ?: return@forEach
                val source = classArg(ann, KraftKspConstants.ARG_SOURCE, host, KraftKspConstants.FQ_MAP_CONFIG)
                val target = classArg(ann, KraftKspConstants.ARG_TARGET, host, KraftKspConstants.FQ_MAP_CONFIG)
                if (source != null && target != null) {
                    result += Declared(host, "@MapConfig", source, target, renames(ann, host), ann)
                }
            }
        resolver.getSymbolsWithAnnotation(KraftKspConstants.FQ_MAP_FROM)
            .filter { it.validate() }
            .filterIsInstance<KSClassDeclaration>()
            .forEach { host ->
                val ann = host.findAnnotation(KraftKspConstants.FQ_MAP_FROM) ?: return@forEach
                val source = classArg(ann, KraftKspConstants.ARG_SOURCE, host, KraftKspConstants.FQ_MAP_FROM)
                    ?: return@forEach
                result += Declared(host, "@MapFrom", source, host, emptyList(), ann)
            }
        resolver.getSymbolsWithAnnotation(KraftKspConstants.FQ_MAP_TO)
            .filter { it.validate() }
            .filterIsInstance<KSClassDeclaration>()
            .forEach { host ->
                val ann = host.findAnnotation(KraftKspConstants.FQ_MAP_TO) ?: return@forEach
                val target = classArg(ann, KraftKspConstants.ARG_TARGET, host, KraftKspConstants.FQ_MAP_TO)
                    ?: return@forEach
                result += Declared(host, "@MapTo", host, target, emptyList(), ann)
            }
        return result
    }

    private fun classArg(
        ann: KSAnnotation,
        name: String,
        host: KSClassDeclaration,
        fq: String,
    ): KSClassDeclaration? =
        ann.getKClassArgOrNull(name, logger, host, fq)?.declaration as? KSClassDeclaration

    /** `fieldMappings` array entries plus flat `@FieldMapping` annotations, in that order. */
    private fun renames(ann: KSAnnotation, host: KSClassDeclaration): List<Pair<String, String>> {
        val array = ann.arguments
            .firstOrNull { it.name?.asString() == KraftKspConstants.ARG_FIELD_MAPPINGS }
            ?.value as? List<*> ?: emptyList<Any>()
        val fromArray = array.filterIsInstance<KSAnnotation>()
        val flat = host.annotations.filter { isFieldMapping(it) }.toList()
        return (fromArray + flat).filter { isFieldMapping(it) }.mapNotNull { fm ->
            val s = fm.getStringArgOrNull(
                KraftKspConstants.ARG_SOURCE, logger, host, KraftKspConstants.FQ_FIELD_MAPPING
            ) ?: return@mapNotNull null
            val t = fm.getStringArgOrNull(
                KraftKspConstants.ARG_TARGET, logger, host, KraftKspConstants.FQ_FIELD_MAPPING
            ) ?: return@mapNotNull null
            s to t
        }
    }

    private fun isFieldMapping(ann: KSAnnotation): Boolean =
        ann.annotationType.resolve().declaration.qualifiedName?.asString() == KraftKspConstants.FQ_FIELD_MAPPING

    private fun build(pair: Declared): SealedMappingDescriptor? {
        for (side in listOf(pair.source, pair.target)) {
            if (!isSealedMappable(side)) {
                unsupported(pair, "'${side.simpleName.asString()}' has type parameters")
                return null
            }
        }
        val sourceSubs = pair.source.getSealedSubclasses().toList()
        val targetSubs = pair.target.getSealedSubclasses().toList()
        val sourceByName = sourceSubs.associateBy { it.simpleName.asString() }
        val targetByName = targetSubs.associateBy { it.simpleName.asString() }

        val renames = validRenames(pair, sourceByName, targetByName) ?: return null

        var ok = true
        val branches = mutableListOf<SealedBranch>()
        for (sub in sourceSubs) {
            val name = sub.simpleName.asString()
            val targetSub = renames[name]?.let { targetByName[it] } ?: targetByName[name]
            if (targetSub == null) {
                unpairedSource(pair, name, targetByName.keys)
                ok = false
                continue
            }
            val kind = branchKind(sub, targetSub)
            if (kind == null) {
                unsupported(
                    pair,
                    "subtype '$name' (${describe(sub)}) cannot be paired with '${targetSub.simpleName.asString()}' " +
                        "(${describe(targetSub)}): a pair must be class to class, object to object, " +
                        "enum to enum or sealed to sealed"
                )
                ok = false
                continue
            }
            branches += SealedBranch(sub, targetSub, kind)
        }
        if (!ok) return null

        return SealedMappingDescriptor(
            sourceType = TypeInfo.fromKSType(pair.source.asType(emptyList())),
            targetType = TypeInfo.fromKSType(pair.target.asType(emptyList())),
            branches = branches,
            declaration = pair.host,
            aliasEmitMode = aliasEmitMode(pair),
            useGlobalConverters = pair.annotation.arguments
                .firstOrNull { it.name?.asString() == KraftKspConstants.ARG_USE_GLOBAL_CONVERTERS }
                ?.value as? Boolean ?: true,
        )
    }

    /** The explicit source-to-target subtype names, or null after reporting each name that does not exist. */
    private fun validRenames(
        pair: Declared,
        sourceByName: Map<String, KSClassDeclaration>,
        targetByName: Map<String, KSClassDeclaration>,
    ): Map<String, String>? {
        var ok = true
        val renames = LinkedHashMap<String, String>()
        for ((s, t) in pair.renames) {
            val sourceName = pair.source.simpleName.asString()
            val targetName = pair.target.simpleName.asString()
            when {
                s !in sourceByName -> {
                    unpairedName(
                        pair, "names source subtype '$s', which is not a direct subtype of '$sourceName'",
                        sourceByName.keys.toList(), "source"
                    )
                    ok = false
                }
                t !in targetByName -> {
                    unpairedName(
                        pair, "names target subtype '$t', which is not a direct subtype of '$targetName'",
                        targetByName.keys.toList(), "target"
                    )
                    ok = false
                }
                else -> renames[s] = t
            }
        }
        return renames.takeIf { ok }
    }

    /** Null when the two subtypes are not a supported branch pair. */
    private fun branchKind(source: KSClassDeclaration, target: KSClassDeclaration): SealedBranchKind? {
        val sameType = source.qualifiedName?.asString() == target.qualifiedName?.asString()
        return when {
            Modifier.SEALED in source.modifiers && Modifier.SEALED in target.modifiers -> SealedBranchKind.SEALED
            source.classKind == ClassKind.OBJECT && target.classKind == ClassKind.OBJECT -> SealedBranchKind.OBJECT
            source.classKind == ClassKind.ENUM_CLASS &&
                target.classKind == ClassKind.ENUM_CLASS -> SealedBranchKind.ENUM
            isConcrete(source) && isConcrete(target) -> SealedBranchKind.CLASS
            sameType -> SealedBranchKind.CLASS
            else -> null
        }
    }

    private fun aliasEmitMode(pair: Declared): AliasEmitMode {
        // Only @MapConfig carries aliasEmitMode; @MapFrom / @MapTo inherit the project setting.
        if (pair.annotationName != "@MapConfig") return AliasEmitMode.INHERIT
        val name = pair.annotation.getEnumArgOrDefault(
            name = KraftKspConstants.ARG_ALIAS_EMIT_MODE,
            default = KraftKspConstants.DEFAULT_MAP_CONFIG_ALIAS_EMIT_MODE,
            logger = logger,
            symbol = pair.host,
            annotationFqName = KraftKspConstants.FQ_MAP_CONFIG,
        )
        return try {
            AliasEmitMode.valueOf(name)
        } catch (_: IllegalArgumentException) {
            AliasEmitMode.INHERIT
        }
    }

    private fun unpairedSource(pair: Declared, name: String, targetNames: Collection<String>) {
        val target = pair.target.simpleName.asString()
        logger.report(
            KraftDiagnostic.SEALED_SUBTYPE_UNPAIRED,
            "${pair.annotationName} on '${pair.host.simpleName.asString()}': source subtype " +
                "'$name' of '${pair.source.simpleName.asString()}' has no counterpart in '$target'.\n\n" +
                "  Target subtypes: ${targetNames.joinToString(", ").ifEmpty { "(none)" }}\n\n" +
                "  Fix: add a subtype named '$name' to '$target', or " +
                "pair it with @FieldMapping(source = \"$name\", target = \"<target subtype>\").",
            pair.host
        )
    }

    private fun unpairedName(pair: Declared, what: String, available: List<String>, side: String) {
        logger.report(
            KraftDiagnostic.SEALED_SUBTYPE_UNPAIRED,
            "${pair.annotationName} on '${pair.host.simpleName.asString()}': a @FieldMapping $what.\n\n" +
                "  Direct $side subtypes: ${available.joinToString(", ").ifEmpty { "(none)" }}\n\n" +
                "  Fix: use one of the subtype names above.",
            pair.host
        )
    }

    private fun unsupported(pair: Declared, reason: String) {
        logger.report(
            KraftDiagnostic.SEALED_UNSUPPORTED_SHAPE,
            "${pair.annotationName} on '${pair.host.simpleName.asString()}' maps " +
                "'${pair.source.simpleName.asString()}' to '${pair.target.simpleName.asString()}': $reason. " +
                "Kraft maps a sealed type only to another sealed type, not yet to a flat class.\n\n" +
                "  Fix: map between two sealed hierarchies, or write the conversion with a @MapUsing converter.",
            pair.host
        )
    }
}

private fun isConcrete(decl: KSClassDeclaration) =
    decl.classKind == ClassKind.CLASS && decl.primaryConstructor != null &&
        Modifier.ABSTRACT !in decl.modifiers &&
        Modifier.SEALED !in decl.modifiers

private fun describe(decl: KSClassDeclaration): String = when {
    Modifier.SEALED in decl.modifiers -> "sealed"
    decl.classKind == ClassKind.OBJECT -> "object"
    decl.classKind == ClassKind.ENUM_CLASS -> "enum"
    decl.classKind == ClassKind.INTERFACE -> "interface"
    Modifier.ABSTRACT in decl.modifiers -> "abstract class"
    decl.classKind == ClassKind.CLASS -> "class"
    else -> decl.classKind.type
}

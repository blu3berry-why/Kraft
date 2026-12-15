package com.blu3berry.kraft.processor.util

import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.symbol.KSNode
import com.blu3berry.kraft.model.PropertyInfo
import com.blu3berry.kraft.model.descriptor.UnmappedTargetPolicy
import com.blu3berry.kraft.processor.diagnostics.KraftDiagnostic
import com.blu3berry.kraft.processor.diagnostics.report

/**
 * `KRAFT-W012` (under [UnmappedTargetPolicy.WARN]) or `KRAFT-E072` (under
 * [UnmappedTargetPolicy.STRICT]): a target property that has a default, or is nullable,
 * has no mapping source. Never called under [UnmappedTargetPolicy.IGNORE].
 */
fun KSPLogger.unmappedTarget(
    policy: UnmappedTargetPolicy,
    targetType: String,
    targetProperty: PropertyInfo,
    symbol: KSNode
) {
    val name = targetProperty.name
    val strict = policy == UnmappedTargetPolicy.STRICT
    val outcome = when {
        strict -> "and unmappedTargets = STRICT requires one."
        targetProperty.hasDefault -> "so Kraft uses its default value."
        else -> "so Kraft passes null."
    }
    val shape = if (targetProperty.hasDefault) "has a default" else "nullable, no default"
    val ignoreLine = if (targetProperty.hasDefault) {
        "Or mark it @MapIgnoreField(\"$name\") to keep its default on purpose."
    } else {
        "Or give it a default and mark it @MapIgnoreField(\"$name\") to keep null on purpose."
    }
    val lastLine = if (strict) {
        "Or relax the policy: kraft { unmappedTargets = WARN }."
    } else {
        "Or add @Suppress(\"KRAFT-W012\") to the property or to the mapping declaration."
    }
    report(
        if (strict) KraftDiagnostic.UNMAPPED_TARGET_STRICT else KraftDiagnostic.UNMAPPED_TARGET_WARN,
        """
        Property '$name' in target type '$targetType' has no mapping source, $outcome

        Target property:
          • $name: ${targetProperty.type.ksType} ($shape)

        Reported because kraft { unmappedTargets = ${policy.name} } is set.

        How to fix:
          ✓ Map it with @FieldMapping(source = "<sourceProperty>", target = "$name") on the @MapConfig object, or @MapField("<sourceProperty>") on the property.
          ✓ Or set it with @MapUsing(target = "$name") or @MapConstant val $name = ...
          ✓ $ignoreLine
            (In a @MapFrom / @MapTo class, put @MapIgnore on the property instead.)
          ✓ $lastLine
        """.trimIndent(),
        symbol
    )
}

/**
 * `KRAFT-E073`: under `nullCollections = ERROR`, property [propertyName] would turn a null
 * [sourceType] into an empty [targetType]. Both types are rendered with their nullability.
 * When the fallback is at an inner level, [enclosingSourceType] is the property's whole
 * source type, and the fix points at that inner container instead of the property's type.
 */
fun KSPLogger.nullCollectionFallback(
    propertyName: String,
    targetTypeName: String,
    sourceType: String,
    targetType: String,
    enclosingSourceType: String? = null,
    symbol: KSNode
) {
    val where = enclosingSourceType?.let { " inside $it" } ?: ""
    val nullableFix = if (enclosingSourceType == null) {
        "Make the target nullable so null survives."
    } else {
        "Make that inner container nullable in the target ($targetType?) so null survives."
    }
    report(
        KraftDiagnostic.NULL_COLLECTION_FALLBACK,
        """
        Property '$propertyName' in target type '$targetTypeName' would turn a null $sourceType$where into an empty $targetType, and nullCollections = ERROR forbids that.

        Why:
        With nullCollections = ERROR, Kraft never treats an absent collection as an empty one, so null and empty stay different.

        How to fix:
          ✓ $nullableFix
          ✓ Or decide what null becomes with @MapUsing(target = "$propertyName").
          ✓ Or allow the fallback: kraft { nullCollections = EMPTY }.
        """.trimIndent(),
        symbol
    )
}

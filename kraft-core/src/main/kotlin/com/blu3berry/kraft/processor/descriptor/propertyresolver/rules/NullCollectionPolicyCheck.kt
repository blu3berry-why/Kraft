package com.blu3berry.kraft.processor.descriptor.propertyresolver.rules

import com.blu3berry.kraft.model.PropertyInfo
import com.blu3berry.kraft.model.TypeInfo
import com.blu3berry.kraft.model.descriptor.ContainerShape
import com.blu3berry.kraft.model.descriptor.MappingContext
import com.blu3berry.kraft.model.descriptor.NullCollectionPolicy
import com.blu3berry.kraft.model.descriptor.PropertyMappingStrategy
import com.blu3berry.kraft.model.descriptor.fallsBackToEmpty
import com.blu3berry.kraft.processor.descriptor.propertyresolver.RuleOutcome
import com.blu3berry.kraft.processor.util.mappedContainerOf
import com.blu3berry.kraft.processor.util.nullCollectionFallback

/** The `nullCollections` policy, applied by [ContainerRule] to the outcome it resolved. */
internal object NullCollectionPolicyCheck {

    /**
     * Under [NullCollectionPolicy.ERROR], a resolved [PropertyMappingStrategy.ContainerMapping]
     * whose shape would fall back to an empty container at any level is reported as
     * KRAFT-E073 instead. Checking the built shape keeps the rule identical to what the
     * generator would emit, at every depth and for every container kind.
     */
    fun apply(
        target: PropertyInfo,
        ctx: MappingContext,
        outcome: RuleOutcome
    ): RuleOutcome {
        if (ctx.policies.nullCollections != NullCollectionPolicy.ERROR) return outcome
        val mapping = (outcome as? RuleOutcome.Resolved)?.strategy as? PropertyMappingStrategy.ContainerMapping
            ?: return outcome
        if (!mapping.shape.fallsBackToEmpty()) return outcome
        val sourceType = mapping.sourceProperty.type
        val level = fallbackLevel(mapping.shape, sourceType, target.type)
        ctx.logger.nullCollectionFallback(
            propertyName = target.name,
            targetTypeName = ctx.targetTypeName,
            sourceType = ContainerShapeBuilder.typeNameWithNullability(level?.first ?: sourceType),
            targetType = ContainerShapeBuilder.typeNameWithNullability(level?.second ?: target.type),
            enclosingSourceType = ContainerShapeBuilder.typeNameWithNullability(sourceType)
                .takeIf { level != null && level.first !== sourceType },
            symbol = target.declaration
        )
        return RuleOutcome.Reported
    }

    /**
     * The outermost source / target type pair whose shape node falls back to empty, walking the
     * shape and both types in step (a map's value, a linear container's element). Null when the
     * types cannot be followed, so the caller reports the whole property.
     */
    private fun fallbackLevel(shape: ContainerShape, source: TypeInfo, target: TypeInfo): Pair<TypeInfo, TypeInfo>? {
        val child = when (shape) {
            is ContainerShape.Leaf -> return null
            is ContainerShape.Linear -> shape.element
            is ContainerShape.Keyed -> shape.value
        }
        if (shape.sourceNullable && !shape.targetNullable) return source to target
        val sourceElement = mappedContainerOf(source)?.element ?: return null
        val targetElement = mappedContainerOf(target)?.element ?: return null
        return fallbackLevel(child, sourceElement, targetElement)
    }
}

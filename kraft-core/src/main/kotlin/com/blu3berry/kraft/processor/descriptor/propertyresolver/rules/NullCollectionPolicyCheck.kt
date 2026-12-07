package com.blu3berry.kraft.processor.descriptor.propertyresolver.rules

import com.blu3berry.kraft.model.PropertyInfo
import com.blu3berry.kraft.model.descriptor.MappingContext
import com.blu3berry.kraft.model.descriptor.NullCollectionPolicy
import com.blu3berry.kraft.model.descriptor.PropertyMappingStrategy
import com.blu3berry.kraft.model.descriptor.fallsBackToEmpty
import com.blu3berry.kraft.processor.descriptor.propertyresolver.RuleOutcome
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
        ctx.logger.nullCollectionFallback(
            propertyName = target.name,
            targetTypeName = ctx.targetTypeName,
            sourceType = ContainerShapeBuilder.typeNameWithNullability(mapping.sourceProperty.type),
            targetType = ContainerShapeBuilder.typeNameWithNullability(target.type),
            symbol = target.declaration
        )
        return RuleOutcome.Reported
    }
}

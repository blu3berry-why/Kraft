package com.blu3berry.kraft.processor.descriptor.propertyresolver.rules

import com.blu3berry.kraft.model.descriptor.MappingContext
import com.blu3berry.kraft.model.PropertyInfo
import com.blu3berry.kraft.model.descriptor.PropertyMappingStrategy
import com.blu3berry.kraft.processor.descriptor.propertyresolver.MappingRule
import com.blu3berry.kraft.processor.util.detailedTypeMismatch
import com.blu3berry.kraft.processor.util.isAssignableAsIs

/**
 * [MappingRule] for direct same-name property assignments: the same type, or a non-null source
 * into the nullable form of its type (roadmap #44).
 */
class DirectMatchRule : MappingRule {

    override fun tryResolve(
        target: PropertyInfo,
        ctx: MappingContext
    ): PropertyMappingStrategy? {

        val source = ctx.sourceProps[target.name] ?: return null

        if (!isAssignableAsIs(source.type, target.type)) {
            ctx.logger.detailedTypeMismatch(
                sourceType = ctx.sourceTypeName,
                targetType = ctx.targetTypeName,
                sourceProperty = source,
                targetProperty = target,
                symbol = target.declaration,
                converters = ctx.globalConverters
            )
            return null
        }

        return PropertyMappingStrategy.Direct(
            sourceProperty = source,
            targetProperty = target
        )
    }
}

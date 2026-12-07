package com.blu3berry.kraft.processor.report

import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.blu3berry.kraft.model.descriptor.ConverterDescriptor
import com.blu3berry.kraft.model.descriptor.ConverterSource
import com.blu3berry.kraft.model.descriptor.MapperDescriptor
import com.blu3berry.kraft.model.descriptor.MappingSource
import com.blu3berry.kraft.model.descriptor.PropertyMappingStrategy
import com.blu3berry.kraft.processor.util.KraftKspConstants

/**
 * Builds the `mappers` coverage entry of `kraft.report` for one generated mapper: where each
 * target property gets its value from, in constructor order (design D11 of add-target-policies).
 */
internal object MapperCoverage {

    fun of(descriptor: MapperDescriptor): ReportMapper = ReportMapper(
        source = descriptor.id.sourceQualifiedName,
        target = descriptor.id.targetQualifiedName,
        declaredBy = declaredBy(descriptor.source),
        properties = descriptor.propertyMappings.map(::property),
    )

    @Suppress("CyclomaticComplexMethod")
    private fun property(strategy: PropertyMappingStrategy): ReportProperty {
        val target = strategy.targetProperty.name
        return when (strategy) {
            is PropertyMappingStrategy.Direct -> ReportProperty(target, "property", strategy.sourceProperty.name)
            is PropertyMappingStrategy.Renamed -> ReportProperty(target, "renamed", strategy.sourceProperty.name)
            is PropertyMappingStrategy.NestedMapper -> ReportProperty(target, "nested", strategy.sourceProperty.name)
            is PropertyMappingStrategy.ValueClassWrap ->
                ReportProperty(target, "value-class", strategy.sourceProperty.name)
            is PropertyMappingStrategy.ValueClassUnwrap ->
                ReportProperty(target, "value-class", strategy.sourceProperty.name)
            is PropertyMappingStrategy.ContainerMapping ->
                ReportProperty(target, "container", strategy.sourceProperty.name)
            is PropertyMappingStrategy.ConverterFunction -> ReportProperty(
                target = target,
                from = "converter",
                source = (strategy.source as? ConverterSource.Property)?.info?.name,
                function = strategy.converter.qualifiedCallName(),
            )
            is PropertyMappingStrategy.ConstantMember -> ReportProperty(
                target = target,
                from = "constant",
                function = qualified(strategy.constant.enclosingObject, strategy.constant.memberName),
            )
            // Only the missing-source fallback produces a literal constant, and only `null`.
            is PropertyMappingStrategy.Constant -> ReportProperty(target, "null")
            is PropertyMappingStrategy.Ignored ->
                ReportProperty(target, if (strategy.byFallback) "default" else "ignored")
        }
    }

    private fun ConverterDescriptor.qualifiedCallName(): String {
        enclosingObject?.let { return qualified(it, callFunctionName) }
        return if (callPackageName.isEmpty()) callFunctionName else "$callPackageName.$callFunctionName"
    }

    private fun qualified(owner: KSClassDeclaration, member: String): String =
        "${owner.qualifiedName?.asString() ?: owner.simpleName.asString()}.$member"

    /**
     * The `@MapConfig` object, or the class carrying `@MapFrom` / `@MapTo`. A nested mapper Kraft
     * builds implicitly is recorded against its target class without that annotation: null.
     */
    private fun declaredBy(source: MappingSource): String? = when (source) {
        is MappingSource.ConfigObject -> source.configObject.qualifiedName?.asString()
        is MappingSource.ClassAnnotation -> source.annotatedClass
            .takeIf { it.hasClassMappingAnnotation() }
            ?.qualifiedName
            ?.asString()
    }

    private fun KSClassDeclaration.hasClassMappingAnnotation(): Boolean = annotations.any {
        val fq = it.annotationType.resolve().declaration.qualifiedName?.asString()
        fq == KraftKspConstants.FQ_MAP_FROM || fq == KraftKspConstants.FQ_MAP_TO
    }
}

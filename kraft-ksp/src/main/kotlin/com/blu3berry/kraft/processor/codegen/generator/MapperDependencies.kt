package com.blu3berry.kraft.processor.codegen.generator

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.blu3berry.kraft.model.descriptor.MapperDescriptor
import com.blu3berry.kraft.model.descriptor.MappingSource
import com.blu3berry.kraft.model.descriptor.PropertyMappingStrategy
import com.blu3berry.kraft.model.descriptor.converterDescriptors

/**
 * The KSP [Dependencies] of one generated mapper file (roadmap #46).
 *
 * KSP regenerates an isolating output only when one of its originating files changes, so
 * every file whose content can change the mapper must be listed:
 * - the `@MapConfig` object (or the `@MapFrom` / `@MapTo` class),
 * - the source and target classes, and the in-module supertypes they inherit properties from,
 * - every converter function the mapper calls (`@MapUsing`, `@KraftConverter`, element-wise),
 * - the same files of every nested mapper it calls, transitively ([withNestedOrigins]). A
 *   rerun scans only these files for annotations, so a nested mapper's `@MapConfig` left out
 *   of them would be rebuilt without its rules.
 *
 * That list cannot cover the converters and mappers the module has *not yet* declared. A
 * property whose types differ is resolved against the module-wide set of converters, nested
 * mappers and value classes, so a `@KraftConverter` added in any file can change it. A
 * mapper with such a property is therefore an aggregating output and is regenerated on
 * every change; a mapper whose properties all resolve locally (same type, rename, constant,
 * ignore, a `@MapUsing` on the config object) stays isolating.
 */
internal object MapperDependencies {

    /** The primary declaration's file first, so an empty result means "nothing to originate from". */
    fun originatingFiles(descriptor: MapperDescriptor): List<KSFile> {
        val files = linkedSetOf<KSFile>()
        val declaringSymbol = when (val src = descriptor.source) {
            is MappingSource.ClassAnnotation -> src.annotatedClass
            is MappingSource.ConfigObject -> src.configObject
        }
        declaringSymbol.containingFile?.let(files::add)
        files.addClassWithSupertypes(descriptor.sourceType.declaration)
        files.addClassWithSupertypes(descriptor.targetType.declaration)

        val converters = descriptor.converters +
            descriptor.propertyMappings.flatMap { strategy ->
                when (strategy) {
                    is PropertyMappingStrategy.ConverterFunction -> listOf(strategy.converter)
                    is PropertyMappingStrategy.ContainerMapping -> strategy.shape.converterDescriptors()
                    else -> emptyList()
                }
            }
        converters.forEach { converter -> converter.function?.containingFile?.let(files::add) }
        files += descriptor.nestedOriginatingFiles
        return files.toList()
    }

    /** Copies each descriptor with the originating files of the nested mappers it reaches. */
    fun withNestedOrigins(descriptors: List<MapperDescriptor>): List<MapperDescriptor> {
        val byId = descriptors.associateBy { it.id }
        return descriptors.map { descriptor ->
            val files = linkedSetOf<KSFile>()
            val seen = mutableSetOf(descriptor.id)
            val pending = ArrayDeque(descriptor.nestedDependencies)
            while (pending.isNotEmpty()) {
                val id = pending.removeFirst()
                if (!seen.add(id)) continue
                val child = byId[id] ?: continue
                files += originatingFiles(child)
                pending += child.nestedDependencies
            }
            if (files.isEmpty()) descriptor else descriptor.copy(nestedOriginatingFiles = files.toList())
        }
    }

    /** True when a converter or mapper declared anywhere in the module can change this mapper. */
    fun isAggregating(descriptor: MapperDescriptor): Boolean =
        descriptor.propertyMappings.any { !it.isResolvedLocally() }

    fun of(descriptor: MapperDescriptor, originatingFiles: List<KSFile>): Dependencies {
        @Suppress("SpreadOperator")
        return Dependencies(isAggregating(descriptor), *originatingFiles.toTypedArray())
    }

    private fun PropertyMappingStrategy.isResolvedLocally(): Boolean = when (this) {
        is PropertyMappingStrategy.Direct,
        is PropertyMappingStrategy.Renamed,
        is PropertyMappingStrategy.Constant,
        is PropertyMappingStrategy.ConstantMember,
        is PropertyMappingStrategy.Ignored -> true
        // A @MapUsing member of the config object wins before any module-wide lookup; a
        // top-level function (a @KraftConverter) was found in the module-wide registry.
        is PropertyMappingStrategy.ConverterFunction -> converter.enclosingObject != null
        is PropertyMappingStrategy.NestedMapper,
        is PropertyMappingStrategy.ValueClassWrap,
        is PropertyMappingStrategy.ValueClassUnwrap,
        is PropertyMappingStrategy.ContainerMapping -> false
    }

    private fun MutableSet<KSFile>.addClassWithSupertypes(declaration: KSClassDeclaration) {
        declaration.containingFile?.let(::add)
        declaration.getAllSuperTypes()
            .mapNotNull { (it.declaration as? KSClassDeclaration)?.containingFile }
            .forEach(::add)
    }
}

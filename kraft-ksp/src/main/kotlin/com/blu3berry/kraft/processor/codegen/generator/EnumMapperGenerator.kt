package com.blu3berry.kraft.processor.codegen.generator

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.ksp.writeTo
import com.blu3berry.kraft.config.AliasEmitMode
import com.blu3berry.kraft.model.descriptor.EnumMappingDescriptor
import com.blu3berry.kraft.processor.codegen.EnumMapperGeneratorSpi
import com.blu3berry.kraft.processor.codegen.GenerationConfig
import com.blu3berry.kraft.processor.codegen.className
import com.blu3berry.kraft.processor.sides.SideRegistry
import com.blu3berry.kraft.processor.util.CodeGenUtils
import com.blu3berry.kraft.processor.util.enumEntryNames
import com.blu3berry.kraft.processor.diagnostics.KraftDiagnostic
import com.blu3berry.kraft.processor.diagnostics.report

/**
 * Generates enum -> enum mapper functions based on EnumMappingDescriptor.
 *
 * Example output:
 *
 *   ```kotlin
 *   fun Status.toStatusDto(): StatusDto = when (this) {
 *       Status.ACTIVE  -> StatusDto.ACTIVE
 *       Status.BLOCKED -> StatusDto.BANNED
 *       else -> StatusDto.UNKNOWN
 *   }
 *   ```
 */
class EnumMapperGenerator(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val config: GenerationConfig = GenerationConfig(),
    private val sideRegistry: SideRegistry = SideRegistry.parseFromOptions(emptyMap()),
) : EnumMapperGeneratorSpi {

    override fun generate(
        descriptors: List<EnumMappingDescriptor>,
        codeGenerator: CodeGenerator
    ) {
        descriptors.forEach(::generateOne)
    }

    fun generate(descriptors: List<EnumMappingDescriptor>) {
        descriptors.forEach(::generateOne)
    }

    override fun generatedPackage(descriptor: EnumMappingDescriptor): String =
        defaultGeneratedPackage(descriptor)

    override fun generatedFunctionName(descriptor: EnumMappingDescriptor): String =
        config.functionNameFor(descriptor.sourceType.simpleName, descriptor.targetType.simpleName)

    private fun generateOne(desc: EnumMappingDescriptor) {
        val fromDecl = desc.sourceType.declaration
        val toDecl = desc.targetType.declaration

        // 1) Validate enums
        if (!validateEnums(fromDecl, toDecl)) return

        // 2) Extract real enum entries
        val fromEntries = fromDecl.enumEntryNames().toSet()
        val toEntries = toDecl.enumEntryNames().toSet()

        // 3) Validate descriptors
        if (!validateDescriptor(desc, fromEntries, toEntries)) return

        // 4) Build mapper function
        val funSpec = buildEnumMapperFunction(desc)
        val verboseFunctionName = generatedFunctionName(desc)

        // 5) Compose file path + incremental dependency
        val pkg = generatedPackage(desc)
        val fileName = CodeGenUtils.buildFileName(
            CodeGenUtils.qualifiedSegments(desc.sourceType.declaration),
            CodeGenUtils.qualifiedSegments(desc.targetType.declaration),
            "EnumMapper"
        )

        // The @MapEnum-annotated declaration is included so editing the
        // annotation arguments / fieldMappings invalidates this file even when
        // neither enum source/target type was touched.
        val sourceFiles = listOfNotNull(
            fromDecl.containingFile,
            toDecl.containingFile,
            desc.declaration?.containingFile,
        ).distinct()
        // Nothing is written without a source file, so stop before the alias is
        // recorded: the report must not list an alias no generated code defines.
        // Side resolution is skipped too, so a bad side config is only reported
        // for mappers that are actually generated. Not reachable from today's
        // scanners (derived pairs need source-declared enums, and a @MapEnum
        // declaration has a file), so this guards future descriptor sources.
        if (sourceFiles.isEmpty()) return

        val fileBuilder = FileSpec.builder(pkg, fileName)
            .addFileComment(CodeGenUtils.generatedBanner())
            .addFunction(funSpec)

        val aliasFn = buildAliasFunSpec(
            descriptor = desc,
            verboseFunctionName = verboseFunctionName,
            fromClass = desc.sourceType.className,
            toClass = desc.targetType.className,
        )
        if (aliasFn != null) fileBuilder.addFunction(aliasFn)

        val fileSpec = fileBuilder.build()

        @Suppress("SpreadOperator")
        val deps = Dependencies(false, *sourceFiles.toTypedArray())

        fileSpec.writeTo(codeGenerator, deps)

        logger.info("Generated enum mapper for ${desc.sourceType.className} → ${desc.targetType.className}")
    }


    // -------------------------------------------------------------------------
    // VALIDATION
    // -------------------------------------------------------------------------

    private fun validateEnums(from: KSClassDeclaration, to: KSClassDeclaration): Boolean {
        var ok = true
        if (from.classKind != ClassKind.ENUM_CLASS) {
            logger.report(KraftDiagnostic.MAP_ENUM_NOT_ENUM_CLASS, "'from' must be an enum class", from)
            ok = false
        }
        if (to.classKind != ClassKind.ENUM_CLASS) {
            logger.report(KraftDiagnostic.MAP_ENUM_NOT_ENUM_CLASS, "'to' must be an enum class", to)
            ok = false
        }
        return ok
    }

    private fun validateDescriptor(
        desc: EnumMappingDescriptor,
        fromEntries: Set<String>,
        toEntries: Set<String>
    ): Boolean {
        var ok = true

        // Unknown source entries
        for (mapping in desc.entries) {
            if (mapping.source !in fromEntries) {
                logger.report(
                    KraftDiagnostic.MAP_ENUM_UNKNOWN_SOURCE_ENTRY,
                    "@MapEnum error: source entry '${mapping.source}' does not exist",
                    desc.sourceType.declaration
                )
                ok = false
            }
            if (mapping.target !in toEntries) {
                logger.report(
                    KraftDiagnostic.MAP_ENUM_UNKNOWN_TARGET_ENTRY,
                    "@MapEnum error: target entry '${mapping.target}' does not exist",
                    desc.targetType.declaration
                )
                ok = false
            }
        }

        return ok
    }


    // -------------------------------------------------------------------------
    // BUILD FUNCTION
    // -------------------------------------------------------------------------

    private fun buildEnumMapperFunction(desc: EnumMappingDescriptor): FunSpec {
        val fromClass = desc.sourceType.className
        val toClass = desc.targetType.className

        val funName = generatedFunctionName(desc)

        val builder = FunSpec.builder(funName)
            .receiver(fromClass)
            .returns(toClass)

        builder.addCode("return when (this) {\n")

        // explicit mappings
        desc.entries.forEach { entry ->
            builder.addStatement(
                "    %T.%L -> %T.%L",
                fromClass, entry.source,
                toClass, entry.target
            )
        }

        builder.addCode("}\n")

        return builder.build()
    }


    private fun buildAliasFunSpec(
        descriptor: EnumMappingDescriptor,
        verboseFunctionName: String,
        fromClass: ClassName,
        toClass: ClassName,
    ): FunSpec? {
        val targetFqn = toClass.canonicalName
        val side = try {
            sideRegistry.resolveSide(targetFqn) ?: return null
        } catch (e: IllegalStateException) {
            logger.report(
                KraftDiagnostic.SIDE_CONFIGURATION_ERROR,
                e.message ?: "Kraft side configuration error.",
                null
            )
            return null
        }

        val effectiveMode = when (descriptor.aliasEmitMode) {
            AliasEmitMode.INHERIT -> side.emitMode
            else -> descriptor.aliasEmitMode
        }
        if (effectiveMode == AliasEmitMode.FULL_NAME_ONLY) return null

        val aliasName = side.template.render(
            side = side.name,
            source = fromClass.simpleName,
            target = toClass.simpleName,
        )

        val originDecl = descriptor.declaration
        val mapperOrigin = originDecl?.qualifiedName?.asString()
            ?: "${fromClass.canonicalName}->${toClass.canonicalName}"
        try {
            sideRegistry.recordAlias(
                receiverFqn = fromClass.canonicalName,
                aliasName = aliasName,
                mapperOrigin = mapperOrigin,
                targetFqn = targetFqn,
                sideName = side.name,
            )
        } catch (e: IllegalStateException) {
            logger.report(KraftDiagnostic.ALIAS_COLLISION, e.message ?: "Alias collision.", originDecl)
            return null
        }

        return FunSpec.builder(aliasName)
            .receiver(fromClass)
            .returns(toClass)
            .addKdoc("Alias generated for side ${side.name} (template = ${side.template.raw})")
            .addCode("return %N()\n", verboseFunctionName)
            .build()
    }


    companion object {
        /**
         * Default `generatedPackage` derivation, kept on the companion so
         * subclasses or alternative SPI implementations can delegate to it
         * without instantiating an [EnumMapperGenerator]. Returns the source
         * type's package suffixed with `.generated`.
         */
        fun defaultGeneratedPackage(desc: EnumMappingDescriptor): String =
            "${desc.sourceType.className.packageName}.generated"
    }
}

package com.blu3berry.kraft.policies

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.sourcesGeneratedBySymbolProcessor
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi

/** `PersonSource(val name: String)`, a `PersonDto` with [dtoParams], and the `@MapConfig` object [mapper]. */
internal fun personModels(dtoParams: String, mapper: String = DEFAULT_MAPPER): SourceFile = SourceFile.kotlin(
    "Models.kt",
    """
    data class PersonSource(val name: String)

    data class PersonDto(val name: String, $dtoParams)

    $mapper
    """
)

internal const val DEFAULT_MAPPER =
    "@com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)\n" +
        "    object PersonMapper"

internal fun unmapped(policy: String) = mapOf("kraft.unmappedTargets" to policy)

internal fun nullCollections(policy: String) = mapOf("kraft.nullCollections" to policy)

@OptIn(ExperimentalCompilerApi::class)
internal fun JvmCompilationResult.generated(fileName: String): String =
    sourcesGeneratedBySymbolProcessor.single { it.name == fileName }.readText()

/** The lines that carry [code], e.g. `[KRAFT-W012]`. */
@OptIn(ExperimentalCompilerApi::class)
internal fun JvmCompilationResult.linesWith(code: String): List<String> =
    messages.lines().filter { it.contains(code) }

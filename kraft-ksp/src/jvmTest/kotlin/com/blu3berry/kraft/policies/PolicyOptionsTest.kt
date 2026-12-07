package com.blu3berry.kraft.policies

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.sourcesGeneratedBySymbolProcessor
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/** Spec `mapping/target-policies`, requirement "Policies are read from KSP options". */
@OptIn(ExperimentalCompilerApi::class)
class PolicyOptionsTest {

    private val models = SourceFile.kotlin(
        "Models.kt",
        """
        data class PersonSource(val name: String)

        data class PersonDto(val name: String, val nickname: String?)

        @com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)
        object PersonMapper
        """
    )

    private fun generatedMapper(result: com.tschuchort.compiletesting.JvmCompilationResult): String =
        result.sourcesGeneratedBySymbolProcessor
            .single { it.name == "PersonSourceToPersonDtoMapper.kt" }
            .readText()

    @Test
    fun `Options absent`() {
        val result = TestKspRunner.compile(models)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(generatedMapper(result)).contains("nickname = null")
        assertThat(result.messages).contains("[KRAFT-W009]")
        assertThat(result.messages).doesNotContain("[KRAFT-W012]")
    }

    @Test
    fun `Lower-case value`() {
        val lower = TestKspRunner.compile(models, kspOptions = mapOf("kraft.unmappedTargets" to "warn"))
        val upper = TestKspRunner.compile(models, kspOptions = mapOf("kraft.unmappedTargets" to "WARN"))

        assertThat(lower.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(lower.messages).contains("[KRAFT-W012]")
        assertThat(generatedMapper(lower)).isEqualTo(generatedMapper(upper))
        assertThat(lower.messages.lines().filter { "[KRAFT-" in it })
            .isEqualTo(upper.messages.lines().filter { "[KRAFT-" in it })
    }

    @Test
    fun `Blank value is the default`() {
        val result = TestKspRunner.compile(models, kspOptions = mapOf("kraft.unmappedTargets" to " "))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-W009]")
    }

    @Test
    fun `Unknown value`() {
        val result = TestKspRunner.compile(models, kspOptions = mapOf("kraft.unmappedTargets" to "loud"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.messages).contains(
            "[KRAFT-E074] KSP option 'kraft.unmappedTargets' has the value 'loud', " +
                "which is not one of IGNORE, WARN, STRICT."
        )
        assertThat(result.messages).contains("kraft { unmappedTargets = WARN }")
        assertThat(result.sourcesGeneratedBySymbolProcessor.none { it.name == "PersonSourceToPersonDtoMapper.kt" })
            .isTrue()
    }

    @Test
    fun `Unknown nullCollections value`() {
        val result = TestKspRunner.compile(models, kspOptions = mapOf("kraft.nullCollections" to "drop"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.messages).contains(
            "[KRAFT-E074] KSP option 'kraft.nullCollections' has the value 'drop', " +
                "which is not one of EMPTY, ERROR."
        )
    }
}

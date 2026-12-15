package com.blu3berry.kraft.policies

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/** Spec `mapping/target-policies`, requirement "KRAFT-W012 is suppressible". */
@OptIn(ExperimentalCompilerApi::class)
class W012SuppressionTest {

    private val warn = unmapped("WARN")

    private fun suppressedMapper(code: String) =
        "@Suppress(\"$code\")\n" +
            "@com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)\n" +
            "object PersonMapper"

    @Test
    fun `Suppressed on the mapping declaration`() {
        val result = TestKspRunner.compile(
            personModels("val score: Int = 0", mapper = suppressedMapper("KRAFT-W012")),
            kspOptions = warn
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-W012")
    }

    @Test
    fun `Suppressed on the target property`() {
        val source = SourceFile.kotlin(
            "Models.kt",
            """
            data class PersonSource(val name: String)

            @com.blu3berry.kraft.mapping.MapFrom(PersonSource::class)
            data class PersonDto(val name: String, @Suppress("KRAFT-W012") val score: Int = 0)
            """
        )
        val result = TestKspRunner.compile(source, kspOptions = warn)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-W012")
    }

    @Test
    fun `An existing W009 suppression carries over`() {
        val result = TestKspRunner.compile(
            personModels("val nickname: String?", mapper = suppressedMapper("KRAFT-W009")),
            kspOptions = warn
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-W009")
        assertThat(result.messages).doesNotContain("KRAFT-W012")
    }

    @Test
    fun `A W009 suppression does not cover a defaulted target`() {
        val result = TestKspRunner.compile(
            personModels("val score: Int = 0", mapper = suppressedMapper("KRAFT-W009")),
            kspOptions = warn
        )

        assertThat(result.linesWith("[KRAFT-W012]").single()).contains("Property 'score'")
    }

    @Test
    fun `Wrong code does not suppress`() {
        val result = TestKspRunner.compile(
            personModels("val score: Int = 0", mapper = suppressedMapper("KRAFT-W001")),
            kspOptions = warn
        )

        assertThat(result.messages).contains("[KRAFT-W012]")
    }
}

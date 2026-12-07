package com.blu3berry.kraft.policies

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * Spec `mapping/target-policies`, requirements "Explicit rules opt a property out of WARN and
 * STRICT" and "Required targets fail the same way under every policy".
 */
@OptIn(ExperimentalCompilerApi::class)
class UnmappedTargetOptOutTest {

    private val strict = unmapped("STRICT")
    private val mapperFile = "PersonSourceToPersonDtoMapper.kt"

    @Test
    fun `MapIgnoreField under STRICT`() {
        val result = TestKspRunner.compile(
            personModels(
                "val score: Int = 0",
                mapper = "@com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)\n" +
                    "@com.blu3berry.kraft.config.MapIgnoreField(\"score\")\n" +
                    "object PersonMapper"
            ),
            kspOptions = strict
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains(
            """
            public fun PersonSource.toPersonDto(): PersonDto = PersonDto(
              name = this.name
            )
            """.trimIndent()
        )
        assertThat(result.messages).doesNotContain("KRAFT-E072")
    }

    @Test
    fun `MapIgnore under STRICT`() {
        val source = SourceFile.kotlin(
            "Models.kt",
            """
            data class PersonSource(val name: String)

            @com.blu3berry.kraft.mapping.MapFrom(PersonSource::class)
            data class PersonDto(val name: String, @com.blu3berry.kraft.mapping.MapIgnore val score: Int = 0)
            """
        )
        val result = TestKspRunner.compile(source, kspOptions = strict)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-E072")
    }

    @Test
    fun `MapUsing under STRICT`() {
        val result = TestKspRunner.compile(
            personModels(
                "val nickname: String?",
                mapper = "@com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)\n" +
                    "object PersonMapper {\n" +
                    "    @com.blu3berry.kraft.config.MapUsing(target = \"nickname\")\n" +
                    "    fun nick(s: PersonSource): String? = s.name\n" +
                    "}"
            ),
            kspOptions = strict
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("nickname = PersonMapper.nick(this)")
    }

    @Test
    fun `MapConstant under STRICT`() {
        val result = TestKspRunner.compile(
            personModels(
                "val score: Int = 0",
                mapper = "@com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)\n" +
                    "object PersonMapper {\n" +
                    "    @com.blu3berry.kraft.config.MapConstant val score = 7\n" +
                    "}"
            ),
            kspOptions = strict
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("score = PersonMapper.score")
    }

    @Test
    fun `FieldMapping under STRICT`() {
        val source = SourceFile.kotlin(
            "Models.kt",
            """
            data class PersonSource(val name: String, val points: Int)

            data class PersonDto(val name: String, val score: Int = 0)

            @com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)
            @com.blu3berry.kraft.config.FieldMapping(source = "points", target = "score")
            object PersonMapper
            """
        )
        val result = TestKspRunner.compile(source, kspOptions = strict)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("score = this.points")
    }

    @Test
    fun `Required target under STRICT`() {
        val result = TestKspRunner.compile(personModels("val age: Int"), kspOptions = strict)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.messages).contains("[KRAFT-E004] Required property 'age' in target type")
        assertThat(result.messages).doesNotContain("KRAFT-E072")
        assertThat(result.messages).doesNotContain("KRAFT-W012")
    }

    @Test
    fun `Required target under WARN`() {
        val result = TestKspRunner.compile(personModels("val age: Int"), kspOptions = unmapped("WARN"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.messages).contains("[KRAFT-E004]")
        assertThat(result.messages).doesNotContain("KRAFT-W012")
    }
}

package com.blu3berry.kraft.policies

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * Spec `mapping/target-policies`, requirements "IGNORE keeps today's behaviour", "WARN reports
 * every unmapped target once" and "STRICT rejects unmapped targets".
 */
@OptIn(ExperimentalCompilerApi::class)
class UnmappedTargetPolicyTest {

    private val mapperFile = "PersonSourceToPersonDtoMapper.kt"

    @Test
    fun `Explicit IGNORE`() {
        val result = TestKspRunner.compile(
            personModels("val score: Int = 0, val nickname: String?"),
            kspOptions = unmapped("IGNORE")
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains(
            """
            public fun PersonSource.toPersonDto(): PersonDto = PersonDto(
              name = this.name,
              nickname = null
            )
            """.trimIndent()
        )
        val w009 = result.linesWith("[KRAFT-W009]")
        assertThat(w009).hasSize(1)
        assertThat(w009.single()).contains("'nickname'")
        assertThat(result.messages).doesNotContain("KRAFT-W012")
        assertThat(result.messages).doesNotContain("KRAFT-E072")
    }

    @Test
    fun `WARN - Defaulted target`() {
        val result = TestKspRunner.compile(personModels("val score: Int = 0"), kspOptions = unmapped("WARN"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains(
            """
            public fun PersonSource.toPersonDto(): PersonDto = PersonDto(
              name = this.name
            )
            """.trimIndent()
        )
        val warnings = result.linesWith("[KRAFT-W012]")
        assertThat(warnings).hasSize(1)
        assertThat(warnings.single()).endsWith(
            "[KRAFT-W012] Property 'score' in target type 'PersonDto' has no mapping source, " +
                "so Kraft uses its default value."
        )
    }

    @Test
    fun `WARN - Nullable target without a default`() {
        val result = TestKspRunner.compile(personModels("val nickname: String?"), kspOptions = unmapped("WARN"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("nickname = null")
        val warnings = result.linesWith("[KRAFT-W012]")
        assertThat(warnings).hasSize(1)
        assertThat(warnings.single()).endsWith(
            "[KRAFT-W012] Property 'nickname' in target type 'PersonDto' has no mapping source, so Kraft passes null."
        )
        assertThat(result.messages).doesNotContain("KRAFT-W009")
    }

    @Test
    fun `WARN - generated code is the same as IGNORE`() {
        val models = personModels("val score: Int = 0, val nickname: String?")
        val ignore = TestKspRunner.compile(models, kspOptions = unmapped("IGNORE"))
        val warn = TestKspRunner.compile(models, kspOptions = unmapped("WARN"))

        assertThat(warn.generated(mapperFile)).isEqualTo(ignore.generated(mapperFile))
        assertThat(warn.linesWith("[KRAFT-W012]")).hasSize(2)
    }

    @Test
    fun `WARN - Fix lines`() {
        val result = TestKspRunner.compile(personModels("val score: Int = 0"), kspOptions = unmapped("WARN"))

        assertThat(result.messages).contains("Or mark it @MapIgnoreField(\"score\") to keep its default on purpose.")
        assertThat(result.messages).contains(
            "Or add @Suppress(\"KRAFT-W012\") to the property or to the mapping declaration."
        )
    }

    @Test
    fun `STRICT - Defaulted target`() {
        val result = TestKspRunner.compile(personModels("val score: Int = 0"), kspOptions = unmapped("STRICT"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        val errors = result.linesWith("[KRAFT-E072]")
        assertThat(errors).hasSize(1)
        assertThat(errors.single()).endsWith(
            "[KRAFT-E072] Property 'score' in target type 'PersonDto' has no mapping source, " +
                "and unmappedTargets = STRICT requires one."
        )
        assertThat(result.messages).contains("Or mark it @MapIgnoreField(\"score\") to keep its default on purpose.")
        assertThat(result.messages).contains("Or relax the policy: kraft { unmappedTargets = WARN }.")
        assertThat(result.messages).doesNotContain("KRAFT-E065")
    }

    @Test
    fun `STRICT - Nullable target without a default`() {
        val result = TestKspRunner.compile(personModels("val nickname: String?"), kspOptions = unmapped("STRICT"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.linesWith("[KRAFT-E072]").single()).contains("Property 'nickname'")
        assertThat(result.messages).contains(
            "Or give it a default and mark it @MapIgnoreField(\"nickname\") to keep null on purpose."
        )
        assertThat(result.messages).doesNotContain("KRAFT-W009")
        assertThat(result.messages).doesNotContain("KRAFT-W012")
    }

    /** A converter for `item` shadows a nested mapper that STRICT would reject (`note` has no source). */
    private val shadowedNestedModels = SourceFile.kotlin(
        "Models.kt",
        """
        data class ItemSource(val id: Int)
        data class ItemDto(val id: Int, val note: String? = null)
        data class Src(val item: ItemSource)
        data class Tgt(val item: ItemDto)

        @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Tgt::class)
        object M {
            @com.blu3berry.kraft.config.MapUsing(source = "item", target = "item")
            fun ItemSource.toDto(): ItemDto = ItemDto(id)
        }
        """
    )

    @Test
    fun `W001 treats a nested mapper as redundant only under the policy that would build it`() {
        val ignore = TestKspRunner.compile(shadowedNestedModels, kspOptions = unmapped("IGNORE"))
        assertThat(ignore.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(ignore.messages).contains("KRAFT-W001")

        // Removing the converter under STRICT would fail with E072, so it is not redundant.
        val strict = TestKspRunner.compile(shadowedNestedModels, kspOptions = unmapped("STRICT"))
        assertThat(strict.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(strict.messages).doesNotContain("KRAFT-W001")
    }
}

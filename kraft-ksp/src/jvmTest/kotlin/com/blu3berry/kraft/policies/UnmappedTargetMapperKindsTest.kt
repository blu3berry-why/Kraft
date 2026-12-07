package com.blu3berry.kraft.policies

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/** Spec `mapping/target-policies`, requirement "The unmapped-target policy applies to every mapper kind". */
@OptIn(ExperimentalCompilerApi::class)
class UnmappedTargetMapperKindsTest {

    @Test
    fun `Reverse mapper under STRICT`() {
        val source = SourceFile.kotlin(
            "Models.kt",
            """
            data class PersonSource(val name: String, val createdAt: Long = 0L)

            data class PersonDto(val name: String)

            @com.blu3berry.kraft.config.MapConfig(source = PersonSource::class, target = PersonDto::class)
            @com.blu3berry.kraft.config.MapReverse
            object PersonMapper
            """
        )
        val result = TestKspRunner.compile(source, kspOptions = unmapped("STRICT"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.linesWith("[KRAFT-E072]").single()).endsWith(
            "[KRAFT-E072] Property 'createdAt' in target type 'PersonSource' has no mapping source, " +
                "and unmappedTargets = STRICT requires one."
        )
    }

    @Test
    fun `MapFrom under WARN`() {
        val source = SourceFile.kotlin(
            "Models.kt",
            """
            data class PersonSource(val name: String)

            @com.blu3berry.kraft.mapping.MapFrom(PersonSource::class)
            data class PersonDto(val name: String, val score: Int = 0)
            """
        )
        val result = TestKspRunner.compile(source, kspOptions = unmapped("WARN"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.linesWith("[KRAFT-W012]").single()).contains("Property 'score'")
    }

    @Test
    fun `Implicit nested mapper under STRICT`() {
        val source = SourceFile.kotlin(
            "Models.kt",
            """
            data class Address(val city: String)
            data class AddressDto(val city: String, val zip: String? = null)
            data class Person(val address: Address)

            @com.blu3berry.kraft.mapping.MapFrom(Person::class)
            data class PersonDto(val address: AddressDto)
            """
        )
        val result = TestKspRunner.compile(source, kspOptions = unmapped("STRICT"))

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.linesWith("[KRAFT-E072]").single()).contains("Property 'zip' in target type 'AddressDto'")
    }
}

package com.blu3berry.kraft.sealed

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCompilerApi::class)
class SealedUnsupportedShapeTest {

    @Test
    fun `a sealed target with a flat source is KRAFT-E077`() {
        val result = TestKspRunner.compile(
            SourceFile.kotlin(
                "Models.kt",
                """
                package models
                import com.blu3berry.kraft.config.MapConfig

                data class ShapeFlat(val kind: String, val size: Int)
                sealed interface ShapeDto
                data class CircleDto(val r: Int) : ShapeDto

                @MapConfig(source = ShapeFlat::class, target = ShapeDto::class)
                object ShapeMapping
                """
            )
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E077]")
        assertThat(result.messages).contains(
            "@MapConfig on 'ShapeMapping' maps 'ShapeFlat' to 'ShapeDto': source 'ShapeFlat' is not a sealed type."
        )
        // The class path must not also complain about a constructor.
        assertThat(result.messages).doesNotContain("KRAFT-E007")
    }

    @Test
    fun `a sealed source mapped to a concrete target is untouched`() {
        val result = TestKspRunner.compile(
            SourceFile.kotlin(
                "Models.kt",
                """
                package models
                import com.blu3berry.kraft.config.MapConfig

                sealed class Shape(val name: String)
                class Circle(name: String, val r: Int) : Shape(name)

                data class ShapeFlat(val name: String)

                @MapConfig(source = Shape::class, target = ShapeFlat::class)
                object ShapeMapping
                """
            )
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-E077")
    }

    @Test
    fun `a generic sealed pair is KRAFT-E077`() {
        val result = TestKspRunner.compile(
            SourceFile.kotlin(
                "Models.kt",
                """
                package models
                import com.blu3berry.kraft.config.MapConfig

                sealed interface Result<T>
                data class Ok<T>(val value: T) : Result<T>
                sealed interface ResultDto<T>
                data class Ok2<T>(val value: T) : ResultDto<T>

                @MapConfig(source = Result::class, target = ResultDto::class)
                object ResultMapping
                """
            )
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E077]")
        assertThat(result.messages).contains("'Result' has type parameters")
    }

    @Test
    fun `an object paired with a class is KRAFT-E077`() {
        val a = SourceFile.kotlin(
            "A.kt",
            """
            package a
            sealed interface Shape
            object Origin : Shape
            """
        )
        val b = SourceFile.kotlin(
            "B.kt",
            """
            package b
            import com.blu3berry.kraft.config.MapConfig

            sealed interface Shape
            data class Origin(val x: Int) : Shape

            @MapConfig(source = a.Shape::class, target = Shape::class)
            object ShapeMapping
            """
        )
        val result = TestKspRunner.compile(a, b)

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E077]")
        assertThat(result.messages).contains(
            "subtype 'Origin' (object) cannot be paired with 'Origin' (class): a pair must be class to class, " +
                "object to object, enum to enum or sealed to sealed"
        )
    }

    @Test
    fun `a sealed property type without a sealed mapping keeps its existing error`() {
        val result = TestKspRunner.compile(
            SourceFile.kotlin(
                "Models.kt",
                """
                package models
                import com.blu3berry.kraft.mapping.MapFrom

                sealed interface Shape
                data class Circle(val r: Int) : Shape
                sealed interface ShapeDto
                data class CircleDto(val r: Int) : ShapeDto

                data class Source(val shape: Shape)

                @MapFrom(Source::class)
                data class Target(val shape: ShapeDto)
                """
            )
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E005]")
        assertThat(result.messages).doesNotContain("KRAFT-E077")
    }
}

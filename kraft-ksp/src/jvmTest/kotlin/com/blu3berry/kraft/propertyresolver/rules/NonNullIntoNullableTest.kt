package com.blu3berry.kraft.propertyresolver.rules

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * Roadmap #44: Kotlin accepts a `T` where a `T?` is expected, so a non-null source property
 * maps into a nullable target for same-type, collection, enum and converter pairs, with no
 * safe call. The reverse direction (nullable into non-null) still fails with KRAFT-E005.
 */
@OptIn(ExperimentalCompilerApi::class)
class NonNullIntoNullableTest {

    private fun generated(models: String): String =
        TestKspRunner.compileAndReturnGenerated(SourceFile.kotlin("Models.kt", models))
            .first { it.name.contains("Src") }
            .readText()

    private fun failure(models: String): JvmCompilationResult =
        TestKspRunner.compile(SourceFile.kotlin("Models.kt", models))

    // ---------- Accepted: non-null into nullable ----------

    @Test
    fun `same type is assigned directly`() {
        val text = generated(
            """
            package models

            data class Src(val name: String)
            data class Dst(val name: String?)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(text).contains("name = this.name")
    }

    @Test
    fun `same collection type is assigned directly`() {
        val text = generated(
            """
            package models

            data class Src(val labels: List<String>)
            data class Dst(val labels: List<String>?)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(text).contains("labels = this.labels")
        assertThat(text).doesNotContain("labels = this.labels?")
        assertThat(text).doesNotContain("labels = this.labels.")
    }

    @Test
    fun `@MapEnum pair calls the enum mapper without a safe call`() {
        val text = generated(
            """
            package models

            enum class Status { ACTIVE, DISABLED }
            enum class StatusDto { ACTIVE, INACTIVE }

            @com.blu3berry.kraft.config.MapEnum(
                source = Status::class,
                target = StatusDto::class,
                fieldMappings = [com.blu3berry.kraft.config.FieldMapping(source = "DISABLED", target = "INACTIVE")]
            )
            object StatusMapping

            data class Src(val status: Status)
            data class Dst(val status: StatusDto?)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(text).contains("status = this.status.toStatusDto()")
        assertThat(text).doesNotContain("this.status?.")
    }

    @Test
    fun `auto-derived enum pair calls the enum mapper without a safe call`() {
        val text = generated(
            """
            package models

            enum class Priority { LOW, HIGH }
            enum class PriorityDto { LOW, HIGH }

            data class Src(val priority: Priority)
            data class Dst(val priority: PriorityDto?)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(text).contains("priority = this.priority.toPriorityDto()")
        assertThat(text).doesNotContain("this.priority?.")
    }

    @Test
    fun `@KraftConverter pair calls the converter without a safe call`() {
        val text = generated(
            """
            package models

            data class Millis(val raw: Long)

            @com.blu3berry.kraft.config.KraftConverter
            fun Millis.toEpochMillis(): Long = raw

            data class Src(val createdAt: Millis)
            data class Dst(val createdAt: Long?)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(text).contains("createdAt = this.createdAt.toEpochMillis()")
        assertThat(text).doesNotContain("this.createdAt?.")
    }

    @Test
    fun `same type under a @FieldMapping rename is assigned directly`() {
        val text = generated(
            """
            package models

            import com.blu3berry.kraft.config.FieldMapping

            data class Src(val fullName: String)
            data class Dst(val name: String?)

            @com.blu3berry.kraft.config.MapConfig(
                source = Src::class,
                target = Dst::class,
                fieldMappings = [FieldMapping(source = "fullName", target = "name")]
            )
            object SrcMapper
            """
        )

        assertThat(text).contains("name = this.fullName")
    }

    // ---------- Still rejected: nullable into non-null ----------

    @Test
    fun `nullable same type into non-null still fails with KRAFT-E005`() {
        val result = failure(
            """
            package models

            data class Src(val name: String?)
            data class Dst(val name: String)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E005]")
        assertThat(result.messages).contains("Type mismatch for property 'name'")
        assertThat(result.messages).contains("only nullability differs")
    }

    @Test
    fun `nullable converter source into non-null target still fails with KRAFT-E005`() {
        val result = failure(
            """
            package models

            data class Millis(val raw: Long)

            @com.blu3berry.kraft.config.KraftConverter
            fun Millis.toEpochMillis(): Long = raw

            data class Src(val createdAt: Millis?)
            data class Dst(val createdAt: Long)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Dst::class)
            object SrcMapper
            """
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E005]")
        assertThat(result.messages).contains("Type mismatch for property 'createdAt'")
    }

    @Test
    fun `nullable rename source into non-null target still fails with KRAFT-E005`() {
        val result = failure(
            """
            package models

            import com.blu3berry.kraft.config.FieldMapping

            data class Src(val fullName: String?)
            data class Dst(val name: String)

            @com.blu3berry.kraft.config.MapConfig(
                source = Src::class,
                target = Dst::class,
                fieldMappings = [FieldMapping(source = "fullName", target = "name")]
            )
            object SrcMapper
            """
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E005]")
    }
}

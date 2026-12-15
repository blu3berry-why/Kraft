package com.blu3berry.kraft.policies

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * Spec `mapping/target-policies`, requirements "EMPTY keeps the empty-collection fallback" and
 * "ERROR rejects the empty-collection fallback".
 */
@OptIn(ExperimentalCompilerApi::class)
class NullCollectionPolicyTest {

    private val mapperFile = "SrcToTgtMapper.kt"
    private val error = nullCollections("ERROR")

    private fun models(srcType: String, tgtType: String, prop: String = "items", mapperBody: String = "") =
        SourceFile.kotlin(
            "Models.kt",
            """
            data class ItemSource(val id: Int)
            data class ItemDto(val id: Int)
            data class Src(val $prop: $srcType)
            data class Tgt(val $prop: $tgtType)

            @com.blu3berry.kraft.config.MapConfig(source = Src::class, target = Tgt::class)
            object M $mapperBody
            """
        )

    @Test
    fun `Explicit EMPTY`() {
        val result = TestKspRunner.compile(
            models("List<ItemSource>?", "List<ItemDto>"),
            kspOptions = nullCollections("EMPTY")
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("items = this.items?.map { it.toItemDto() } ?: emptyList()")
        assertThat(result.messages).doesNotContain("KRAFT-E073")
    }

    @Test
    fun `Top-level nullable list`() {
        val result = TestKspRunner.compile(models("List<ItemSource>?", "List<ItemDto>"), kspOptions = error)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        val errors = result.linesWith("[KRAFT-E073]")
        assertThat(errors).hasSize(1)
        assertThat(errors.single()).endsWith(
            "[KRAFT-E073] Property 'items' in target type 'Tgt' would turn a null List<ItemSource>? " +
                "into an empty List<ItemDto>, and nullCollections = ERROR forbids that."
        )
        assertThat(result.messages).contains("Or decide what null becomes with @MapUsing(target = \"items\").")
        assertThat(result.messages).doesNotContain("KRAFT-E005")
        assertThat(result.messages).doesNotContain("KRAFT-E004")
    }

    @Test
    fun `Nullable map`() {
        val result = TestKspRunner.compile(
            models("Map<String, ItemSource>?", "Map<String, ItemDto>", prop = "byId"),
            kspOptions = error
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.linesWith("[KRAFT-E073]").single()).contains("Property 'byId'")
    }

    @Test
    fun `Nullable array of identical elements`() {
        val result = TestKspRunner.compile(models("Array<ItemDto>?", "List<ItemDto>"), kspOptions = error)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.linesWith("[KRAFT-E073]").single()).contains("a null Array<ItemDto>? into an empty List<ItemDto>")
    }

    @Test
    fun `Inner nullable level`() {
        val result = TestKspRunner.compile(
            models("List<List<ItemSource>?>", "List<List<ItemDto>>", prop = "grid"),
            kspOptions = error
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
        assertThat(result.linesWith("[KRAFT-E073]").single()).contains(
            "Property 'grid' in target type 'Tgt' would turn a null List<ItemSource>? inside List<List<ItemSource>?> " +
                "into an empty List<ItemDto>"
        )
        assertThat(result.messages).contains("Make that inner container nullable in the target (List<ItemDto>?)")
    }

    @Test
    fun `Nullable target is allowed`() {
        val result = TestKspRunner.compile(models("List<ItemSource>?", "List<ItemDto>?"), kspOptions = error)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("items = this.items?.map { it.toItemDto() }")
        assertThat(result.generated(mapperFile)).doesNotContain("emptyList()")
    }

    @Test
    fun `Nullable elements are not affected`() {
        val result = TestKspRunner.compile(models("List<ItemSource?>", "List<ItemDto>"), kspOptions = error)

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.generated(mapperFile)).contains("items = this.items.mapNotNull { it?.toItemDto() }")
    }

    @Test
    fun `MapUsing opts a property out`() {
        val result = TestKspRunner.compile(
            models(
                "List<ItemSource>?",
                "List<ItemDto>",
                mapperBody = """
                {
                    @com.blu3berry.kraft.config.MapUsing(target = "items")
                    fun items(s: Src): List<ItemDto> = s.items.orEmpty().map { ItemDto(it.id) }
                }
                """
            ),
            kspOptions = error
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-E073")
        assertThat(result.messages).doesNotContain("KRAFT-W001")
    }

    @Test
    fun `Property-source MapUsing replacing a forbidden fallback is not redundant`() {
        val result = TestKspRunner.compile(
            models(
                "List<ItemSource>?",
                "List<ItemDto>",
                mapperBody = """
                {
                    @com.blu3berry.kraft.config.MapUsing(source = "items", target = "items")
                    fun List<ItemSource>?.toDtos(): List<ItemDto> = this?.map { ItemDto(it.id) } ?: emptyList()
                }
                """
            ),
            kspOptions = error
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-E073")
        assertThat(result.messages).doesNotContain("KRAFT-W001")
    }

    @Test
    fun `Same-kind container differing only in nullability is E005 under both policies`() {
        for (options in listOf(nullCollections("EMPTY"), error)) {
            val result = TestKspRunner.compile(models("List<String>?", "List<String>"), kspOptions = options)

            assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.COMPILATION_ERROR)
            assertThat(result.messages).contains("[KRAFT-E005]")
            assertThat(result.messages).doesNotContain("KRAFT-E073")
        }
    }
}

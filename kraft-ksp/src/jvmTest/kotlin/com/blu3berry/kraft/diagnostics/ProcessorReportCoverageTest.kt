package com.blu3berry.kraft.diagnostics

import com.blu3berry.kraft.TestKspRunner
import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.sourcesGeneratedBySymbolProcessor
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * Covers the `diagnostics/processor-report` requirements added by add-target-policies: the
 * `policies` object and the per-mapper `mappers` coverage section. Assertions run on
 * whitespace-free JSON.
 */
@OptIn(ExperimentalCompilerApi::class)
class ProcessorReportCoverageTest {

    private val reportOn = mapOf("kraft.report" to "true")

    private fun compactReport(text: String, options: Map<String, String> = reportOn): String {
        val result = TestKspRunner.compile(SourceFile.kotlin("Models.kt", text), kspOptions = options)
        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        val file = result.sourcesGeneratedBySymbolProcessor
            .single { it.name == "report.json" && it.parentFile.name == "kraft" }
        return compact(file.readText())
    }

    /** Whitespace outside JSON strings removed. */
    private fun compact(json: String): String {
        val out = StringBuilder()
        var inString = false
        var escaped = false
        for (c in json) {
            when {
                inString -> {
                    out.append(c)
                    when {
                        escaped -> escaped = false
                        c == '\\' -> escaped = true
                        c == '"' -> inString = false
                    }
                }
                c == '"' -> { inString = true; out.append(c) }
                !c.isWhitespace() -> out.append(c)
            }
        }
        return out.toString()
    }

    /** The `mappers` array: everything after its key, which is the last key of the report. */
    private fun mappersOf(report: String): String = report.substringAfter("\"mappers\":").removeSuffix("}")

    @Test
    fun `Defaults`() {
        val report = compactReport(
            """
            package app
            @com.blu3berry.kraft.mapping.MapFrom(A::class) data class B(val x: Int)
            data class A(val x: Int)
            """
        )

        assertThat(report).startsWith("{\"schemaVersion\":1,")
        assertThat(report).contains(""""policies":{"unmappedTargets":"IGNORE","nullCollections":"EMPTY"}""")
    }

    @Test
    fun `Policies set through options are reported`() {
        val report = compactReport(
            """
            package app
            data class A(val x: Int)
            @com.blu3berry.kraft.mapping.MapFrom(A::class) data class B(val x: Int)
            """,
            reportOn + mapOf("kraft.unmappedTargets" to "warn", "kraft.nullCollections" to "ERROR")
        )

        assertThat(report).contains(""""policies":{"unmappedTargets":"WARN","nullCollections":"ERROR"}""")
    }

    @Test
    fun `One entry per mapper`() {
        val report = compactReport(
            """
            package app
            data class A(val x: Int)
            @com.blu3berry.kraft.mapping.MapFrom(A::class) data class B(val x: Int)
            """
        )

        assertThat(mappersOf(report)).isEqualTo(
            """[{"source":"app.A","target":"app.B","declaredBy":"app.B",""" +
                """"properties":[{"target":"x","from":"property","source":"x"}]}]"""
        )
    }

    @Test
    fun `No mappers`() {
        val report = compactReport(
            """
            package app
            data class Money(val cents: Long)
            @com.blu3berry.kraft.config.KraftConverter fun Money.toCents(): Long = cents
            """
        )

        assertThat(report).endsWith(""""mappers":[]}""")
    }

    @Test
    fun `Every kind in one mapper`() {
        val report = compactReport(
            """
            package app

            import com.blu3berry.kraft.config.FieldMapping
            import com.blu3berry.kraft.config.MapConfig
            import com.blu3berry.kraft.config.MapConstant
            import com.blu3berry.kraft.config.MapIgnoreField
            import com.blu3berry.kraft.config.MapUsing

            data class Inner(val v: Int)
            data class InnerDto(val v: Int)

            data class S(val name: String, val first: String, val tags: List<Inner>?, val inner: Inner, val code: Int)
            data class T(
                val name: String,
                val full: String,
                val tags: List<InnerDto>,
                val score: Int = 0,
                val nickname: String?,
                val hidden: Int = 1,
                val currency: String,
                val inner: InnerDto,
                val label: String,
                val code: String,
            )

            @MapConfig(source = S::class, target = T::class)
            @FieldMapping(source = "first", target = "full")
            @MapIgnoreField("hidden")
            object M {
                @MapConstant val currency = "HUF"
                @MapUsing(target = "label") fun label(s: S): String = s.name + "!"
                @MapUsing(source = "code", target = "code") fun Int.asCode(): String = toString()
            }
            """
        )

        assertThat(mappersOf(report)).contains(
            """{"source":"app.S","target":"app.T","declaredBy":"app.M","properties":[""" +
                """{"target":"name","from":"property","source":"name"},""" +
                """{"target":"full","from":"renamed","source":"first"},""" +
                """{"target":"tags","from":"container","source":"tags"},""" +
                """{"target":"score","from":"default"},""" +
                """{"target":"nickname","from":"null"},""" +
                """{"target":"hidden","from":"ignored"},""" +
                """{"target":"currency","from":"constant","function":"app.M.currency"},""" +
                """{"target":"inner","from":"nested","source":"inner"},""" +
                """{"target":"label","from":"converter","function":"app.M.label"},""" +
                """{"target":"code","from":"converter","source":"code","function":"app.M.asCode"}]}"""
        )
        // The implicit nested mapper Inner -> InnerDto has no declaring annotation.
        assertThat(mappersOf(report)).contains(
            """{"source":"app.Inner","target":"app.InnerDto","declaredBy":null,"""
        )
    }

    @Test
    fun `Reverse mapper`() {
        val report = compactReport(
            """
            package app
            data class A(val x: Int)
            data class B(val x: Int)

            @com.blu3berry.kraft.config.MapConfig(source = A::class, target = B::class)
            @com.blu3berry.kraft.config.MapReverse
            object AbMapper
            """
        )

        val mappers = mappersOf(report)
        assertThat(mappers).contains(""""source":"app.A","target":"app.B","declaredBy":"app.AbMapper"""")
        assertThat(mappers).contains(""""source":"app.B","target":"app.A","declaredBy":"app.AbMapper"""")
    }

    @Test
    fun `Implicit nested mapper into a class annotated for another source`() {
        val report = compactReport(
            """
            package app
            data class Other(val id: Int)
            data class Inner(val id: Int)
            @com.blu3berry.kraft.mapping.MapFrom(Other::class) data class InnerDto(val id: Int)
            data class S(val inner: Inner)
            data class T(val inner: InnerDto)

            @com.blu3berry.kraft.config.MapConfig(source = S::class, target = T::class)
            object M
            """
        )

        val mappers = mappersOf(report)
        assertThat(mappers).contains(""""source":"app.Inner","target":"app.InnerDto","declaredBy":null""")
        assertThat(mappers).contains(""""source":"app.Other","target":"app.InnerDto","declaredBy":"app.InnerDto"""")
    }
}

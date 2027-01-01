package com.blu3berry.kraft.gradle

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Roadmap #36: what Kraft costs a build. Opt-in (`-Dkraft.benchmark=true`), never asserts on
 * timings, writes a markdown table to `build/reports/kraft-benchmark.md`. See
 * `docs/developer-guide/benchmarks.md`.
 *
 * Metric: wall-clock of the whole `compileKotlin` Gradle invocation, median of [RUNS] runs
 * after one warm-up run per scenario.
 */
@EnabledIfSystemProperty(named = "kraft.benchmark", matches = "true")
class BuildTimeBenchmarkTest {

    private val kotlinVersion = System.getProperty("kraft.test.kotlinVersion")
    private val kspVersion = System.getProperty("kraft.test.kspVersion")
    private val pluginVersion = System.getProperty("kraft.test.pluginVersion")
    private val testRepo = File(System.getProperty("kraft.test.repo"))
    private val libsRepo = File(System.getProperty("kraft.test.libsRepo"))
    private val gradleVersion: String? = System.getProperty("kraft.test.gradleVersion")
    private val testKitDir: String? = System.getProperty("kraft.test.testKitDir")

    @TempDir
    lateinit var projectDir: File

    private fun build(): Long {
        val runner = GradleRunner.create()
            .withProjectDir(projectDir)
            .withArguments("compileKotlin", "--stacktrace")
            .let { if (gradleVersion.isNullOrBlank()) it else it.withGradleVersion(gradleVersion) }
            .let { if (testKitDir.isNullOrBlank()) it else it.withTestKitDir(File(testKitDir)) }
        val start = System.nanoTime()
        runner.build()
        return (System.nanoTime() - start) / NANOS_PER_MILLI
    }

    private fun writeProject(mappers: Int, withKraft: Boolean) {
        projectDir.deleteRecursively()
        projectDir.mkdirs()
        writeBuildFiles(withKraft)
        writeSources(mappers, withKraft)
    }

    private fun writeBuildFiles(withKraft: Boolean) {
        File(projectDir, "settings.gradle.kts").writeText(
            """
            pluginManagement {
                repositories {
                    maven(url = "${testRepo.toURI()}")
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositories {
                    maven(url = "${libsRepo.toURI()}")
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "kraft-benchmark"
            """.trimIndent()
        )
        File(projectDir, "gradle.properties").writeText(
            "org.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=768m\n"
        )
        val kraftPlugins = if (withKraft) {
            """
            id("com.google.devtools.ksp") version "$kspVersion"
            id("com.blu3berry.kraft") version "$pluginVersion"
            """
        } else {
            ""
        }
        File(projectDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("org.jetbrains.kotlin.jvm") version "$kotlinVersion"
                $kraftPlugins
            }
            """.trimIndent()
        )
    }

    private fun writeSources(mappers: Int, withKraft: Boolean) {
        val src = File(projectDir, "src/main/kotlin/bench").apply { mkdirs() }
        repeat(mappers) { i ->
            File(src, "Model$i.kt").writeText(
                """
                package bench
                data class Dto$i(val id: Int, val name: String, val email: String, val tags: List<String>)
                data class Domain$i(val id: Int, val name: String, val email: String, val tags: List<String>)
                """.trimIndent()
            )
            if (withKraft) {
                File(src, "Mapper$i.kt").writeText(
                    """
                    package bench
                    import com.blu3berry.kraft.config.MapConfig

                    @MapConfig(source = Dto$i::class, target = Domain$i::class)
                    object Mapper$i
                    """.trimIndent()
                )
            }
        }
        File(src, "Unrelated.kt").writeText("package bench\nfun unrelated(): Int = 1")
    }

    private fun editFile(name: String, body: String) =
        File(projectDir, "src/main/kotlin/bench/$name").writeText(body)

    private fun median(action: () -> Long): Long {
        action() // warm-up
        return List(RUNS) { action() }.sorted()[RUNS / 2]
    }

    private fun clean() = GradleRunner.create()
        .withProjectDir(projectDir)
        .withArguments("clean")
        .let { if (gradleVersion.isNullOrBlank()) it else it.withGradleVersion(gradleVersion) }
        .let { if (testKitDir.isNullOrBlank()) it else it.withTestKitDir(File(testKitDir)) }
        .build()

    @Test
    fun `measure build time for growing mapper counts`() {
        val rows = StringBuilder(
            "| mappers | clean, no Kraft | clean, Kraft | no-op rebuild | " +
                "edit one mapped class | edit unrelated file |\n|---|---|---|---|---|---|\n"
        )
        for (n in COUNTS) {
            writeProject(n, withKraft = false)
            val cleanPlain = median { clean(); build() }

            writeProject(n, withKraft = true)
            val cleanKraft = median { clean(); build() }
            build()
            val noOp = median { build() }
            var tick = 0
            val editMapped = median {
                tick++
                editFile(
                    "Model0.kt",
                    """
                    package bench
                    data class Dto0(val id: Int, val name: String, val email: String, val tags: List<String>)
                    data class Domain0(val id: Int, val name: String, val email: String, val tags: List<String>)
                    val touched$tick = $tick
                    """.trimIndent()
                )
                build()
            }
            val editUnrelated = median {
                tick++
                editFile("Unrelated.kt", "package bench\nfun unrelated(): Int = $tick")
                build()
            }
            rows.append("| $n | $cleanPlain ms | $cleanKraft ms | $noOp ms | $editMapped ms | $editUnrelated ms |\n")
        }
        val report = File("build/reports/kraft-benchmark.md")
        report.parentFile.mkdirs()
        report.writeText(
            "Kotlin $kotlinVersion, KSP $kspVersion, Kraft $pluginVersion, " +
                "Gradle ${gradleVersion ?: "default"}, JVM ${System.getProperty("java.version")}, " +
                "${Runtime.getRuntime().availableProcessors()} CPUs. Median of $RUNS runs.\n\n$rows"
        )
        println(report.readText())
    }

    private companion object {
        const val RUNS = 3
        const val NANOS_PER_MILLI = 1_000_000L
        val COUNTS = listOf(10, 50, 200, 500)
    }
}

package com.blu3berry.kraft.gradle

import com.google.common.truth.Truth.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Functional test for the `unmappedTargets` / `nullCollections` DSL (add-target-policies):
 * the typed properties reach KSP as `kraft.unmappedTargets` / `kraft.nullCollections`. Kept out
 * of [KraftGradlePluginFunctionalTest], which is at detekt's class-size limit; the setup
 * mirrors its settings, header and args probe.
 */
class KraftPolicyDslFunctionalTest {

    private val kotlinVersion = System.getProperty("kraft.test.kotlinVersion")
    private val kspVersion = System.getProperty("kraft.test.kspVersion")
    private val pluginVersion = System.getProperty("kraft.test.pluginVersion")
    private val testRepo = File(System.getProperty("kraft.test.repo"))
    private val libsRepo = File(System.getProperty("kraft.test.libsRepo"))
    private val gradleVersion: String? = System.getProperty("kraft.test.gradleVersion")

    /** The TestKit home CI caches; see [KraftGradlePluginFunctionalTest]. Unset locally. */
    private val testKitDir: String? = System.getProperty("kraft.test.testKitDir")

    @TempDir
    lateinit var projectDir: File

    private fun writeSettings() {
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
            rootProject.name = "kraft-plugin-test"
            """.trimIndent()
        )
        File(projectDir, "gradle.properties").writeText(
            "org.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=768m\n"
        )
    }

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir)
        .withArguments(*arguments, "--stacktrace")
        .let { if (gradleVersion.isNullOrBlank()) it else it.withGradleVersion(gradleVersion) }
        .let { if (testKitDir.isNullOrBlank()) it else it.withTestKitDir(File(testKitDir)) }

    private fun buildScriptHeader(): String =
        """
        plugins {
            id("org.jetbrains.kotlin.multiplatform") version "$kotlinVersion"
            id("com.google.devtools.ksp") version "$kspVersion"
            id("com.blu3berry.kraft") version "$pluginVersion"
        }

        kotlin {
            jvm()
        }
        """.trimIndent()

    /** Task that prints the effective KSP arguments map. */
    private fun probeTask(): String =
        """
        tasks.register("kraftArgsProbe") {
            val kspExt = project.extensions.getByName("ksp")
            val kspArgs = kspExt.javaClass.methods
                .firstOrNull { it.name == "getArguments" }
                ?.invoke(kspExt)
                .toString()
            doLast {
                println("KSPARGS=" + kspArgs)
            }
        }
        """.trimIndent()

    @Test
    fun `kraft DSL target policies emit their KSP args only when set`() {
        writeSettings()
        File(projectDir, "build.gradle.kts").writeText(
            """
            ${buildScriptHeader()}

            kraft {
                // Bare policy names, no import: the extension exposes them.
                unmappedTargets = STRICT
                nullCollections = ERROR
            }

            ${probeTask()}
            """.trimIndent()
        )
        val output = runner("kraftArgsProbe").build().output
        assertThat(output).contains("kraft.unmappedTargets=STRICT")
        assertThat(output).contains("kraft.nullCollections=ERROR")

        File(projectDir, "build.gradle.kts").writeText(
            """
            ${buildScriptHeader()}

            kraft {
                unmappedTargets.set(com.blu3berry.kraft.gradle.UnmappedTargetPolicy.WARN)
            }

            ${probeTask()}
            """.trimIndent()
        )
        val typed = runner("kraftArgsProbe").build().output
        assertThat(typed).contains("kraft.unmappedTargets=WARN")
        assertThat(typed).doesNotContain("kraft.nullCollections")

        File(projectDir, "build.gradle.kts").writeText(
            """
            ${buildScriptHeader()}

            kraft { }

            ${probeTask()}
            """.trimIndent()
        )
        val unset = runner("kraftArgsProbe").build().output
        assertThat(unset).doesNotContain("kraft.unmappedTargets")
        assertThat(unset).doesNotContain("kraft.nullCollections")
    }
}

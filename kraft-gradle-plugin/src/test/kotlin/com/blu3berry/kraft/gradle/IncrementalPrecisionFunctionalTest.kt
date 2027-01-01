package com.blu3berry.kraft.gradle

import com.google.common.truth.Truth.assertThat
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.File

/**
 * Roadmap #36: the other half of the incremental story. [IncrementalProcessingFunctionalTest]
 * proves a mapper follows an edit; these tests prove Kraft does not redo work it does not need
 * to: a no-change rebuild is up to date, and an unrelated edit leaves the mapper file alone.
 *
 * Same local-repo setup as [IncrementalProcessingFunctionalTest].
 */
class IncrementalPrecisionFunctionalTest {

    private val kotlinVersion = System.getProperty("kraft.test.kotlinVersion")
    private val kspVersion = System.getProperty("kraft.test.kspVersion")
    private val pluginVersion = System.getProperty("kraft.test.pluginVersion")
    private val testRepo = File(System.getProperty("kraft.test.repo"))
    private val libsRepo = File(System.getProperty("kraft.test.libsRepo"))
    private val gradleVersion: String? = System.getProperty("kraft.test.gradleVersion")
    private val testKitDir: String? = System.getProperty("kraft.test.testKitDir")

    @TempDir
    lateinit var projectDir: File

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir)
        .withArguments(*arguments, "--stacktrace")
        .let { if (gradleVersion.isNullOrBlank()) it else it.withGradleVersion(gradleVersion) }
        .let { if (testKitDir.isNullOrBlank()) it else it.withTestKitDir(File(testKitDir)) }

    enum class Shape(
        val sourceRoot: String,
        val generatedRoot: String,
        val compileTask: String,
        val kspTask: String,
    ) {
        KMP(
            "src/commonMain/kotlin",
            "build/generated/ksp/metadata/commonMain/kotlin",
            "compileKotlinJvm",
            "kspCommonMainKotlinMetadata",
        ),
        JVM("src/main/kotlin", "build/generated/ksp/main/kotlin", "compileKotlin", "kspKotlin"),
    }

    private fun writeBuild(shape: Shape) {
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
            rootProject.name = "kraft-precision-test"
            """.trimIndent()
        )
        File(projectDir, "gradle.properties").writeText(
            "org.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=768m\n"
        )
        val kotlinPlugin = when (shape) {
            Shape.KMP -> "org.jetbrains.kotlin.multiplatform"
            Shape.JVM -> "org.jetbrains.kotlin.jvm"
        }
        val kotlinBlock = if (shape == Shape.KMP) "kotlin { jvm(); js { nodejs() } }" else ""
        File(projectDir, "build.gradle.kts").writeText(
            """
            plugins {
                id("$kotlinPlugin") version "$kotlinVersion"
                id("com.google.devtools.ksp") version "$kspVersion"
                id("com.blu3berry.kraft") version "$pluginVersion"
            }
            $kotlinBlock
            """.trimIndent()
        )
        write(shape, "com/example/Mappers.kt",
            """
            package com.example
            import com.blu3berry.kraft.config.MapConfig

            @MapConfig(source = UserDto::class, target = User::class)
            object Mappers
            """)
        write(shape, "com/example/Models.kt",
            """
            package com.example
            data class UserDto(val id: Int, val name: String)
            data class User(val id: Int, val name: String)
            """)
        write(shape, "com/example/Unrelated.kt", "package com.example\nfun unrelated(): Int = 1")
    }

    private fun write(shape: Shape, path: String, content: String) {
        File(projectDir, "${shape.sourceRoot}/$path")
            .apply { parentFile.mkdirs() }
            .writeText(content.trimIndent())
    }

    private fun mapperFile(shape: Shape): File =
        File(projectDir, shape.generatedRoot)
            .walkTopDown().single { it.isFile && it.name == "UserDtoToUserMapper.kt" }

    private fun BuildResult.outcome(shape: Shape): TaskOutcome? = task(":${shape.kspTask}")?.outcome

    /**
     * On a KMP module the generated directory is also a `commonMain` source root, so the
     * first rebuild after a clean build sees `kspConfig.commonSourceRoots` gain the file KSP
     * just wrote and runs KSP once more. The build after that is up to date. On kotlin-jvm
     * the second build is already up to date. Measured with `--info`, 2027-01-01.
     */
    @ParameterizedTest
    @EnumSource(Shape::class)
    fun `rebuild without any change settles to an up to date KSP task`(shape: Shape) {
        writeBuild(shape)
        val first = runner(shape.compileTask).build()
        assertThat(first.outcome(shape)).isEqualTo(TaskOutcome.SUCCESS)

        if (shape == Shape.KMP) {
            val settle = runner(shape.compileTask).build()
            assertThat(settle.outcome(shape)).isEqualTo(TaskOutcome.SUCCESS)
        }

        val next = runner(shape.compileTask).build()
        assertThat(next.outcome(shape)).isEqualTo(TaskOutcome.UP_TO_DATE)
    }

    /**
     * Only on kotlin-jvm: there KSP processes dirty files only and keeps the outputs of clean
     * ones. A KMP module reprocesses every file (see [IncrementalProcessingFunctionalTest]).
     */
    @ParameterizedTest
    @EnumSource(value = Shape::class, names = ["JVM"])
    fun `editing an unrelated file leaves the generated mapper untouched`(shape: Shape) {
        writeBuild(shape)
        runner(shape.compileTask).build()
        val before = mapperFile(shape)
        val contentBefore = before.readText()
        val modifiedBefore = before.lastModified()

        write(shape, "com/example/Unrelated.kt", "package com.example\nfun unrelated(): Int = 2")
        val result = runner(shape.compileTask).build()

        assertThat(result.outcome(shape)).isEqualTo(TaskOutcome.SUCCESS)
        val after = mapperFile(shape)
        assertThat(after.readText()).isEqualTo(contentBefore)
        assertThat(after.lastModified()).isEqualTo(modifiedBefore)
    }
}

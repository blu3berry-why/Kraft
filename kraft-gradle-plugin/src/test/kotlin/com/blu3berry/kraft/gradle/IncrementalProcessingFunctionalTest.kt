package com.blu3berry.kraft.gradle

import com.google.common.truth.Truth.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.File

/**
 * Roadmap #46: generated mappers must follow an edit without `clean`. Each test builds a
 * small project, edits one file, rebuilds and asserts the generated mapper changed. A stale
 * mapper that no longer compiles fails the rebuild itself.
 *
 * Same local-repo setup as [KraftGradlePluginFunctionalTest].
 */
class IncrementalProcessingFunctionalTest {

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

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir)
        .withArguments(*arguments, "--stacktrace")
        .let { if (gradleVersion.isNullOrBlank()) it else it.withGradleVersion(gradleVersion) }
        .let { if (testKitDir.isNullOrBlank()) it else it.withTestKitDir(File(testKitDir)) }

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
            rootProject.name = "kraft-incremental-test"
            """.trimIndent()
        )
        File(projectDir, "gradle.properties").writeText(
            "org.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=768m\n"
        )
    }

    /**
     * The module shapes the incremental-processing tests run on (roadmap #46). On a KMP module
     * the plugin adds KSP's metadata output dir to commonMain, and every rebuild reprocesses
     * every file; kotlin-jvm is the shape where KSP really processes only the dirty files.
     */
    enum class IncrementalModule(
        val sourceRoot: String,
        val generatedRoot: String,
        val compileTask: String,
    ) {
        KMP("src/commonMain/kotlin", "build/generated/ksp/metadata/commonMain/kotlin", "compileKotlinJvm"),
        JVM("src/main/kotlin", "build/generated/ksp/main/kotlin", "compileKotlin"),
    }

    private fun writeIncrementalBuild(module: IncrementalModule) {
        writeSettings()
        val kotlinPlugin = when (module) {
            IncrementalModule.KMP -> "org.jetbrains.kotlin.multiplatform"
            IncrementalModule.JVM -> "org.jetbrains.kotlin.jvm"
        }
        // Two targets: a single-target KMP module has no commonMain metadata compilation.
        val kotlinBlock = if (module == IncrementalModule.KMP) "kotlin { jvm(); js { nodejs() } }" else ""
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
    }

    private fun IncrementalModule.write(path: String, content: String) {
        File(projectDir, "$sourceRoot/$path")
            .apply { parentFile.mkdirs() }
            .writeText(content.trimIndent())
    }

    private fun IncrementalModule.generated(fileName: String): String =
        File(projectDir, generatedRoot)
            .walkTopDown().single { it.isFile && it.name == fileName }
            .readText()

    /** Rebuilds without `clean`; a stale mapper that no longer compiles fails here. */
    private fun IncrementalModule.rebuild() {
        runner(compileTask).build()
    }

    private fun IncrementalModule.writeMapConfig(sourceFqn: String, targetFqn: String) = write(
        "com/example/mapper/Mappers.kt",
        """
        package com.example.mapper
        import com.blu3berry.kraft.config.MapConfig

        @MapConfig(source = $sourceFqn::class, target = $targetFqn::class)
        object Mappers
        """
    )

    /**
     * The roadmap #46 shape: the `@MapConfig` object (file A) names classes declared in file B.
     * Only file B changes between builds: add a property, rename it, change a type.
     */
    @ParameterizedTest
    @EnumSource(IncrementalModule::class)
    fun `incremental build regenerates the mapper when only the mapped classes' file changes`(
        module: IncrementalModule
    ) {
        writeIncrementalBuild(module)
        module.writeMapConfig("com.example.model.UserDto", "com.example.model.User")
        fun writeModels(dtoBody: String, domainBody: String) = module.write(
            "com/example/model/Models.kt",
            """
            package com.example.model
            enum class StatusDto { ACTIVE, BLOCKED }
            enum class Status { ACTIVE, BLOCKED }
            data class UserDto($dtoBody)
            data class User($domainBody)
            """
        )
        val mapper = "UserDtoToUserMapper.kt"

        writeModels("val id: Int, val status: String", "val id: Int, val status: String")
        module.rebuild()
        assertThat(module.generated(mapper)).doesNotContain("email")

        writeModels(
            "val id: Int, val status: String, val email: String",
            "val id: Int, val status: String, val email: String"
        )
        module.rebuild()
        assertThat(module.generated(mapper)).contains("email = this.email")

        writeModels(
            "val id: Int, val status: String, val mail: String",
            "val id: Int, val status: String, val mail: String"
        )
        module.rebuild()
        assertThat(module.generated(mapper)).contains("mail = this.mail")
        assertThat(module.generated(mapper)).doesNotContain("email")

        // String -> an enum pair. A stale `status = this.status` would not compile.
        val beforeTypeChange = module.generated(mapper)
        writeModels(
            "val id: Int, val status: StatusDto, val mail: String",
            "val id: Int, val status: Status, val mail: String"
        )
        module.rebuild()
        assertThat(module.generated(mapper)).isNotEqualTo(beforeTypeChange)
    }

    /** Source, target and `@MapConfig` each in their own file; only the target's file changes. */
    @ParameterizedTest
    @EnumSource(IncrementalModule::class)
    fun `incremental build regenerates the mapper when only the target's file changes`(
        module: IncrementalModule
    ) {
        writeIncrementalBuild(module)
        module.writeMapConfig("com.example.dto.UserDto", "com.example.domain.User")
        module.write(
            "com/example/dto/UserDto.kt",
            """
            package com.example.dto
            data class UserDto(val id: Int, val name: String, val email: String)
            """
        )
        fun writeTarget(body: String) = module.write(
            "com/example/domain/User.kt",
            """
            package com.example.domain
            data class User($body)
            """
        )
        val mapper = "UserDtoToUserMapper.kt"

        writeTarget("val id: Int, val name: String, val email: String")
        module.rebuild()
        assertThat(module.generated(mapper)).contains("email = this.email")

        writeTarget("val id: Int, val name: String")
        module.rebuild()
        assertThat(module.generated(mapper)).doesNotContain("email")
    }

    /**
     * A file the `@MapConfig` does not name: the mapper unwraps a value class declared in a
     * third file. Renaming the value class's property must regenerate the mapper. Then a
     * `@KraftConverter` for the pair arrives in a new file: converters win over the unwrap,
     * so the mapper must switch to it although none of its files changed.
     */
    @ParameterizedTest
    @EnumSource(IncrementalModule::class)
    fun `incremental build regenerates the mapper when a value class it unwraps changes`(
        module: IncrementalModule
    ) {
        writeIncrementalBuild(module)
        module.writeMapConfig("com.example.domain.User", "com.example.dto.UserDto")
        module.write(
            "com/example/dto/UserDto.kt",
            """
            package com.example.dto
            data class UserDto(val id: String, val name: String)
            """
        )
        module.write(
            "com/example/domain/User.kt",
            """
            package com.example.domain
            data class User(val id: UserId, val name: String)
            """
        )
        fun writeValueClass(property: String) = module.write(
            "com/example/domain/UserId.kt",
            """
            package com.example.domain
            import kotlin.jvm.JvmInline
            @JvmInline
            value class UserId(val $property: String)
            """
        )
        val mapper = "UserToUserDtoMapper.kt"

        writeValueClass("raw")
        module.rebuild()
        assertThat(module.generated(mapper)).contains("this.id.raw")

        writeValueClass("value")
        module.rebuild()
        assertThat(module.generated(mapper)).contains("this.id.value")

        module.write(
            "com/example/convert/Converters.kt",
            """
            package com.example.convert
            import com.blu3berry.kraft.config.KraftConverter
            import com.example.domain.UserId

            @KraftConverter
            fun UserId.toText(): String = value
            """
        )
        module.rebuild()
        assertThat(module.generated(mapper)).contains("this.id.toText()")
    }

    /**
     * A file nothing references: a global `@KraftConverter` in its own file bridges a property
     * type mismatch. Renaming the converter must regenerate the mapper.
     */
    @ParameterizedTest
    @EnumSource(IncrementalModule::class)
    fun `incremental build regenerates the mapper when a converter it calls changes`(
        module: IncrementalModule
    ) {
        writeIncrementalBuild(module)
        module.writeMapConfig("com.example.dto.EventDto", "com.example.domain.Event")
        module.write(
            "com/example/dto/EventDto.kt",
            """
            package com.example.dto
            data class EventDto(val id: Int, val createdAt: Long)
            """
        )
        module.write(
            "com/example/domain/Event.kt",
            """
            package com.example.domain
            data class Event(val id: Int, val createdAt: String)
            """
        )
        fun writeConverter(name: String) = module.write(
            "com/example/convert/Converters.kt",
            """
            package com.example.convert
            import com.blu3berry.kraft.config.KraftConverter

            @KraftConverter
            fun Long.$name(): String = toString()
            """
        )
        val mapper = "EventDtoToEventMapper.kt"

        writeConverter("toCreatedAtString")
        module.rebuild()
        assertThat(module.generated(mapper)).contains("toCreatedAtString(")

        writeConverter("asTimestampText")
        module.rebuild()
        assertThat(module.generated(mapper)).contains("asTimestampText(")
    }

    /**
     * A parent mapper that calls a nested mapper is aggregating, so any new file reruns it.
     * The nested mapper's own `@MapConfig` (with a `@MapConstant`) sits in a file the parent
     * never names; the rerun must still see it, or the child is rebuilt without the constant.
     */
    @ParameterizedTest
    @EnumSource(IncrementalModule::class)
    fun `incremental build keeps a nested mapper's constant when an unrelated file is added`(
        module: IncrementalModule
    ) {
        writeIncrementalBuild(module)
        module.writeMapConfig("com.example.model.Parent", "com.example.model.ParentDto")
        // Separate files: a shared file would make KSP reprocess the child's config anyway.
        module.write(
            "com/example/model/Parents.kt",
            """
            package com.example.model
            data class Parent(val child: Child)
            data class ParentDto(val child: ChildDto)
            """
        )
        module.write(
            "com/example/model/Children.kt",
            """
            package com.example.model
            data class Child(val name: String)
            data class ChildDto(val name: String, val kind: String)
            """
        )
        module.write(
            "com/example/mapper/ChildMapper.kt",
            """
            package com.example.mapper
            import com.blu3berry.kraft.config.MapConfig
            import com.blu3berry.kraft.config.MapConstant

            @MapConfig(source = com.example.model.Child::class, target = com.example.model.ChildDto::class)
            object ChildMapper {
                @MapConstant val kind = "fixed"
            }
            """
        )
        val child = "ChildToChildDtoMapper.kt"

        module.rebuild()
        assertThat(module.generated(child)).contains("ChildMapper.kind")

        module.write(
            "com/example/other/Unrelated.kt",
            """
            package com.example.other
            class Unrelated
            """
        )
        module.rebuild()
        assertThat(module.generated(child)).contains("ChildMapper.kind")
    }
}

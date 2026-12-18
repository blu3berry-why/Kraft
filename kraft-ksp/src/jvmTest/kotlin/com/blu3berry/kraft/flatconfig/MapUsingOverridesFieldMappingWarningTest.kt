package com.blu3berry.kraft.flatconfig

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.sourcesGeneratedBySymbolProcessor
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * Roadmap #49: a `@MapUsing` on a target that also has a `@FieldMapping` rename wins in the
 * direction it applies to, so the rename is never used there. That stays the behaviour, but it is
 * now reported as KRAFT-W011 (the rule-conflict family). Suppressible on the config object.
 */
@OptIn(ExperimentalCompilerApi::class)
class MapUsingOverridesFieldMappingWarningTest {

    private fun compile(annotations: String, body: String) = TestKspRunner.compile(
        SourceFile.kotlin(
            "Models.kt",
            """
            package demo

            import com.blu3berry.kraft.config.ConverterDirection
            import com.blu3berry.kraft.config.FieldMapping
            import com.blu3berry.kraft.config.MapConfig
            import com.blu3berry.kraft.config.MapReverse
            import com.blu3berry.kraft.config.MapUsing

            data class UserDto(val first: String)
            data class User(val name: String)

            $annotations
            @MapConfig(source = UserDto::class, target = User::class)
            @FieldMapping(source = "first", target = "name")
            object UserMapper {
                $body
            }
            """
        )
    )

    private fun String.occurrences(needle: String) = windowed(needle.length).count { it == needle }

    @Test
    fun `a forward @MapUsing on a renamed target warns KRAFT-W011`() {
        val result = compile("", """@MapUsing(target = "name") fun UserDto.shout(): String = first.uppercase()""")

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages.occurrences("[KRAFT-W011]")).isEqualTo(1)
        assertThat(result.messages).contains(
            "@MapUsing on target 'name' overrides @FieldMapping(source = \"first\", target = \"name\") on 'UserMapper'"
        )
        // The converter still wins: behaviour is unchanged.
        val mapper = result.sourcesGeneratedBySymbolProcessor.single { it.name.startsWith("UserDtoToUserMapper") }
        assertThat(mapper.readText()).contains("shout()")
    }

    @Test
    fun `a reverse @MapUsing on the renamed source warns KRAFT-W011 for the reverse mapper`() {
        val result = compile(
            "@MapReverse",
            """
            @MapUsing(target = "first", direction = ConverterDirection.REVERSE)
            fun User.pickFirst(): String = name
            """
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages.occurrences("[KRAFT-W011]")).isEqualTo(1)
        assertThat(result.messages).contains("In the reverse mapper, @MapUsing on target 'first' overrides")
    }

    @Test
    fun `a @MapUsing on an unrelated target does not warn`() {
        val result = compile("", """@MapUsing(target = "other") fun UserDto.unused(): String = first""")

        assertThat(result.messages).doesNotContain("KRAFT-W011")
    }

    @Test
    fun `a rename without a @MapUsing does not warn`() {
        val result = compile("", "")

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-W011")
    }

    @Test
    fun `Suppress KRAFT-W011 on the config object silences the warning`() {
        val result = compile(
            """@Suppress("KRAFT-W011")""",
            """@MapUsing(target = "name") fun UserDto.shout(): String = first.uppercase()"""
        )

        assertThat(result.exitCode).isEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).doesNotContain("KRAFT-W011")
    }
}

package com.blu3berry.kraft.valueclass

import com.google.common.truth.Truth.assertThat
import com.blu3berry.kraft.containers.ContainerTestSupport.generatedText
import com.blu3berry.kraft.containers.ContainerTestSupport.models
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

/**
 * A nullable collection of value classes into a non-null one falls back to an empty collection,
 * like nested, enum and converter elements do (roadmap #45). Before, the wrap/unwrap case
 * reported KRAFT-E005 followed by KRAFT-E004.
 */
@OptIn(ExperimentalCompilerApi::class)
class NullableValueClassCollectionTest {

    private val tagId = "@kotlin.jvm.JvmInline value class TagId(val value: String)"

    @Test
    fun `nullable Set of value classes unwrapped into a non-null Set falls back to empty`() {
        assertThat(generatedText(models("Set<TagId>?", "Set<String>", name = "labels", extraModels = tagId)))
            .contains("labels = this.labels?.map { it.value }?.toSet() ?: emptySet()")
    }

    @Test
    fun `nullable Set wrapped into a non-null Set of value classes falls back to empty`() {
        assertThat(generatedText(models("Set<String>?", "Set<TagId>", name = "labels", extraModels = tagId)))
            .contains("labels = this.labels?.map { TagId(it) }?.toSet() ?: emptySet()")
    }

    @Test
    fun `nullable List of value classes unwrapped into a non-null List falls back to empty`() {
        assertThat(generatedText(models("List<TagId>?", "List<String>", name = "labels", extraModels = tagId)))
            .contains("labels = this.labels?.map { it.value } ?: emptyList()")
    }
}

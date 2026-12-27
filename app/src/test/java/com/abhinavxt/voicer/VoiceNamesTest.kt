package com.abhinavxt.voicer

import com.abhinavxt.voicer.tts.NeuralCatalog
import com.abhinavxt.voicer.tts.VoiceNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceNamesTest {
    @Test
    fun `every code gets its own name, whatever the order`() {
        val codes = List(130) { "code$it" }
        val names = VoiceNames.forCodes(codes)
        assertEquals(130, names.values.toSet().size)
        assertEquals(names, VoiceNames.forCodes(codes.reversed() + codes))
    }

    @Test
    fun `voices are called by place and name`() {
        assertEquals("United States Blake · phone voice", VoiceNames.label("United States", "Blake", "phone voice", null))
    }

    @Test
    fun `no neural voice is called by a number, and none share a label`() {
        for (model in NeuralCatalog.models) {
            val names = model.voices.map { it.label.substringBefore(" · ") }
            assertTrue("$names", names.none { name -> name.contains("Voice") || name.contains(Regex("\\d{3}")) })
            assertEquals(model.id, names.size, names.toSet().size)
        }
        val labels = NeuralCatalog.models.flatMap { it.voices }.map { it.label }
        assertEquals(emptyList<String>(), labels.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
    }
}

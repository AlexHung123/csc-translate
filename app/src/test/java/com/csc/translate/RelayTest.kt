package com.csc.translate

import com.csc.translate.net.AppJson
import com.csc.translate.net.RelayPicture
import com.csc.translate.net.captionFields
import com.csc.translate.net.captionFork
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RelayTest {
    private fun livePicture(source: String, target: String) = RelayPicture(
        phase = "live",
        direction = "en-zh",
        displayMode = "split",
        typeScale = "medium",
        englishPace = "medium",
        englishLetterMs = 50,
        sourceText = source,
        targetText = target,
        paused = false,
        status = "Listening",
    )

    @Test
    fun pictureFieldsMatchTheRelay() {
        val json = AppJson.encodeToString(
            RelayPicture(
                phase = "live",
                direction = "en-zh",
                displayMode = "split",
                typeScale = "medium",
                englishPace = "custom",
                englishLetterMs = 40,
                sourceText = "He said hello.",
                targetText = "他说，你好。",
                paused = false,
                status = "Listening",
            ),
        )
        val decoded = AppJson.decodeFromString<RelayPicture>(json)
        assertEquals("live", decoded.phase)
        assertEquals("split", decoded.displayMode)
        assertEquals("custom", decoded.englishPace)
        assertEquals(40, decoded.englishLetterMs)
        assertEquals("He said hello.", decoded.sourceText)
        assertEquals("他说，你好。", decoded.targetText)
        assertEquals(false, decoded.paused)
        assertEquals(false, json.contains("passcode"))
    }

    @Test
    fun captionForkKeepsOnlyTheNewSuffix() {
        assertEquals(5 to "!", captionFork("Hello", "Hello!"))
        assertEquals(6 to "there", captionFork("Hello world", "Hello there"))
    }

    @Test
    fun captionForkUsesUtf16Indexes() {
        assertEquals(2, "👍".length)
        assertEquals(4 to "y", captionFork("hi👍x", "hi👍y"))
    }

    @Test
    fun openFieldsStillSendFullText() {
        val fields = captionFields(livePicture("Hello", "Hi"), roomId = "abcdefgh", passcode = "1234567")
        assertEquals("Hello", fields["sourceText"]?.jsonPrimitive?.content)
        assertEquals("Hi", fields["targetText"]?.jsonPrimitive?.content)
        assertFalse(fields.containsKey("source"))
        assertFalse(fields.containsKey("target"))
    }

    @Test
    fun heartbeatOmitsUnchangedTextKeys() {
        val picture = livePicture("keep", "also")
        val fields = captionFields(
            picture,
            passcode = "1234567",
            lastSource = "keep",
            lastTarget = "also",
            fullText = false,
        )
        assertFalse(fields.containsKey("sourceText"))
        assertFalse(fields.containsKey("targetText"))
        assertFalse(fields.containsKey("source"))
        assertFalse(fields.containsKey("target"))
        assertEquals("Listening", fields["status"]?.jsonPrimitive?.content)
    }

    @Test
    fun updateSendsForkNotFullText() {
        val fields = captionFields(
            livePicture("Hello!", "Hi there"),
            passcode = "1234567",
            lastSource = "Hello",
            lastTarget = "Hi",
            fullText = false,
        )
        assertFalse(fields.containsKey("sourceText"))
        assertFalse(fields.containsKey("targetText"))
        val source = fields["source"] as JsonObject
        assertEquals(5, source["at"]?.jsonPrimitive?.content?.toInt())
        assertEquals("!", source["text"]?.jsonPrimitive?.content)
        val target = fields["target"] as JsonObject
        assertEquals(2, target["at"]?.jsonPrimitive?.content?.toInt())
        assertEquals(" there", target["text"]?.jsonPrimitive?.content)
    }

    @Test
    fun clearingTextSendsEmptyForkNotSourceTextKey() {
        val fields = captionFields(
            livePicture("", "Hi"),
            passcode = "1234567",
            lastSource = "Hello",
            lastTarget = "Hi",
            fullText = false,
        )
        assertFalse(fields.containsKey("sourceText"))
        val source = fields["source"] as JsonObject
        assertEquals(0, source["at"]?.jsonPrimitive?.content?.toInt())
        assertEquals("", source["text"]?.jsonPrimitive?.content)
        assertFalse(fields.containsKey("target"))
    }
}

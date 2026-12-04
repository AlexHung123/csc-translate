package com.csc.translate

import com.csc.translate.data.CLOUD_INDEX_MODEL
import com.csc.translate.data.DEFAULT_INDEX_URL
import com.csc.translate.data.DEFAULT_RELAY_URL
import com.csc.translate.data.HY_MT3_MODEL
import com.csc.translate.data.LOCAL_INDEX_MODEL
import com.csc.translate.data.LOCAL_INDEX_URL
import com.csc.translate.data.EnglishPace
import com.csc.translate.data.clampEnglishLetterMs
import com.csc.translate.data.spaceMsForLetter
import com.csc.translate.data.HearSource
import com.csc.translate.data.MeetingIds
import com.csc.translate.data.Passcodes
import com.csc.translate.data.Pipeline
import com.csc.translate.data.SHOW_PIPELINE_CHOICE
import com.csc.translate.data.TranslateModel
import com.csc.translate.data.UserSettings
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    @Test
    fun activeUrlFollowsTheSelectedPipeline() {
        val settings = UserSettings(
            pipeline = Pipeline.Simul,
            baseUrl = "http://192.168.1.241:8080/",
            tomoruUrl = "http://192.168.1.241:8090/",
        )
        assertEquals("http://192.168.1.241:8080", settings.activeUrl())
        assertEquals(
            "http://192.168.1.241:8090",
            settings.copy(pipeline = Pipeline.Tomoru).activeUrl(),
        )
        assertEquals("", settings.copy(pipeline = Pipeline.Tomoru, tomoruUrl = "  ").activeUrl())
    }

    @Test
    fun pipelineChoiceIsHiddenAndDefaultsToAsr() {
        assertEquals(false, SHOW_PIPELINE_CHOICE)
        assertEquals(Pipeline.Tomoru, UserSettings().pipeline)
    }

    @Test
    fun meetingIdIsGeneratedAndGrouped() {
        val random = Random(7)
        val first = MeetingIds.generate(random)
        val second = MeetingIds.generate(Random(8))
        assertEquals(8, first.length)
        assertEquals(true, MeetingIds.isValid(first))
        assertEquals(first.take(4) + "-" + first.drop(4), MeetingIds.format(first))
        assertEquals(first, MeetingIds.canonical(MeetingIds.format(first)))
        assertEquals(false, first == second)
        assertEquals("", UserSettings().meetingId)
    }

    @Test
    fun passcodeIsEmptyOrFourToTwelveLetters() {
        assertEquals("", Passcodes.normalize("  "))
        assertEquals("Ab12", Passcodes.normalize(" Ab12 "))
        assertEquals(null, Passcodes.normalize("abc"))
        assertEquals(null, Passcodes.normalize("has space"))
        assertEquals("", UserSettings().passcode)
    }

    @Test
    fun relayUrlDefaultsToThisComputer() {
        assertEquals(DEFAULT_RELAY_URL, UserSettings().relayUrl)
        assertEquals("http://192.168.1.58:8443", UserSettings().relayUrl)
    }

    @Test
    fun shareRelayDefaultsOn() {
        assertEquals(true, UserSettings().shareRelay)
    }

    @Test
    fun blankIndexUrlUsesTheBilibiliServer() {
        val cloud = UserSettings(indexUrl = "  ").indexTarget()
        assertEquals(DEFAULT_INDEX_URL, cloud.url)
        assertEquals(CLOUD_INDEX_MODEL, cloud.model)
        assertEquals("https://index-translate.bilibili.com", cloud.url)
        assertEquals("Index-Translate-35B-A3B", cloud.model)

        val local = UserSettings().indexTarget()
        assertEquals(LOCAL_INDEX_URL, UserSettings().indexUrl)
        assertEquals("http://192.168.1.241:8080", local.url)
        assertEquals(LOCAL_INDEX_MODEL, local.model)
        assertEquals("IndexTeam/Index-Translate-35B-A3B-preview-FP4", local.model)
    }

    @Test
    fun translateModelSwitchesTheServedName() {
        assertEquals(TranslateModel.Index, UserSettings().translateModel)
        assertEquals(TranslateModel.Index, TranslateModel.from(null))
        assertEquals(TranslateModel.HyMt3, TranslateModel.from("hy_mt3"))

        val hy = UserSettings(translateModel = TranslateModel.HyMt3).indexTarget()
        assertEquals(HY_MT3_MODEL, hy.model)
        assertEquals("Hy-MT3-30B-A3B-FP8", hy.model)
        assertEquals(LOCAL_INDEX_URL, hy.url)

        val hyBlank = UserSettings(translateModel = TranslateModel.HyMt3, indexUrl = "  ").indexTarget()
        assertEquals(LOCAL_INDEX_URL, hyBlank.url)
        assertEquals(HY_MT3_MODEL, hyBlank.model)

        val indexLocal = UserSettings(translateModel = TranslateModel.Index).indexTarget()
        assertEquals(LOCAL_INDEX_MODEL, indexLocal.model)
    }

    @Test
    fun hearSourceDefaultsToTheMicrophone() {
        assertEquals(HearSource.Mic, UserSettings().hearSource)
        assertEquals(HearSource.System, HearSource.from("system"))
        assertEquals(HearSource.Mic, HearSource.from(null))
    }

    @Test
    fun englishPaceDefaultsToMedium() {
        assertEquals(EnglishPace.Medium, UserSettings().englishPace)
        assertEquals(50L, EnglishPace.Medium.letterMs)
        assertEquals(EnglishPace.Slow, EnglishPace.from("slow"))
        assertEquals(EnglishPace.Fast, EnglishPace.from("fast"))
        assertEquals(EnglishPace.Medium, EnglishPace.from(null))
        assertEquals(EnglishPace.Custom, EnglishPace.from("custom"))
        val custom = UserSettings(englishPace = EnglishPace.Custom, englishLetterMs = 40)
        assertEquals(40L, custom.typedLetterMs)
        assertEquals(16L, custom.typedSpaceMs)
        assertEquals(10, clampEnglishLetterMs(9))
        assertEquals(200, clampEnglishLetterMs(500))
        assertEquals(16, spaceMsForLetter(40))
    }
}

package com.example

import com.example.domain.AudioTrackSelector
import com.example.model.AudioTrackKind
import com.example.model.AudioTrackOption
import com.example.model.DefaultAudioMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.stream.AudioTrackType

class AudioTrackSelectorTest {

    private fun track(
        id: String = "251_t",
        label: String = "English",
        locale: String = "en-US",
        codec: String = "opus",
        bitrate: Int = 128,
        mime: String = "audio/webm",
        itag: Int = 251,
        kind: AudioTrackKind = AudioTrackKind.UNKNOWN,
        trackId: String = "",
        trackName: String = "",
    ) = AudioTrackOption(
        id = id,
        label = label,
        localeCode = locale,
        codec = codec,
        bitrateKbps = bitrate,
        url = "https://example.com/$id",
        mimeType = mime,
        itag = itag,
        trackKind = kind,
        trackId = trackId,
        trackName = trackName,
    )

    @Test
    fun `mapTrackKind maps exact NewPipe enum and null text fallbacks`() {
        assertEquals(AudioTrackKind.ORIGINAL, AudioTrackSelector.mapTrackKind(AudioTrackType.ORIGINAL, "", ""))
        assertEquals(AudioTrackKind.DUBBED, AudioTrackSelector.mapTrackKind(AudioTrackType.DUBBED, "English", "en.3"))
        assertEquals(AudioTrackKind.DUBBED_AUTO, AudioTrackSelector.mapTrackKind(AudioTrackType.DUBBED, "English (auto-dubbed)", "en.10"))
        assertEquals(AudioTrackKind.DESCRIPTIVE, AudioTrackSelector.mapTrackKind(AudioTrackType.DESCRIPTIVE, "", ""))
        assertEquals(AudioTrackKind.UNKNOWN, AudioTrackSelector.mapTrackKind(AudioTrackType.SECONDARY, "Director commentary", "en.9"))
        assertEquals(AudioTrackKind.ORIGINAL, AudioTrackSelector.mapTrackKind(AudioTrackType.SECONDARY, "Original audio", "ja.4"))
        assertEquals(AudioTrackKind.ORIGINAL, AudioTrackSelector.mapTrackKind(null, "Japanese original", ""))
        assertEquals(AudioTrackKind.DUBBED_AUTO, AudioTrackSelector.mapTrackKind(null, "English auto-dubbed", ""))
        assertEquals(AudioTrackKind.DUBBED, AudioTrackSelector.mapTrackKind(null, "Spanish dubbed", ""))
        assertEquals(AudioTrackKind.DESCRIPTIVE, AudioTrackSelector.mapTrackKind(null, "English descriptive", ""))
        assertEquals(AudioTrackKind.UNKNOWN, AudioTrackSelector.mapTrackKind(null, "English", "en"))
    }

    @Test
    fun `ORIGINAL_AUDIO prefers explicit ORIGINAL over higher-bitrate device-locale dubbed tracks`() {
        val originalJa = track(
            id = "ja_orig",
            label = "Japanese original",
            locale = "ja",
            bitrate = 128,
            kind = AudioTrackKind.ORIGINAL,
            trackId = "ja.4",
            trackName = "Japanese original",
        )
        val dubbedEn = track(
            id = "en_dub",
            label = "English",
            locale = "en-US",
            bitrate = 192,
            kind = AudioTrackKind.DUBBED,
            trackId = "en.3",
            trackName = "English dubbed",
        )
        val autoDubEn = track(
            id = "en_auto",
            label = "English",
            locale = "en-US",
            bitrate = 160,
            kind = AudioTrackKind.DUBBED_AUTO,
            trackId = "en.10",
            trackName = "English auto-dubbed",
        )

        val picked = AudioTrackSelector.selectDefaultTrack(
            tracks = listOf(dubbedEn, autoDubEn, originalJa),
            mode = DefaultAudioMode.ORIGINAL_AUDIO,
            deviceLanguageTag = "en-US",
        )
        assertEquals("ja_orig", picked?.id)
    }

    @Test
    fun `ORIGINAL_AUDIO falls back to original name hint while excluding dubbed or descriptive`() {
        val fakeDubWithOriginalWord = track(
            id = "dub_word",
            label = "English dubbed from original",
            locale = "en",
            bitrate = 256,
            kind = AudioTrackKind.DUBBED,
            trackName = "English dubbed from original",
        )
        val descriptive = track(
            id = "desc",
            label = "Original descriptive",
            locale = "ko",
            bitrate = 256,
            kind = AudioTrackKind.DESCRIPTIVE,
            trackName = "Original descriptive",
        )
        val untaggedOrigHint = track(
            id = "hint_orig",
            label = "Korean (original)",
            locale = "ko",
            bitrate = 128,
            kind = AudioTrackKind.UNKNOWN,
            trackName = "Korean (original)",
        )

        val picked = AudioTrackSelector.selectDefaultTrack(
            tracks = listOf(fakeDubWithOriginalWord, descriptive, untaggedOrigHint),
            mode = DefaultAudioMode.ORIGINAL_AUDIO,
            deviceLanguageTag = "en-US",
        )
        assertEquals("hint_orig", picked?.id)
    }

    @Test
    fun `ORIGINAL_AUDIO picks highest quality untagged track without matching device locale`() {
        val enLow = track(id = "en_low", label = "English", locale = "en-US", bitrate = 96, kind = AudioTrackKind.UNKNOWN)
        val frHigh = track(id = "fr_high", label = "French", locale = "fr-FR", bitrate = 160, kind = AudioTrackKind.UNKNOWN)

        val picked = AudioTrackSelector.selectDefaultTrack(
            tracks = listOf(enLow, frHigh),
            mode = DefaultAudioMode.ORIGINAL_AUDIO,
            deviceLanguageTag = "en-US",
        )
        assertEquals("fr_high", picked?.id)
    }

    @Test
    fun `ORIGINAL_AUDIO uses last resort when only dubbed tracks exist`() {
        val esDub = track(id = "es_dub", locale = "es", bitrate = 96, kind = AudioTrackKind.DUBBED)
        val frDub = track(id = "fr_dub", locale = "fr", bitrate = 160, kind = AudioTrackKind.DUBBED)

        val picked = AudioTrackSelector.selectDefaultTrack(
            tracks = listOf(esDub, frDub),
            mode = DefaultAudioMode.ORIGINAL_AUDIO,
            deviceLanguageTag = "en-US",
        )
        assertEquals("fr_dub", picked?.id)
    }

    @Test
    fun `DEVICE_LANGUAGE prefers human DUBBED then DUBBED_AUTO then ORIGINAL`() {
        val origJa = track(id = "ja_orig", locale = "ja", bitrate = 160, kind = AudioTrackKind.ORIGINAL)
        val enAuto = track(id = "en_auto", locale = "en-US", bitrate = 160, kind = AudioTrackKind.DUBBED_AUTO)
        val enHuman = track(id = "en_human", locale = "en-US", bitrate = 128, kind = AudioTrackKind.DUBBED)

        // All 3 present -> human DUBBED
        assertEquals(
            "en_human",
            AudioTrackSelector.selectDefaultTrack(
                listOf(origJa, enAuto, enHuman),
                DefaultAudioMode.DEVICE_LANGUAGE,
                "en-US",
            )?.id,
        )

        // Only auto-dub + original -> DUBBED_AUTO
        assertEquals(
            "en_auto",
            AudioTrackSelector.selectDefaultTrack(
                listOf(origJa, enAuto),
                DefaultAudioMode.DEVICE_LANGUAGE,
                "en-US",
            )?.id,
        )

        // Non-matching device locale -> fallback to ORIGINAL
        assertEquals(
            "ja_orig",
            AudioTrackSelector.selectDefaultTrack(
                listOf(origJa, enAuto, enHuman),
                DefaultAudioMode.DEVICE_LANGUAGE,
                "de-DE",
            )?.id,
        )
    }

    @Test
    fun `requireAacOrMp4 selects AAC original for MP4 muxing`() {
        val origOpus = track(id = "ja_opus", locale = "ja", codec = "opus", mime = "audio/webm", bitrate = 160, itag = 251, kind = AudioTrackKind.ORIGINAL)
        val origAac = track(id = "ja_aac", locale = "ja", codec = "mp4a.40.2", mime = "audio/mp4", bitrate = 128, itag = 140, kind = AudioTrackKind.ORIGINAL)
        val enDubAac = track(id = "en_aac", locale = "en", codec = "mp4a.40.2", mime = "audio/mp4", bitrate = 192, itag = 140, kind = AudioTrackKind.DUBBED)

        val picked = AudioTrackSelector.selectDefaultTrack(
            tracks = listOf(origOpus, origAac, enDubAac),
            mode = DefaultAudioMode.ORIGINAL_AUDIO,
            deviceLanguageTag = "en-US",
            requireAacOrMp4 = true,
        )
        assertEquals("ja_aac", picked?.id)
    }

    @Test
    fun `deduplicateTracks keeps best bitrate per track identity and puts Original first`() {
        val origLow = track(id = "o1", label = "Japanese", locale = "ja", bitrate = 64, kind = AudioTrackKind.ORIGINAL, trackId = "ja.4")
        val origHigh = track(id = "o2", label = "Japanese", locale = "ja", bitrate = 160, kind = AudioTrackKind.ORIGINAL, trackId = "ja.4")
        val dubLow = track(id = "d1", label = "English", locale = "en", bitrate = 96, kind = AudioTrackKind.DUBBED, trackId = "en.3")
        val dubHigh = track(id = "d2", label = "English", locale = "en", bitrate = 128, kind = AudioTrackKind.DUBBED, trackId = "en.3")
        val desc = track(id = "ds", label = "English Desc", locale = "en", bitrate = 128, kind = AudioTrackKind.DESCRIPTIVE, trackId = "en.5")

        val dedup = AudioTrackSelector.deduplicateTracks(listOf(desc, dubLow, origLow, dubHigh, origHigh))
        assertEquals(3, dedup.size)
        assertEquals("o2", dedup[0].id)
        assertEquals("d2", dedup[1].id)
        assertEquals("ds", dedup[2].id)
    }

    @Test
    fun `cache discriminator isolates same-itag multi-language tracks and falls back to default`() {
        val orig = AudioTrackSelector.sanitizeCacheDiscriminator("ja.4", "ja", AudioTrackKind.ORIGINAL)
        val dub = AudioTrackSelector.sanitizeCacheDiscriminator("en.3", "en-US", AudioTrackKind.DUBBED)
        val untagged = AudioTrackSelector.sanitizeCacheDiscriminator("", "", AudioTrackKind.UNKNOWN)

        assertNotEquals(orig, dub)
        assertEquals("ja_4_original", orig)
        assertEquals("en_3_dubbed", dub)
        assertEquals("default", untagged)
        assertNotNull(AudioTrackSelector.selectDefaultTrack(listOf(track())))
        assertNull(AudioTrackSelector.selectDefaultTrack(emptyList()))
    }
}

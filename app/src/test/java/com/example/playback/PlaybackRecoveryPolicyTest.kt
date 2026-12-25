package com.example.playback

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRecoveryPolicyTest {

    @Test
    fun effectiveBackgroundPlayFallsBackToGlobalPrefWhenNoOverride() {
        val globalOff = PlaybackUiState(isBackgroundAudioMode = false, videoBackgroundPlayOverride = null)
        val globalOn = PlaybackUiState(isBackgroundAudioMode = true, videoBackgroundPlayOverride = null)

        assertFalse(globalOff.isBackgroundPlayEffective)
        assertTrue(globalOn.isBackgroundPlayEffective)
    }

    @Test
    fun effectiveBackgroundPlayRespectsPerVideoOverrideStrictlyEvenForAudioOnly() {
        val audioOnlyGlobalOnOverrideOff = PlaybackUiState(
            isAudioOnly = true,
            isBackgroundAudioMode = true,
            videoBackgroundPlayOverride = false,
        )
        val audioOnlyGlobalOffOverrideOn = PlaybackUiState(
            isAudioOnly = true,
            isBackgroundAudioMode = false,
            videoBackgroundPlayOverride = true,
        )
        val audioOnlyGlobalOffNoOverride = PlaybackUiState(
            isAudioOnly = true,
            isBackgroundAudioMode = false,
            videoBackgroundPlayOverride = null,
        )

        assertFalse(audioOnlyGlobalOnOverrideOff.isBackgroundPlayEffective)
        assertTrue(audioOnlyGlobalOffOverrideOn.isBackgroundPlayEffective)
        assertFalse(audioOnlyGlobalOffNoOverride.isBackgroundPlayEffective)
    }

    @Test
    fun expiredOrRangeErrorsSkipDeadCachedUrlRetry() {
        assertTrue(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 403))
        assertTrue(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 410))
        assertTrue(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 416))
        assertTrue(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 404))
        assertTrue(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, null))

        assertFalse(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 503))
        assertFalse(PlaybackController.isExpiredOrRangeError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, null))
    }

    @Test
    fun cacheOrRangeErrorsAreDetected() {
        assertTrue(PlaybackController.isCacheOrRangeError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 416, null))
        assertTrue(
            PlaybackController.isCacheOrRangeError(
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                null,
                null,
            ),
        )
        assertTrue(
            PlaybackController.isCacheOrRangeError(
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                null,
                "SimpleCache read error",
            ),
        )
        assertFalse(
            PlaybackController.isCacheOrRangeError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                null,
                "timeout",
            ),
        )
    }

    @Test
    fun transientNetworkErrorsTriggerShortBackoff() {
        assertTrue(
            PlaybackController.isTransientNetworkError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                null,
            ),
        )
        assertTrue(
            PlaybackController.isTransientNetworkError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                null,
            ),
        )
        assertTrue(
            PlaybackController.isTransientNetworkError(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                502,
            ),
        )
        assertFalse(
            PlaybackController.isTransientNetworkError(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                403,
            ),
        )

        assertEquals(350L, PlaybackController.transientBackoffMs(0))
        assertEquals(750L, PlaybackController.transientBackoffMs(1))
        assertEquals(800L, PlaybackController.transientBackoffMs(2))
    }
}

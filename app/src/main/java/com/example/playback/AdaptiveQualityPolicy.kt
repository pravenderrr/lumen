package com.example.playback

import com.example.model.QualityBadgeFormatter
import com.example.model.StreamOption

/**
 * Pure Kotlin adaptive quality selection policy for progressive MergingMediaSource streams.
 *
 * Uses the Balanced profile:
 * - EMA-smoothed bandwidth estimates to avoid reacting to single-packet spikes.
 * - 1.30x headroom required before stepping UP to a higher tier.
 * - < 0.90x bandwidth ratio triggers stepping DOWN (faster when severely starved).
 * - 12s routine cooldown between switches, or 3s cooldown when repeated rebuffering occurs.
 * - NEVER overrides manual quality selection (`isAutoMode == false`).
 */
class AdaptiveQualityPolicy(
    private val upgradeHeadroomFactor: Double = DEFAULT_UPGRADE_HEADROOM,
    private val downgradeThresholdFactor: Double = DEFAULT_DOWNGRADE_THRESHOLD,
    private val severeDowngradeFactor: Double = DEFAULT_SEVERE_DOWNGRADE_THRESHOLD,
    private val routineCooldownMs: Long = DEFAULT_ROUTINE_COOLDOWN_MS,
    private val rebufferCooldownMs: Long = DEFAULT_REBUFFER_COOLDOWN_MS,
    private val emaAlpha: Double = DEFAULT_EMA_ALPHA,
    private val minSamplesBeforeUpgrade: Int = DEFAULT_MIN_SAMPLES_BEFORE_UPGRADE,
    private val rebufferDowngradeThreshold: Int = DEFAULT_REBUFFER_DOWNGRADE_THRESHOLD,
) {
    /** Updates the exponential moving average bandwidth estimate (in bps). */
    fun updateEma(previousBps: Long, sampleBps: Long): Long {
        if (sampleBps <= 0L) return previousBps
        if (previousBps <= 0L) return sampleBps
        return (emaAlpha * sampleBps + (1.0 - emaAlpha) * previousBps).toLong().coerceAtLeast(1L)
    }

    /**
     * Evaluates whether Auto quality should switch to a different [StreamOption].
     * Returns `null` if no switch should occur (or whenever [isAutoMode] is false).
     */
    fun selectTargetOption(
        isAutoMode: Boolean,
        options: List<StreamOption>,
        currentOption: StreamOption?,
        estimatedBps: Long,
        maxCapHeight: Int,
        prefer60fps: Boolean,
        preferredCodec: String,
        elapsedSinceLastSwitchMs: Long,
        sampleCount: Int,
        recentRebufferCount: Int,
    ): StreamOption? {
        if (!isAutoMode || options.isEmpty()) return null

        val validPool = options.filter { it.effectiveTierHeight > 0 }
        if (validPool.isEmpty()) return null

        val effectiveCap = if (maxCapHeight > 0) maxCapHeight else Int.MAX_VALUE
        val cappedPool = validPool.filter { it.effectiveTierHeight <= effectiveCap }
            .ifEmpty { listOfNotNull(validPool.minByOrNull { it.effectiveTierHeight }) }

        // Pick one representative StreamOption per distinct resolution tier, ascending by height.
        val tiersAscending = cappedPool
            .groupBy { it.effectiveTierHeight }
            .mapNotNull { (_, group) ->
                val codecFiltered = if (preferredCodec != "Auto") {
                    group.filter { matchesCodecPreference(it.codec, preferredCodec) }.ifEmpty { group }
                } else {
                    group
                }
                val fpsComparator = if (prefer60fps) {
                    compareBy<StreamOption>({ it.fps }, { it.bitrateKbps })
                } else {
                    compareBy<StreamOption>({ if (it.fps <= 30) 1 else 0 }, { it.bitrateKbps })
                }
                codecFiltered.maxWithOrNull(fpsComparator)
            }
            .sortedBy { it.effectiveTierHeight }

        if (tiersAscending.isEmpty()) return null

        if (currentOption == null) {
            if (estimatedBps <= 0L) {
                return tiersAscending.lastOrNull()
            }
            val affordable = tiersAscending.lastOrNull { opt ->
                val needed = (optionBitrateBps(opt) * upgradeHeadroomFactor).toLong()
                needed <= 0L || estimatedBps >= needed
            }
            return affordable ?: tiersAscending.first()
        }

        val currentHeight = currentOption.effectiveTierHeight
        val currentBitrateBps = optionBitrateBps(currentOption)

        // 1. Accelerated step-down on repeated rebuffering (overrides routine 12s cooldown).
        if (recentRebufferCount >= rebufferDowngradeThreshold && elapsedSinceLastSwitchMs >= rebufferCooldownMs) {
            val lower = tiersAscending.lastOrNull { it.effectiveTierHeight < currentHeight }
            return lower?.takeIf { it.itag != currentOption.itag }
        }

        if (estimatedBps <= 0L) return null

        // 2. Downgrade promptly when throughput drops below 0.90x current bitrate.
        if (currentBitrateBps > 0L && estimatedBps < (currentBitrateBps * downgradeThresholdFactor).toLong()) {
            val isSeverelyStarved = estimatedBps < (currentBitrateBps * severeDowngradeFactor).toLong()
            val requiredCooldown = if (isSeverelyStarved) rebufferCooldownMs else routineCooldownMs
            if (elapsedSinceLastSwitchMs >= requiredCooldown) {
                val target = tiersAscending
                    .filter { it.effectiveTierHeight < currentHeight }
                    .lastOrNull { optionBitrateBps(it) <= estimatedBps }
                    ?: tiersAscending.firstOrNull { it.effectiveTierHeight < currentHeight }
                return target?.takeIf { it.itag != currentOption.itag }
            }
            return null
        }

        // 3. Step up only with sustained samples, 1.30x headroom, and 12s cooldown.
        if (sampleCount >= minSamplesBeforeUpgrade && elapsedSinceLastSwitchMs >= routineCooldownMs) {
            val bestUpgrade = tiersAscending
                .filter { it.effectiveTierHeight > currentHeight }
                .lastOrNull { opt ->
                    val bitrateBps = optionBitrateBps(opt)
                    bitrateBps > 0L && estimatedBps >= (bitrateBps * upgradeHeadroomFactor).toLong()
                }
            return bestUpgrade?.takeIf { it.itag != currentOption.itag }
        }

        return null
    }

    private fun optionBitrateBps(option: StreamOption): Long =
        option.bitrateKbps.coerceAtLeast(0).toLong() * 1_000L

    private fun matchesCodecPreference(codec: String, pref: String): Boolean {
        val norm = QualityBadgeFormatter.normalizeCodec(codec)
        return when (pref) {
            "H.264 (AVC)" -> norm == "AVC"
            "VP9" -> norm == "VP9"
            "AV1" -> norm == "AV1"
            else -> true
        }
    }

    companion object {
        const val DEFAULT_UPGRADE_HEADROOM: Double = 1.30
        const val DEFAULT_DOWNGRADE_THRESHOLD: Double = 0.90
        const val DEFAULT_SEVERE_DOWNGRADE_THRESHOLD: Double = 0.60
        const val DEFAULT_ROUTINE_COOLDOWN_MS: Long = 12_000L
        const val DEFAULT_REBUFFER_COOLDOWN_MS: Long = 3_000L
        const val DEFAULT_EMA_ALPHA: Double = 0.30
        const val DEFAULT_MIN_SAMPLES_BEFORE_UPGRADE: Int = 2
        const val DEFAULT_REBUFFER_DOWNGRADE_THRESHOLD: Int = 2
        const val REBUFFER_WINDOW_MS: Long = 30_000L
    }
}

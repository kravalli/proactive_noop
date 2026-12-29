package com.noop.ui

import com.noop.analytics.Sport
import com.noop.ble.WhoopBleClient.LiveReading
import com.noop.data.HrSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the durable non-GPS active-workout codec (#529): the persist -> rehydrate round-trip that lets a
 * manually-started, non-GPS session survive the OS killing the process mid-session so it can still be
 * ended and saved. Pure (Context-free), so it mirrors the macOS ActiveWorkoutPersistenceTests case for
 * case without standing up SharedPreferences. Bound-checks the untrusted persisted values too.
 */
class ActiveWorkoutPersistenceTest {
    private val strength = AppViewModel.ActiveWorkout(
        startMs = 10_500L,
        sport = Sport(exerciseType = 0, name = "Strength", isDistanceSport = false),
        gpsEnabled = false,
        strengthDraftId = "draft",
    )

    @Test fun cachedStateCannotFillADropoutAndEqualPacketsReconnectTheTrace() {
        val first = LiveReading(120, 10_650L)
        val second = first.copy(receivedMs = 11_650L)
        val reconnect = first.copy(receivedMs = 25_100L)
        assertNull(strength.sampleSecond(null, 12_000L))
        assertNull(strength.sampleSecond(second, 21_650L))
        assertNull(strength.sampleSecond(first.copy(receivedMs = 10_499L), 10_650L))
        val packets = listOf(first, second, reconnect)
        val samples = packets.map { sample(strength.sampleSecond(it, it.receivedMs + 400)!!, it.bpm) }
        assertEquals(listOf(10L, 11L, 25L), samples.map { it.ts })
        assertEquals(listOf("0", "0", "1"), strengthHrTrace(samples, 10_500L..26_000L, emptyList()).segments)
    }

    @Test fun arrivalGateExcludesPausesAndOutOfOrderPacketsAndKeepsOtherSportsSeparate() {
        val reading = LiveReading(110, 12_500L)
        assertNull(strength.copy(pausedAtMs = 12_000L).sampleSecond(reading, 12_600L))
        val resumed = strength.copy(completedPauses = listOf(12_000L..13_400L))
        assertNull(resumed.sampleSecond(reading, 13_500L))
        assertEquals(13L, resumed.sampleSecond(reading.copy(receivedMs = 13_400L), 13_500L))
        assertNull(resumed.copy(samples = listOf(sample(15L, 110)))
            .sampleSecond(reading.copy(receivedMs = 14_500L), 15_500L))
        val other = strength.copy(strengthDraftId = null)
        assertNull(other.sampleSecond(reading, 12_600L))
        assertEquals(12L, other.sampleSecond(null, 12_600L))
    }

    @Test fun recordedPausePositionsSurviveRestart() {
        val original = snapshot().copy(
            strengthDraftId = "strength-42",
            completedPauses = listOf(1_700_000_001_000L..1_700_000_005_000L),
        )
        assertEquals(original, ActiveWorkoutPersistence.decode(ActiveWorkoutPersistence.encode(original)))
    }

    @Test fun chartKeepsOnlySessionReadingsAndBreaksAtGapsAndPauses() {
        val samples = listOf(9L, 10L, 11L, 12L, 20L, 21L, 22L).map { sample(it, 120) }
        val trace = strengthHrTrace(samples, 10_500L..21_500L, listOf(11_100L..11_900L))
        assertEquals(listOf(10_500L, 11_000L, 12_000L, 20_000L, 21_000L), trace.times)
        assertEquals(listOf("0", "0", "1", "2", "2"), trace.segments)
        assertEquals(emptyList<Double>(), strengthHrTrace(emptyList(), 0L..1000L, emptyList()).values)
    }

    @Test fun chartUsesElapsedTimeForSingleReadingAndLongSession() {
        val session = 0L..14_400_000L
        val single = strengthHrTrace(listOf(sample(3600, 100)), session, emptyList())
        assertEquals(listOf(0.25f), xFractions(1, single.times, session))
        assertEquals(listOf(0f), xFractions(1, null))
        assertEquals(emptyList<androidx.compose.ui.geometry.Offset>(), pointsFor(single.values, 100f, 50f, 0f, 0f))
        val trace = strengthHrTrace(List(14400) { sample(it.toLong(), 125) }, session, emptyList())
        assertEquals(14400, trace.values.size)
        assertEquals("0", trace.segments.last())
    }

    @Test fun chartClampsResumeSecondAndExcludesPausedReadings() {
        val trace = strengthHrTrace(
            listOf(sample(10, 100), sample(11, 150), sample(12, 125), sample(13, 130)),
            10_000L..14_000L,
            listOf(10_500L..12_700L),
        )
        assertEquals(listOf(10_000L, 12_700L, 13_000L), trace.times)
        assertEquals(listOf("0", "1", "1"), trace.segments)
    }

    // The on-disk framing delimiters (ASCII unit / record separators), so the hand-rolled raw strings
    // below build the exact bytes the encoder writes.
    private val fs = "\u001F"
    private val rs = "\u001E"

    private fun sample(ts: Long, bpm: Int) = HrSample(deviceId = "my-whoop", ts = ts, bpm = bpm)

    private fun snapshot(
        startMs: Long = 1_700_000_000_000L,
        sportName: String = "Tennis",
        deviceId: String = "my-whoop",
        samples: List<HrSample> = listOf(sample(1_700_000_001L, 120), sample(1_700_000_061L, 145)),
        avgHr: Int = 133,
        peakHr: Int = 145,
        liveStrain: Double = 8.4,
        pausedAtMs: Long? = null,
        pausedDurationMs: Long = 0L,
    ) = ActiveWorkoutPersistence.Snapshot(
        startMs, sportName, deviceId, samples, avgHr, peakHr, liveStrain, pausedAtMs, pausedDurationMs,
    )

    /** A valid 7-field header for [startMs]/[deviceId] with zeroed stats and no samples. */
    private fun header(startMs: String = "1700000000000", deviceId: String = "my-whoop") =
        "v1$fs$startMs${fs}0${fs}0${fs}0.0${fs}Run$fs$deviceId"

    // MARK: - round-trip

    @Test
    fun strengthDraftIdentitySurvivesRestart() {
        val original = snapshot().copy(strengthDraftId = "strength-42")
        val restored = ActiveWorkoutPersistence.decode(ActiveWorkoutPersistence.encode(original))
        assertEquals(original, restored)
    }

    @Test
    fun encodeDecode_roundTripsEveryField() {
        val original = snapshot(pausedAtMs = 1_700_000_120_000L, pausedDurationMs = 45_000L)
        val decoded = ActiveWorkoutPersistence.decode(ActiveWorkoutPersistence.encode(original))
        assertNotNull(decoded)
        decoded!!
        assertEquals(original.startMs, decoded.startMs)
        assertEquals(original.sportName, decoded.sportName)
        assertEquals(original.deviceId, decoded.deviceId)
        assertEquals(original.avgHr, decoded.avgHr)
        assertEquals(original.peakHr, decoded.peakHr)
        assertEquals(original.liveStrain, decoded.liveStrain, 1e-9)
        assertEquals(original.samples, decoded.samples)
        assertEquals(original.pausedAtMs, decoded.pausedAtMs)
        assertEquals(original.pausedDurationMs, decoded.pausedDurationMs)
    }

    @Test
    fun roundTrip_withNoSamples() {
        // A session that started but hasn't captured a sample yet (strap not streaming) must still
        // persist + rehydrate — otherwise an OS kill right after Start loses the start time.
        val decoded = ActiveWorkoutPersistence.decode(
            ActiveWorkoutPersistence.encode(snapshot(samples = emptyList(), avgHr = 0, peakHr = 0, liveStrain = 0.0)),
        )
        assertNotNull(decoded)
        assertTrue(decoded!!.samples.isEmpty())
        assertEquals(1_700_000_000_000L, decoded.startMs)
        assertEquals("Tennis", decoded.sportName)
    }

    @Test
    fun roundTrip_sportNameWithSpacesPreserved() {
        // "Traditional Strength Training" etc. carry spaces — they must survive intact (the framing uses
        // control-char delimiters, not whitespace).
        val decoded = ActiveWorkoutPersistence.decode(
            ActiveWorkoutPersistence.encode(snapshot(sportName = "Traditional Strength Training")),
        )
        assertEquals("Traditional Strength Training", decoded!!.sportName)
    }

    @Test
    fun encode_stripsDelimitersFromSportName() {
        // A sport name that somehow carried a framing delimiter must not corrupt the record — it's
        // sanitized to a space on the way out and the round-trip stays valid.
        val decoded = ActiveWorkoutPersistence.decode(
            ActiveWorkoutPersistence.encode(snapshot(sportName = "Ten${fs}nis$rs")),
        )
        assertNotNull(decoded)
        // No delimiter leaks back into the decoded name.
        assertTrue(!decoded!!.sportName.contains(fs) && !decoded.sportName.contains(rs))
    }

    // MARK: - honest failure (no revived bogus card)

    @Test
    fun decode_nullOrBlank_isNull() {
        assertNull(ActiveWorkoutPersistence.decode(null))
        assertNull(ActiveWorkoutPersistence.decode(""))
        assertNull(ActiveWorkoutPersistence.decode("   "))
    }

    @Test
    fun decode_garbageOrWrongVersion_isNull() {
        assertNull(ActiveWorkoutPersistence.decode("not-our-format"))
        // Wrong version tag.
        assertNull(ActiveWorkoutPersistence.decode(header().replaceFirst("v1", "v2")))
        // Too few header fields.
        assertNull(ActiveWorkoutPersistence.decode("v1${fs}1700000000000${fs}0"))
        // Non-numeric start.
        assertNull(ActiveWorkoutPersistence.decode(header(startMs = "nope")))
        // Blank device id.
        assertNull(ActiveWorkoutPersistence.decode(header(deviceId = "")))
        // Non-positive start.
        assertNull(ActiveWorkoutPersistence.decode(header(startMs = "0")))
    }

    // MARK: - bound-checked untrusted samples

    @Test
    fun decode_dropsOutOfRangeSamples() {
        // A valid header, then hand-rolled sample lines: one good, one bpm=0 (rejected), one bpm=400
        // (rejected), one ts<=0 (rejected), one torn (rejected) — only the good one survives.
        val raw = header() +
            "${rs}1700000001,150" +   // good
            "${rs}1700000002,0" +     // bpm 0 — rejected
            "${rs}1700000003,400" +   // bpm out of range — rejected
            "${rs}0,120" +            // ts <= 0 — rejected
            "${rs}1700000004"         // torn (no bpm) — rejected
        val decoded = ActiveWorkoutPersistence.decode(raw)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.samples.size)
        assertEquals(150, decoded.samples[0].bpm)
        assertEquals(1_700_000_001L, decoded.samples[0].ts)
    }

    @Test
    fun decode_clampsNegativeDerivedStats() {
        // A corrupt write that put negative stats / a non-finite strain in must clamp, not propagate.
        val raw = "v1${fs}1700000000000${fs}-5${fs}-9${fs}NaN${fs}Run${fs}my-whoop"
        val decoded = ActiveWorkoutPersistence.decode(raw)
        assertNotNull(decoded)
        assertEquals(0, decoded!!.avgHr)
        assertEquals(0, decoded.peakHr)
        assertEquals(0.0, decoded.liveStrain, 1e-9)
    }
}

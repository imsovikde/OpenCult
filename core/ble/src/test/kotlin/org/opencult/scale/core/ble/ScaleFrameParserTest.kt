package org.opencult.scale.core.ble

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry

class ScaleFrameParserTest {

    private val defaultUser = UserAnthropometry(
        sex = BiologicalSex.MALE,
        ageYears = 31,
        heightCm = 176.0,
    )

    @Test
    fun parses_onebyone_live_and_socks_zero_impedance_frames() {
        val live = "CF 50 0F B0 27 10 13 51 00 00 55".hexToByteArray()
        val parsedLive = ScaleFrameParser.parse(live, ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame

        assertThat(parsedLive.checksumValid).isTrue()
        assertThat(parsedLive.weightKg).isWithin(0.01).of(101.60)
        assertThat(parsedLive.singleFreq50KhzOhm).isWithin(0.1).of(392.0)
        assertThat(parsedLive.isHistory).isFalse()
        assertThat(parsedLive.coalescedDuplicateDropped).isFalse()

        val socks = "CF 00 00 3C 28 00 00 00 01 00 DA".hexToByteArray()
        val parsedSocks = ScaleFrameParser.parse(socks, ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(parsedSocks.checksumValid).isTrue()
        assertThat(parsedSocks.weightKg).isWithin(0.01).of(103.00)
        assertThat(parsedSocks.singleFreq50KhzOhm).isNull()
    }

    @Test
    fun parses_cs_bf01_occult_body_phase_hr_and_le_impedance_and_ignores_noise() {
        // Occult CS-BF01 frame: 75.0 kg, byte 1 = 0x3C (60 bpm), bytes 5..6 LE = 0x01F4 (500 ohm), status 0x00
        val bf01Body = "CF 3C C0 4C 1D F4 01 00 00 00 97".hexToByteArray()
        val parsed = ScaleFrameParser.parse(bf01Body, ScaleTier.CULT_BF01_4E, deviceName = "CS-BF01")
            as ParsedScaleFrame.WeightFrame

        assertThat(parsed.checksumValid).isTrue()
        assertThat(parsed.weightKg).isWithin(0.01).of(75.00)
        assertThat(parsed.heartRateBpm).isEqualTo(60)
        assertThat(parsed.singleFreq50KhzOhm).isWithin(0.1).of(500.0)
        assertThat(parsed.isBf01Locked).isTrue()

        // Occult noise frame on CS-BF01 with out-of-range random [5..7]: suppressed cleanly
        val noisy = byteArrayOf(
            0xCF.toByte(), 0x42, 0x10, 0x4C, 0x1D,
            0xFF.toByte(), 0x80.toByte(), 0x01, 0x00, 0x00, 0x00,
        ).also { arr ->
            var x = 0
            for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
            arr[10] = x.toByte()
        }
        val parsedNoisy = ScaleFrameParser.parse(noisy, ScaleTier.CULT_BF01_4E, deviceName = "CS-BF01")
            as ParsedScaleFrame.WeightFrame
        assertThat(parsedNoisy.checksumValid).isTrue()
        assertThat(parsedNoisy.heartRateBpm).isEqualTo(66)
        assertThat(parsedNoisy.singleFreq50KhzOhm).isNull()
    }

    @Test
    fun build_mode_setup_computes_xor_dynamically_across_kg_lb_and_st() {
        val kg = CultBleConstants.buildModeSetupCommand(CultBleConstants.UNIT_KG)
        val lb = CultBleConstants.buildModeSetupCommand(CultBleConstants.UNIT_LB)
        val st = CultBleConstants.buildModeSetupCommand(CultBleConstants.UNIT_ST)

        fun xor0To9(b: ByteArray): Byte {
            var acc = 0
            for (i in 0 until 10) acc = acc xor (b[i].toInt() and 0xFF)
            return acc.toByte()
        }
        assertThat(kg[10]).isEqualTo(xor0To9(kg))
        assertThat(lb[10]).isEqualTo(xor0To9(lb))
        assertThat(st[10]).isEqualTo(xor0To9(st))
        assertThat(kg[10]).isNotEqualTo(lb[10])
    }

    @Test
    fun rejects_20_byte_coalesced_duplicate_live_frames_as_history_inv21() {
        val coalesced1 = "CF 32 0F B0 27 FD F7 0D 00 00 62 CF 32 0F B0 27 FD F7 0D 00".hexToByteArray()
        val parsed1 = ScaleFrameParser.parse(coalesced1, ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(parsed1.checksumValid).isTrue()
        assertThat(parsed1.isHistory).isFalse()
        assertThat(parsed1.coalescedDuplicateDropped).isTrue()
        assertThat(parsed1.weightKg).isWithin(0.01).of(101.60)

        val coalesced2 = "CF 76 0C 1E 28 DF D6 07 01 00 8C CF 76 0C 1E 28 DF D6 07 01".hexToByteArray()
        val parsed2 = ScaleFrameParser.parse(coalesced2, ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(parsed2.isHistory).isFalse()
        assertThat(parsed2.coalescedDuplicateDropped).isTrue()
        assertThat(parsed2.weightKg).isWithin(0.01).of(102.70)
        assertThat(parsed2.singleFreq50KhzOhm).isWithin(0.1).of(319.0)
    }

    @Test
    fun parses_genuine_18_byte_onebyone_history_frame_with_iso_timestamp() {
        val history = "CF 60 0E 9C 27 04 02 F0 00 00 11 07 EA 08 0C 09 0B 2B".hexToByteArray()
        val parsed = ScaleFrameParser.parse(history, ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame

        assertThat(parsed.isHistory).isTrue()
        assertThat(parsed.coalescedDuplicateDropped).isFalse()
        assertThat(parsed.weightKg).isWithin(0.01).of(101.40)
        assertThat(parsed.historyIsoTimestamp).isEqualTo("2026-08-12T09:11:43Z")
    }

    @Test
    fun parses_bodypod_10_channel_dual_frequency_0xbe_packets_with_valid_xor() {
        val pkt0 = "be 00 02 0c 29 0c 0c 01 75 09 02 0a ec".hexToByteArray()
        val pkt1 = "be 01 74 0a c3 0a f5 00 8f 08 f7 08 85".hexToByteArray()

        val low = ScaleFrameParser.parse(pkt0, ScaleTier.CULT_PRO_8E)
            as ParsedScaleFrame.DualFreqImpedancePacket
        val high = ScaleFrameParser.parse(pkt1, ScaleTier.CULT_PRO_8E)
            as ParsedScaleFrame.DualFreqImpedancePacket

        assertThat(low.checksumValid).isTrue()
        assertThat(low.packetIndex).isEqualTo(0)
        assertThat(low.scaledOhmChannels).containsExactly(307.4, 311.3, 26.8, 242.1, 256.2).inOrder()

        assertThat(high.checksumValid).isTrue()
        assertThat(high.packetIndex).isEqualTo(1)
        assertThat(high.scaledOhmChannels).containsExactly(267.6, 275.5, 24.5, 219.1, 229.5).inOrder()
    }

    @Test
    fun stores_all_4_0xdf_packets_verbatim_before_locking_and_supports_grace_deadline_inv01() {
        val sm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_PRO_8E)
        sm.markConnecting("CULT_PRO_01", "AA:BB:CC:DD:EE:01").also { sm.markConnected() }

        val cfBytes = byteArrayOf(
            0xCF.toByte(), 68.toByte(), 0x00, 0x38, 0x1D, 0x00, 0x00, 0x00, 0x00, 0x08, 0x00,
        ).also { arr ->
            var x = 0
            for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
            arr[10] = x.toByte()
        }
        val be0 = "be 00 02 0c 29 0c 0c 01 75 09 02 0a ec".hexToByteArray()
        val be1 = "be 01 74 0a c3 0a f5 00 8f 08 f7 08 85".hexToByteArray()
        fun dfPacket(seqA: Int): ByteArray = ByteArray(17) { idx ->
            when (idx) {
                0 -> 0xDF.toByte()
                2 -> seqA.toByte()
                3 -> 0x04
                else -> (idx * 7 + seqA).toByte()
            }
        }.also { arr ->
            var x = 0
            for (i in 0 until 16) x = x xor (arr[i].toInt() and 0xFF)
            arr[16] = x.toByte()
        }

        sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, cfBytes)
        sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, be0)
        val afterBe1 = sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, be1)
        assertThat(afterBe1.phase).isEqualTo(WeighInPhase.HOLD_HANDLES_BIA)
        assertThat(afterBe1.completedReport).isNull()
        assertThat(sm.has8EImpedanceReadyAndAwaitingDf()).isTrue()

        // 1..3 0xDF frames keep session waiting for 4th frame
        assertThat(sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, dfPacket(1)).phase).isEqualTo(WeighInPhase.HOLD_HANDLES_BIA)
        assertThat(sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, dfPacket(2)).phase).isEqualTo(WeighInPhase.HOLD_HANDLES_BIA)
        assertThat(sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, dfPacket(3)).phase).isEqualTo(WeighInPhase.HOLD_HANDLES_BIA)

        // 4th 0xDF frame completes immediately
        val endSnap = sm.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, dfPacket(4))
        assertThat(endSnap.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(endSnap.completedReport?.metrics).hasSize(75)
        assertThat(endSnap.capturedFrames).hasSize(7)
        assertThat(endSnap.dfPacketCount).isEqualTo(4)
        assertThat(endSnap.capturedFrames[6].packetTypeHex).isEqualTo("0xDF")
        assertThat(endSnap.capturedFrames[6].checksumValid).isTrue()

        // Grace timeout path completes with fewer than 4 0xDF frames
        val smGrace = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_PRO_8E)
        smGrace.markConnecting("CULT_PRO_01", "AA:BB:CC:DD:EE:02").also { smGrace.markConnected() }
        smGrace.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, cfBytes)
        smGrace.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, be0)
        smGrace.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, be1)
        smGrace.onRawPacket(CultBleConstants.CHAR_NOTIFY_SHORT, dfPacket(1))
        val graceSnap = smGrace.complete8EOnGraceDeadline()
        assertThat(graceSnap.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(graceSnap.capturedFrames).hasSize(4)
    }

    @Test
    fun parses_direct_1_ohm_0xbe_packet_with_auto_calibrated_factor() {
        val raw = byteArrayOf(
            0xBE.toByte(),
            0x00,
            0x33, 0x01, // 307 ohm LE
            0x37, 0x01, // 311 ohm LE
            0x1B, 0x00, // 27 ohm LE
            0xF2.toByte(), 0x00, // 242 ohm LE
            0x00, 0x01, // 256 ohm LE
            0x00,
        ).also { arr ->
            var x = 0
            for (i in 0 until 12) x = x xor (arr[i].toInt() and 0xFF)
            arr[12] = x.toByte()
        }
        val parsed = ScaleFrameParser.parse(raw, ScaleTier.CULT_PRO_8E)
            as ParsedScaleFrame.DualFreqImpedancePacket
        assertThat(parsed.checksumValid).isTrue()
        assertThat(parsed.scaleFactorUsed).isWithin(0.001).of(1.0)
        assertThat(parsed.scaledOhmChannels).containsExactly(307.0, 311.0, 27.0, 242.0, 256.0).inOrder()
    }

    @Test
    fun cs_bf01_two_phase_session_rejects_single_noisy_impedance_and_locks_consistent_impedance() {
        fun makeCf(hr: Int, wKg: Double, imp: Int, status: Int): ByteArray {
            val rawW = (wKg * 100.0).toInt()
            return byteArrayOf(
                0xCF.toByte(),
                hr.toByte(),
                0x00,
                (rawW and 0xFF).toByte(),
                ((rawW shr 8) and 0xFF).toByte(),
                (imp and 0xFF).toByte(),
                ((imp shr 8) and 0xFF).toByte(),
                0x00,
                0x00,
                status.toByte(),
                0x00,
            ).also { arr ->
                var x = 0
                for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
                arr[10] = x.toByte()
            }
        }

        // Single outlier impedance -> timeout falls back to feet-only with null impedance
        val smNoisy = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        smNoisy.markConnecting("CS-BF01", "AA:BB:CC:DD:EE:11").also { smNoisy.markConnected(10_000L) }
        smNoisy.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.2, imp = 0, status = 0x01), timestampMs = 10_200L)
        smNoisy.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.2, imp = 510, status = 0x00), timestampMs = 10_400L)
        smNoisy.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.2, imp = 690, status = 0x00), timestampMs = 10_600L)
        val lockedNoisy = smNoisy.confirmEarlySave()
        assertThat(lockedNoisy.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(lockedNoisy.completedReport?.z50KhzOhm).isNull()
        assertThat(lockedNoisy.completedReport?.hasMeasuredBia).isFalse()

        // Consistent impedance holds during Phase 2 HR until HR_LOCK_FRAMES=3 steady frames finish
        val smClean = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        smClean.markConnecting("CS-BF01", "AA:BB:CC:DD:EE:12").also { smClean.markConnected(20_000L) }
        smClean.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.0, imp = 0, status = 0x01), timestampMs = 20_200L)
        smClean.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.2, imp = 0, status = 0x00), timestampMs = 20_400L)
        smClean.onRawPacket("fff4", makeCf(hr = 68, wKg = 74.2, imp = 502, status = 0x00), timestampMs = 20_600L)
        val holdingPhase2 = smClean.onRawPacket("fff4", makeCf(hr = 68, wKg = 74.2, imp = 504, status = 0x36), timestampMs = 20_800L)
        assertThat(holdingPhase2.phase).isEqualTo(WeighInPhase.MEASURING_HEART_RATE)
        assertThat(holdingPhase2.completedReport).isNull()

        val finalSnap = smClean.onRawPacket("fff4", makeCf(hr = 68, wKg = 74.2, imp = 502, status = 0x36), timestampMs = 21_000L)
        assertThat(finalSnap.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(finalSnap.completedReport?.effectiveTier).isEqualTo(ScaleTier.CULT_BF01_4E)
        assertThat(finalSnap.completedReport?.z50KhzOhm).isWithin(0.1).of(503.0)
        assertThat(finalSnap.completedReport?.heartRateBpm).isEqualTo(68)
        assertThat(finalSnap.completedReport?.hasMeasuredBia).isTrue()

        // 1 HR frame + 1 clean single-frequency impedance sample preserves both on early save/timeout
        val smOneHr = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        smOneHr.markConnecting("CS-BF01", "AA:BB:CC:DD:EE:13").also { smOneHr.markConnected(30_000L) }
        smOneHr.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.0, imp = 0, status = 0x01), timestampMs = 30_200L)
        smOneHr.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.2, imp = 0, status = 0x00), timestampMs = 30_400L)
        smOneHr.onRawPacket("fff4", makeCf(hr = 71, wKg = 74.2, imp = 505, status = 0x36), timestampMs = 30_600L)
        val disconnectOneHr = smOneHr.confirmEarlySave()
        assertThat(disconnectOneHr.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(disconnectOneHr.completedReport?.effectiveTier).isEqualTo(ScaleTier.CULT_BF01_4E)
        assertThat(disconnectOneHr.completedReport?.heartRateBpm).isEqualTo(71)
        assertThat(disconnectOneHr.completedReport?.z50KhzOhm).isWithin(0.1).of(505.0)

        // 2 HR frames + dual consistent impedance holds until 3rd frame or manual early save
        val smTwoHr = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        smTwoHr.markConnecting("CS-BF01", "AA:BB:CC:DD:EE:14").also { smTwoHr.markConnected(40_000L) }
        smTwoHr.onRawPacket("fff4", makeCf(hr = 0, wKg = 74.0, imp = 0, status = 0x01), timestampMs = 40_200L)
        smTwoHr.onRawPacket("fff4", makeCf(hr = 72, wKg = 74.2, imp = 506, status = 0x00), timestampMs = 40_400L)
        val holdingTwoHr = smTwoHr.onRawPacket("fff4", makeCf(hr = 72, wKg = 74.2, imp = 508, status = 0x36), timestampMs = 40_600L)
        assertThat(holdingTwoHr.phase).isEqualTo(WeighInPhase.MEASURING_HEART_RATE)
        assertThat(holdingTwoHr.completedReport).isNull()
        val disconnectTwoHr = smTwoHr.confirmEarlySave()
        assertThat(disconnectTwoHr.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(disconnectTwoHr.completedReport?.heartRateBpm).isEqualTo(72)
        assertThat(disconnectTwoHr.completedReport?.z50KhzOhm).isWithin(0.1).of(507.0)
    }

    @Test
    fun parses_all_real_cf_ea_06_bh11_24bit_and_phase2_hr_hardware_fixtures() {
        // Captured CS-BF01 off-electrode frame (18.70 kg)
        val offElectrode = ScaleFrameParser.parse("cf00004e07000000000086".hexToByteArray(), ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(offElectrode.checksumValid).isTrue()
        assertThat(offElectrode.weightKg).isWithin(0.01).of(18.70)
        assertThat(offElectrode.singleFreq50KhzOhm).isNull()
        assertThat(offElectrode.heartRateBpm).isNull()
        assertThat(offElectrode.isWeightOnlyOffElectrode).isTrue()
        assertThat(offElectrode.isMeasuringHeartRate).isFalse()

        // History frames (>= 18 bytes) decode BH11 24-bit impedance and mark isHistory = true
        val hist1 = ScaleFrameParser.parse("cf00c04b1460672c00007b07ea0b1d071537".hexToByteArray(), ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(hist1.isHistory).isTrue()
        assertThat(hist1.weightKg).isWithin(0.01).of(51.95)
        assertThat(hist1.singleFreq50KhzOhm).isWithin(0.1).of(723.0)

        val hist2 = ScaleFrameParser.parse("cf00c04b141d161b00004007ea0b1d071618".hexToByteArray(), ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(hist2.isHistory).isTrue()
        assertThat(hist2.singleFreq50KhzOhm).isWithin(0.1).of(723.0)

        val hist3 = ScaleFrameParser.parse("cf00c0a01e0404440000f507ea0b1d0f111f".hexToByteArray(), ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(hist3.isHistory).isTrue()
        assertThat(hist3.weightKg).isWithin(0.01).of(78.40)
        assertThat(hist3.singleFreq50KhzOhm).isWithin(0.1).of(538.0)

        // Live Phase 2 HR in-progress barefoot captures at 78.15 kg: must NEVER report fake 44 bpm on 0x2c95
        val barefootCases = listOf(
            "cff094871eb4b70b00003a" to 536.0,
            "cf2c95871e1d14b1000057" to 542.0,
            "cffa94871e02043a000004" to 537.0,
            "cf0495871e2b24e200002a" to 538.0,
            "cf1895871eaca6f2000023" to 540.0,
        )
        barefootCases.forEach { (hex, expectedOhm) ->
            val parsed = ScaleFrameParser.parse(hex.hexToByteArray(), ScaleTier.CULT_BF01_4E)
                as ParsedScaleFrame.WeightFrame
            assertThat(parsed.checksumValid).isTrue()
            assertThat(parsed.isHistory).isFalse()
            assertThat(parsed.weightKg).isWithin(0.01).of(78.15)
            assertThat(parsed.singleFreq50KhzOhm).isWithin(0.1).of(expectedOhm)
            assertThat(parsed.isMeasuringHeartRate).isTrue()
            assertThat(parsed.isHeartRateCompleteFrame).isFalse()
            assertThat(parsed.heartRateBpm).isNull()
        }

        // Phase 2 Heart Rate completed (b2 & 0xC0 == 0xC0): b1 = genuine 68 bpm (0x44), BH11 impedance = 538 ohm
        val hrCompleteRaw = "cf44c0871e2b24e2000000".hexToByteArray().also { arr ->
            var x = 0
            for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
            arr[10] = x.toByte()
        }
        val hrDone = ScaleFrameParser.parse(hrCompleteRaw, ScaleTier.CULT_BF01_4E) as ParsedScaleFrame.WeightFrame
        assertThat(hrDone.isHeartRateCompleteFrame).isTrue()
        assertThat(hrDone.isMeasuringHeartRate).isFalse()
        assertThat(hrDone.heartRateBpm).isEqualTo(68)
        assertThat(hrDone.singleFreq50KhzOhm).isWithin(0.1).of(538.0)
    }

    @Test
    fun ignores_history_and_connect_replay_frames_until_live_settling_then_finishes_on_hr_or_early_save() {
        val sm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        sm.markConnecting("CultSmartScale", "00:11:22:33:44:01")
        sm.markConnected(timestampMs = 1_000L)

        // History frame must never contaminate live weight/impedance
        val afterHist = sm.onRawPacket("fff4", "cf00c04b1460672c00007b07ea0b1d071537".hexToByteArray(), timestampMs = 1_100L)
        assertThat(afterHist.liveWeightKg).isNull()

        // Connect-time cached replay (status == 0x00 within <2s before settling) is rejected
        val afterReplay = sm.onRawPacket("fff4", "cf1895871eaca6f2000023".hexToByteArray(), timestampMs = 1_200L)
        assertThat(afterReplay.liveWeightKg).isNull()
        assertThat(afterReplay.phase).isEqualTo(WeighInPhase.STEP_ON)

        // Live settling (status == 0x01 at byte 9) activates live session
        val settling = sm.onRawPacket("fff4", "cf0000401f000000000100".hexToByteArray().also { arr ->
            var x = 0
            for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
            arr[10] = x.toByte()
        }, timestampMs = 1_400L)
        assertThat(settling.phase).isEqualTo(WeighInPhase.WEIGHING_SETTLING)

        // Barefoot 0x94/0x95 frames advance cleanly to MEASURING_HEART_RATE with real contact & null fake HR
        sm.onRawPacket("fff4", "cff094871eb4b70b00003a".hexToByteArray(), timestampMs = 1_800L)
        val phase2 = sm.onRawPacket("fff4", "cf2c95871e1d14b1000057".hexToByteArray(), timestampMs = 2_200L)
        assertThat(phase2.phase).isEqualTo(WeighInPhase.MEASURING_HEART_RATE)
        assertThat(phase2.hasElectrodeContact).isTrue()
        assertThat(phase2.heartRateBpm).isNull()
        assertThat(phase2.completedReport).isNull()

        // Phase 2 HR complete (0xC0) finalizes immediately with real 68 bpm and measured BIA
        val hrCompleteRaw = "cf44c0871e2b24e2000000".hexToByteArray().also { arr ->
            var x = 0
            for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
            arr[10] = x.toByte()
        }
        val locked = sm.onRawPacket("fff4", hrCompleteRaw, timestampMs = 14_000L)
        assertThat(locked.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(locked.completedReport?.hasMeasuredBia).isTrue()
        assertThat(locked.completedReport?.heartRateBpm).isEqualTo(68)
        assertThat(locked.completedReport?.z50KhzOhm).isIn(com.google.common.collect.Range.closed(535.0, 542.0))
    }

    @Test
    fun parses_chipsea_0xca_single_and_locked_frames() {
        val sm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        sm.markConnecting("Chipsea-BLE", "AA:BB:CC:DD:EE:33").also { sm.markConnected() }
        // 0xCA 0x10 single unlocked live weight = 71.5 kg -> raw 715 (0x02CB), prop=0x00
        val unlocked = byteArrayOf(0xCA.toByte(), 0x10, 0x04, 0x00, 0x00, 0x02, 0xCB.toByte())
        val mid = sm.onRawPacket("fff1", unlocked)
        assertThat(mid.phase).isEqualTo(WeighInPhase.WEIGHING_SETTLING)
        assertThat(mid.liveWeightKg).isWithin(0.01).of(71.5)

        // Locked 0xCA 0x10 frame (prop = 0x01)
        val locked = ByteArray(18).also { arr ->
            arr[0] = 0xCA.toByte()
            arr[1] = 0x10
            arr[2] = 0x0F
            arr[3] = 0x00
            arr[4] = 0x01
            arr[5] = 0x02
            arr[6] = 0xCB.toByte()
        }
        val done = sm.onRawPacket("fff1", locked)
        assertThat(done.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(done.completedReport?.weightKg).isWithin(0.01).of(71.5)
    }

    @Test
    fun build_lefu_fe01_user_profile_computes_xor_over_bytes_1_to_6() {
        val pkt = CultBleConstants.buildLefuUserProfileCommand(
            isMale = true,
            activityOrdinal = 2,
            heightCm = 178,
            ageYears = 30,
        )
        assertThat(pkt).hasLength(8)
        assertThat(pkt[0]).isEqualTo(0xFE.toByte())
        assertThat(pkt[1]).isEqualTo(0x01)
        var acc = 0
        for (i in 1..6) acc = acc xor (pkt[i].toInt() and 0xFF)
        assertThat(pkt[7]).isEqualTo(acc.toByte())
    }

    private fun withXor(hexPrefix10Bytes: String): ByteArray {
        val arr = (hexPrefix10Bytes + "00").hexToByteArray()
        var x = 0
        for (i in 0 until 10) x = x xor (arr[i].toInt() and 0xFF)
        arr[10] = x.toByte()
        return arr
    }

    @Test
    fun cf_c0_without_valid_hr_never_exits_early_and_recovers_off_electrode_repositioning() {
        val sm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        sm.markConnecting("CultSmartScale", "00:11:22:33:44:01")
        sm.markConnected(timestampMs = 1_000L)

        // Live settling
        sm.onRawPacket("fff4", withXor("cf0000401f0000000001"), timestampMs = 1_300L)

        // Off-electrode locked frame (78.15 kg = 0x1E87 LE, imp=000000): circuit open warning, stays alive
        val offElectrode = sm.onRawPacket("fff4", withXor("cf0000871e0000000000"), timestampMs = 2_000L)
        assertThat(offElectrode.phase).isEqualTo(WeighInPhase.WEIGHT_ONLY_LOCKED)
        assertThat(offElectrode.hasElectrodeContact).isFalse()
        assertThat(offElectrode.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.CIRCUIT_OPEN)
        assertThat(offElectrode.electrodeDiagnostics.faultSegments)
            .containsExactly(ElectrodeSegment.LEFT_FOOT_PAD, ElectrodeSegment.RIGHT_FOOT_PAD)
        assertThat(offElectrode.completedReport).isNull()

        // User slides bare feet onto silver pads -> Phase 2 HR active
        sm.onRawPacket("fff4", "cff094871eb4b70b00003a".hexToByteArray(), timestampMs = 2_600L)
        val measuringHr = sm.onRawPacket("fff4", "cf2c95871e1d14b1000057".hexToByteArray(), timestampMs = 3_000L)
        assertThat(measuringHr.phase).isEqualTo(WeighInPhase.MEASURING_HEART_RATE)
        assertThat(measuringHr.hasElectrodeContact).isTrue()
        assertThat(measuringHr.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.HEART_RATE_ACTIVE)
        assertThat(measuringHr.electrodeDiagnostics.footCircuitClosed).isTrue()

        // Scale emits 0xC0 with b1=0x00 (HR failed/unavailable): must stay open instead of finalizing null HR
        val zeroHrC0 = sm.onRawPacket("fff4", withXor("cf00c0871e2b24e20000"), timestampMs = 4_000L)
        assertThat(zeroHrC0.completedReport).isNull()
        assertThat(zeroHrC0.phase).isEqualTo(WeighInPhase.MEASURING_HEART_RATE)

        // Contact momentarily drops -> CONTACT_LOST status tracks prior contact honestly
        val lost = sm.onRawPacket("fff4", withXor("cf0000871e0000000000"), timestampMs = 4_500L)
        assertThat(lost.phase).isEqualTo(WeighInPhase.WEIGHT_ONLY_LOCKED)
        assertThat(lost.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.CONTACT_LOST)

        // Repositioned and completed on valid 0xC0 (68 bpm)
        val done = sm.onRawPacket("fff4", withXor("cf44c0871e2b24e20000"), timestampMs = 8_000L)
        assertThat(done.phase).isEqualTo(WeighInPhase.LOCKED_COMPLETE)
        assertThat(done.completedReport?.heartRateBpm).isEqualTo(68)
        assertThat(done.completedReport?.hasMeasuredBia).isTrue()
        assertThat(done.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.HEART_RATE_LOCKED)
    }

    @Test
    fun pro_8e_0xbe_partial_limb_open_circuit_marks_exact_fault_segment_only() {
        val sm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_PRO_8E)
        sm.markConnecting("CULT_PRO_8E", "11:22:33:44:55:66").also { sm.markConnected(1_000L) }
        sm.onRawPacket("fff4", withXor("cf0000401f0000000001"), timestampMs = 1_300L)

        // 0xBE Set A: RightArm=300.0 (3000), LeftArm=0 (untouched handle!), Trunk=26.8 (268), RightLeg=242.1 (2421), LeftLeg=256.2 (2562)
        val beSetA = ByteArray(13).also { b ->
            b[0] = 0xBE.toByte()
            b[1] = 0x00
            val vals = intArrayOf(3000, 0, 268, 2421, 2562)
            vals.forEachIndexed { idx, v ->
                b[2 + idx * 2] = (v and 0xFF).toByte()
                b[3 + idx * 2] = ((v ushr 8) and 0xFF).toByte()
            }
            var x = 0
            for (i in 0 until 12) x = x xor (b[i].toInt() and 0xFF)
            b[12] = x.toByte()
        }
        val mid = sm.onRawPacket("fff4", beSetA, timestampMs = 2_000L)
        assertThat(mid.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.SEGMENTAL_FAULT)
        assertThat(mid.electrodeDiagnostics.faultSegments).containsExactly(ElectrodeSegment.LEFT_HANDLE)
        assertThat(mid.electrodeDiagnostics.activeSegments).containsAtLeast(
            ElectrodeSegment.RIGHT_HANDLE,
            ElectrodeSegment.RIGHT_FOOT_PAD,
            ElectrodeSegment.LEFT_FOOT_PAD,
            ElectrodeSegment.TRUNK,
        )
        assertThat(mid.electrodeDiagnostics.footCircuitClosed).isTrue()
        assertThat(mid.electrodeDiagnostics.handlebarCircuitClosed).isFalse()
    }

    @Test
    fun two_pad_or_partial_unstable_contact_never_sticky_locks_four_pads_inv57() {
        val sm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        sm.markConnecting("Cult Smart Scale", "00:11:22:33:44:01").also { sm.markConnected(1_000L) }

        // Live settling
        sm.onRawPacket("fff4", withXor("cf0000401f0000000001"), timestampMs = 1_300L)

        // Single unstable/brushed impedance packet while stepping onto 2-2 pads -> PARTIAL_CONTACT, NOT 4-pad green
        val singleBrush = sm.onRawPacket("fff4", "cff094871eb4b70b00003a".hexToByteArray(), timestampMs = 1_600L)
        assertThat(singleBrush.hasElectrodeContact).isFalse()
        assertThat(singleBrush.phase).isEqualTo(WeighInPhase.MEASURING_BODY_COMPOSITION)
        assertThat(singleBrush.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.PARTIAL_CONTACT)
        assertThat(singleBrush.electrodeDiagnostics.footCircuitClosed).isFalse()

        // Disconnecting / early save immediately after a single brushed packet must also refuse unverified BIA
        val earlyBrushSm = ScaleSessionStateMachine(defaultUser, ScaleTier.CULT_BF01_4E)
        earlyBrushSm.markConnecting("Cult Smart Scale", "00:11:22:33:44:01").also { earlyBrushSm.markConnected(1_000L) }
        earlyBrushSm.onRawPacket("fff4", withXor("cf0000401f0000000001"), timestampMs = 1_300L)
        earlyBrushSm.onRawPacket("fff4", "cff094871eb4b70b00003a".hexToByteArray(), timestampMs = 1_600L)
        val brushDisconnectSave = earlyBrushSm.confirmEarlySave()
        assertThat(brushDisconnectSave.completedReport?.hasMeasuredBia).isFalse()
        assertThat(brushDisconnectSave.completedReport?.z50KhzOhm).isNull()

        // 2 consecutive open-circuit frames (`2-2` pads / open tetrapolar loop) clear stale partial impedance
        sm.onRawPacket("fff4", withXor("cf0000871e0000000000"), timestampMs = 2_000L)
        val steadyOpen = sm.onRawPacket("fff4", withXor("cf0000871e0000000000"), timestampMs = 2_400L)
        assertThat(steadyOpen.hasElectrodeContact).isFalse()
        assertThat(steadyOpen.phase).isEqualTo(WeighInPhase.WEIGHT_ONLY_LOCKED)
        assertThat(steadyOpen.electrodeDiagnostics.status).isEqualTo(ElectrodeContactStatus.CONTACT_LOST)

        // Finalizing after scale auto-off on 2-2 pads must NOT attach stale brushed impedance
        val finalWeightOnly = sm.confirmEarlySave()
        assertThat(finalWeightOnly.completedReport?.hasMeasuredBia).isFalse()
        assertThat(finalWeightOnly.completedReport?.z50KhzOhm).isNull()

        // Zero raw24 with 0x80 flags is treated as open off-electrode, never active HR
        val zeroImp80 = ScaleFrameParser.parse(withXor("cf0080871e0000000000"), ScaleTier.CULT_BF01_4E)
            as ParsedScaleFrame.WeightFrame
        assertThat(zeroImp80.isMeasuringHeartRate).isFalse()
        assertThat(zeroImp80.isWeightOnlyOffElectrode).isTrue()
        assertThat(zeroImp80.singleFreq50KhzOhm).isNull()
    }

    @Test
    fun passive_auto_connect_ignores_static_cached_frames_past_replay_guard_until_live_settling() {
        val sm = ScaleSessionStateMachine(
            anthropometry = defaultUser,
            requestedTier = ScaleTier.CULT_BF01_4E,
            requireLiveMotionBeforeStaticLock = true,
        )
        sm.markConnecting("CultSmartScale", "00:11:22:33:44:01")
        sm.markConnected(timestampMs = 1_000L)

        // Cached static 0x00 / 0xC0 frames repeating past the 2s replay guard must never auto-launch WeighIn
        repeat(6) { idx ->
            val snap = sm.onRawPacket(
                characteristicUuid = "fff4",
                bytes = "cf1895871eaca6f2000023".hexToByteArray(),
                timestampMs = 3_500L + idx * 300L,
            )
            assertThat(snap.liveWeightKg).isNull()
            assertThat(snap.phase).isEqualTo(WeighInPhase.STEP_ON)
        }

        // Actual step-on live settling (status == 0x01) unlocks session cleanly
        val settling = sm.onRawPacket("fff4", withXor("cf0000871e0000000001"), timestampMs = 6_000L)
        assertThat(settling.phase).isEqualTo(WeighInPhase.WEIGHING_SETTLING)
        assertThat(settling.liveWeightKg).isWithin(0.01).of(78.15)
    }
}

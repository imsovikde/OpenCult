/*
 * OpenCult Chipsea BLE Frame Assembler (GPL-3.0-or-later)
 * Adapted from openScale (oliexdev/openScale: ChipseaBleLib.kt).
 * Copyright (C) 2026 OpenCult Contributors (org.opencult.scale)
 */
package org.opencult.scale.core.ble

import java.time.Instant

/**
 * Stateful decoder for Chipsea `0xCA` GATT body-fat scale notifications (`0xFFF0` / `0xFFF1` RX),
 * supporting single-frame `0x10` as well as chunked `0x11` live/history frames.
 */
class ChipseaFrameAssembler {
    private val liveChunks = HashMap<Int, ByteArray>()
    private val historyChunks = HashMap<Int, ByteArray>()

    fun feed(frame: ByteArray): ParsedScaleFrame.ChipseaMeasurementFrame? {
        if (frame.size < 4 || frame[0] != HEADER) return null
        return when (frame[1]) {
            CLASS_SINGLE -> parseSingleFrame(frame)
            CLASS_V11 -> parseV11Frame(frame)
            else -> null
        }
    }

    private fun parseSingleFrame(frame: ByteArray): ParsedScaleFrame.ChipseaMeasurementFrame? {
        if (frame.size < 7) return null
        val property = frame[4]
        val locked = isLocked(property)
        val weightKg = decodeWeightKg(frame[5], frame[6], property)
        if (!locked || frame.size < 18) {
            return ParsedScaleFrame.ChipseaMeasurementFrame(weightKg = weightKg, locked = locked)
        }
        return ParsedScaleFrame.ChipseaMeasurementFrame(
            weightKg = weightKg,
            locked = true,
            bodyFatPct = u16be(frame, 7) / 10.0,
            waterPct = u16be(frame, 9) / 10.0,
            musclePct = u16be(frame, 11) / 10.0,
            bmrKcal = u16be(frame, 13),
            visceralFat = u16be(frame, 15) / 10.0,
            boneKg = (frame[17].toInt() and 0xFF) / 10.0,
        )
    }

    private fun parseV11Frame(frame: ByteArray): ParsedScaleFrame.ChipseaMeasurementFrame? {
        return when (val subtype = frame[3].toInt() and 0xFF) {
            SUBTYPE_WEIGHT_UNLOCKED, SUBTYPE_WEIGHT_LOCKED -> {
                if (frame.size < 12) return null
                ParsedScaleFrame.ChipseaMeasurementFrame(
                    weightKg = decodeWeightKg(frame[5], frame[6], frame[11]),
                    locked = subtype == SUBTYPE_WEIGHT_LOCKED,
                )
            }
            SUBTYPE_MULTI_LIVE, SUBTYPE_MULTI_HISTORY -> {
                val assembled = reassemble(
                    frame,
                    if (subtype == SUBTYPE_MULTI_LIVE) liveChunks else historyChunks,
                ) ?: return null
                parseAssembled(assembled, history = subtype == SUBTYPE_MULTI_HISTORY)
            }
            else -> null
        }
    }

    private fun parseAssembled(
        payload: ByteArray,
        history: Boolean,
    ): ParsedScaleFrame.ChipseaMeasurementFrame? {
        if (payload.size < 23) return null
        val property = payload[4]
        val timestampIso = if (history) Instant.ofEpochSecond(u32be(payload, 0)).toString() else null
        if (!isLocked(property)) {
            return ParsedScaleFrame.ChipseaMeasurementFrame(
                weightKg = decodeWeightKg(payload[10], payload[11], property),
                locked = false,
                historyIsoTimestamp = timestampIso,
            )
        }
        return ParsedScaleFrame.ChipseaMeasurementFrame(
            weightKg = decodeWeightKg(payload[10], payload[11], property),
            locked = true,
            bodyFatPct = u16be(payload, 12) / 10.0,
            waterPct = u16be(payload, 14) / 10.0,
            musclePct = u16be(payload, 16) / 10.0,
            bmrKcal = u16be(payload, 18),
            visceralFat = u16be(payload, 20) / 10.0,
            boneKg = (payload[22].toInt() and 0xFF) / 10.0,
            historyIsoTimestamp = timestampIso,
        )
    }

    private fun reassemble(frame: ByteArray, chunks: HashMap<Int, ByteArray>): ByteArray? {
        val payloadLength = (frame[2].toInt() and 0xFF) - 2
        if (payloadLength < 0 || frame.size < 5 + payloadLength) return null
        val index = (frame[4].toInt() and 0xFF) ushr 4
        val total = frame[4].toInt() and 0x0F
        if (total == 0 || index == 0 || index > total) return null
        if (index == 1) chunks.clear()
        chunks[index] = frame.copyOfRange(5, 5 + payloadLength)
        if (index != total) return null
        if (chunks.size != total || (1..total).any { it !in chunks }) {
            chunks.clear()
            return null
        }
        var assembled = ByteArray(0)
        for (i in 1..total) assembled += chunks.getValue(i)
        chunks.clear()
        return assembled
    }

    companion object {
        const val HEADER: Byte = 0xCA.toByte()
        private const val CLASS_SINGLE: Byte = 0x10
        private const val CLASS_V11: Byte = 0x11
        private const val SUBTYPE_WEIGHT_UNLOCKED = 0
        private const val SUBTYPE_WEIGHT_LOCKED = 1
        private const val SUBTYPE_MULTI_LIVE = 18
        private const val SUBTYPE_MULTI_HISTORY = 19
        private const val LB_TO_KG = 0.4535924
        private const val JIN_TO_KG = 0.5

        fun isLocked(property: Byte): Boolean = (property.toInt() and 0x01) != 0

        fun decodeWeightKg(hi: Byte, lo: Byte, property: Byte): Double {
            val p = property.toInt()
            if (((p shr 3) and 0x03) == 0x03) {
                val pounds = (hi.toInt() and 0xFF) * 14.0 + (lo.toInt() and 0xFF) / 10.0
                return pounds * LB_TO_KG
            }
            val raw = ((hi.toInt() and 0xFF) shl 8) or (lo.toInt() and 0xFF)
            val digits = when ((p shr 1) and 0x03) {
                0x01 -> 0
                0x02 -> 2
                else -> 1
            }
            val scale = when (digits) {
                0 -> 1.0
                2 -> 100.0
                else -> 10.0
            }
            val value = raw / scale
            return when ((p shr 3) and 0x03) {
                0x01 -> value * JIN_TO_KG
                0x02 -> value * LB_TO_KG
                else -> value
            }
        }

        private fun u16be(data: ByteArray, offset: Int): Int =
            ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

        private fun u32be(data: ByteArray, offset: Int): Long =
            ((data[offset].toLong() and 0xFF) shl 24) or
                ((data[offset + 1].toLong() and 0xFF) shl 16) or
                ((data[offset + 2].toLong() and 0xFF) shl 8) or
                (data[offset + 3].toLong() and 0xFF)
    }
}

package app.chompass.export

import app.chompass.models.BodyCompositionEntry
import app.chompass.models.BodyFatEntry
import app.chompass.models.InBodyScan
import app.chompass.models.WeightEntry
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Parses the InBody app's CSV export ("InBody-YYYYMMDD.csv"): one row per scan, newest first,
 * a header with English column names and "-" for values the device didn't measure.
 */
object InBodyCsvParser {

    private val DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    /** True when [text] looks like an InBody CSV export. */
    fun looksLikeInBody(text: String): Boolean {
        val header = text.removePrefix("﻿").lineSequence().firstOrNull().orEmpty()
        return "Skeletal Muscle Mass" in header && "Percent Body Fat" in header && header.startsWith("Date")
    }

    fun parse(text: String, zone: ZoneId = ZoneId.systemDefault()): List<InBodyScan> {
        val lines = text.removePrefix("﻿").lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return emptyList()
        val header = splitCsv(lines.first())
        fun idx(prefix: String) = header.indexOfFirst { it.trim().startsWith(prefix, ignoreCase = true) }
        val cDate = idx("Date")
        val cols = mapOf(
            "weight" to idx("Weight("), "smm" to idx("Skeletal Muscle Mass"), "bfm" to idx("Body Fat Mass"),
            "bmi" to idx("BMI"), "pbf" to idx("Percent Body Fat"), "bmr" to idx("Basal Metabolic Rate"),
            "score" to idx("InBody Score"), "tbw" to idx("Total Body Water"), "protein" to idx("Protein"),
            "mineral" to idx("Mineral"), "vfl" to idx("Visceral Fat Level"), "smi" to idx("SMI"),
            "ffm" to idx("Fat Free Mass"),
        )
        val leanCols = listOf("Right Arm Lean", "Left Arm Lean", "Trunk Lean", "Right Leg Lean", "Left leg Lean").map(::idx)
        val fatCols = listOf("Right Arm Fat", "Left Arm Fat", "Trunk Fat", "Right Leg Fat", "Left Leg Fat").map(::idx)
        return lines.drop(1).mapNotNull { line ->
            val v = splitCsv(line)
            fun num(i: Int): Double? = v.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() && it != "-" }?.toDoubleOrNull()
            fun col(k: String) = cols.getValue(k).takeIf { it >= 0 }?.let(::num)
            val takenAt = v.getOrNull(cDate)?.trim()?.let { raw ->
                runCatching { LocalDateTime.parse(raw, DATE).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            } ?: return@mapNotNull null
            InBodyScan(
                takenAt = takenAt,
                source = "csv",
                weightKg = col("weight"),
                skeletalMuscleMassKg = col("smm"),
                bodyFatMassKg = col("bfm"),
                percentBodyFat = col("pbf"),
                bmi = col("bmi"),
                bmrKcal = col("bmr"),
                inBodyScore = col("score"),
                fatFreeMassKg = col("ffm"),
                totalBodyWaterL = col("tbw"),
                proteinKg = col("protein"),
                mineralKg = col("mineral"),
                visceralFatLevel = col("vfl"),
                smi = col("smi"),
                segmentLeanKg = leanCols.map { if (it >= 0) num(it) else null },
                segmentFatKg = fatCols.map { if (it >= 0) num(it) else null },
            )
        }.sortedBy { it.takenAt }
    }

    /** Plain comma split with quote support (InBody values never contain commas). */
    private fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        for (ch in line) {
            when {
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { out += cur.toString(); cur.clear() }
                else -> cur.append(ch)
            }
        }
        out += cur.toString()
        return out
    }

    /** Weight, body-fat and composition rows for the regular body-metrics history. */
    fun toImportResult(scans: List<InBodyScan>): BodyMetricsImportResult {
        if (scans.isEmpty()) return BodyMetricsImportResult.EmptyPayload
        return BodyMetricsImportResult.Success(
            weights = scans.mapNotNull { s -> s.weightKg?.let { WeightEntry(date = Instant.ofEpochMilli(s.takenAt), weightKg = it) } },
            bodyFats = scans.mapNotNull { s -> s.pbf?.let { BodyFatEntry(date = Instant.ofEpochMilli(s.takenAt), bodyFatFraction = it / 100.0) } },
            measurements = emptyList(),
            compositions = scans.map { s ->
                BodyCompositionEntry(
                    date = Instant.ofEpochMilli(s.takenAt),
                    totalBodyWaterKg = s.totalBodyWaterL,
                    muscleMassKg = s.skeletalMuscleMassKg,
                    leanMassKg = s.leanMassKg,
                    visceralFatRating = s.visceralFatLevel,
                )
            }.filter { it.hasAnyValue },
            sourceFormat = BodyMetricsSourceFormat.INBODY_PDF,
        )
    }

    /** A single-sheet reading (PDF / photo) as a scan record. */
    fun fromReading(r: InBodyReading, source: String, zone: ZoneId = ZoneId.systemDefault()): InBodyScan {
        val c = r.completed()
        val at = (c.testDate ?: java.time.LocalDate.now(zone)).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        return InBodyScan(
            takenAt = at, source = source, weightKg = c.weightKg, skeletalMuscleMassKg = c.skeletalMuscleMassKg,
            bodyFatMassKg = c.bodyFatMassKg, percentBodyFat = c.percentBodyFat, bmrKcal = c.bmrKcal,
            fatFreeMassKg = c.fatFreeMassKg, totalBodyWaterL = c.totalBodyWaterKg, visceralFatLevel = c.visceralFatLevel,
        )
    }
}

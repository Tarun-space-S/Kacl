package app.chompass.export

import app.chompass.models.BodyCompositionEntry
import app.chompass.models.BodyFatEntry
import app.chompass.models.WeightEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One InBody (8-electrode BIA) result sheet. Masses in kg, body fat as 0–100 percent. */
data class InBodyReading(
    val testDate: LocalDate? = null,
    val weightKg: Double? = null,
    val percentBodyFat: Double? = null,
    val bodyFatMassKg: Double? = null,
    val skeletalMuscleMassKg: Double? = null,
    val fatFreeMassKg: Double? = null,
    val totalBodyWaterKg: Double? = null,
    val bmrKcal: Double? = null,
    val visceralFatLevel: Double? = null,
) {
    /** Fill values derivable from the others (PBF from fat mass, FFM from weight − fat mass). */
    fun completed(): InBodyReading {
        val w = weightKg
        val pbf = percentBodyFat ?: if (w != null && bodyFatMassKg != null && w > 0) bodyFatMassKg / w * 100 else null
        val bfm = bodyFatMassKg ?: if (w != null && pbf != null) w * pbf / 100 else null
        val ffm = fatFreeMassKg ?: if (w != null && bfm != null) w - bfm else null
        return copy(percentBodyFat = pbf, bodyFatMassKg = bfm, fatFreeMassKg = ffm)
    }

    /** True when the sheet gave enough to be worth importing (weight plus body fat). */
    val isUsable: Boolean get() = weightKg != null && percentBodyFat != null

    fun toImportResult(zone: ZoneId = ZoneId.systemDefault()): BodyMetricsImportResult {
        val r = completed()
        if (!r.isUsable) return BodyMetricsImportResult.EmptyPayload
        val at: Instant = (r.testDate ?: LocalDate.now(zone)).atTime(LocalTime.of(8, 0)).atZone(zone).toInstant()
        val composition = BodyCompositionEntry(
            date = at,
            totalBodyWaterKg = r.totalBodyWaterKg,
            muscleMassKg = r.skeletalMuscleMassKg,
            leanMassKg = r.fatFreeMassKg,
            visceralFatRating = r.visceralFatLevel,
        )
        return BodyMetricsImportResult.Success(
            weights = listOf(WeightEntry(date = at, weightKg = r.weightKg!!)),
            bodyFats = listOf(BodyFatEntry(date = at, bodyFatFraction = r.percentBodyFat!! / 100.0)),
            measurements = emptyList(),
            compositions = if (composition.hasAnyValue) listOf(composition) else emptyList(),
            sourceFormat = BodyMetricsSourceFormat.INBODY_PDF,
        )
    }
}

/**
 * Reads InBody result sheets. [parseText] handles the text layer of a LookinBody / InBody
 * PDF export; [parseAiJson] handles the JSON the vision model returns for scanned or
 * image-only PDFs ([AI_PROMPT]). Every value is range-checked so a misread table cell is
 * dropped instead of imported.
 */
object InBodyReportParser {

    private const val NUM = """(\d{1,4}(?:[.,]\d{1,2})?)"""

    /** Label patterns per field, most specific first. The value is the first number after the label. */
    private val patterns: Map<String, List<Regex>> = mapOf(
        "weight" to listOf(Regex("""(?<![A-Za-z] )(?<!Target )(?<!Ideal )(?<!Standard )\bWeight\b(?! Control)(?!\s*Control)[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE)),
        "pbf" to listOf(
            Regex("""Percent\s+Body\s+Fat[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""\bPBF\b[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""Body\s+Fat\s*(?:%|Percent(?:age)?)[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
        ),
        "bfm" to listOf(Regex("""Body\s+Fat\s+Mass[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE)),
        "smm" to listOf(
            Regex("""Skeletal\s+Muscle\s+Mass[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""\bSMM\b[^\d]{0,25}$NUM"""),
        ),
        "ffm" to listOf(
            Regex("""Fat\s+Free\s+Mass[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""Lean\s+Body\s+Mass[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""\bFFM\b[^\d]{0,25}$NUM"""),
        ),
        "tbw" to listOf(
            Regex("""Total\s+Body\s+Water[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""\bTBW\b[^\d]{0,25}$NUM"""),
        ),
        "bmr" to listOf(
            Regex("""Basal\s+Metabolic\s+Rate[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
            Regex("""\bBMR\b[^\d]{0,25}$NUM"""),
        ),
        "vfl" to listOf(
            Regex("""Visceral\s+Fat\s+(?:Level|Area)?[^\d]{0,25}$NUM""", RegexOption.IGNORE_CASE),
        ),
    )

    private val ranges = mapOf(
        "weight" to 25.0..350.0,
        "pbf" to 3.0..65.0,
        "bfm" to 1.0..200.0,
        "smm" to 8.0..90.0,
        "ffm" to 15.0..250.0,
        "tbw" to 10.0..150.0,
        "bmr" to 700.0..4500.0,
        "vfl" to 1.0..30.0,
    )

    private val massKeys = setOf("weight", "bfm", "smm", "ffm", "tbw")
    private const val LB_TO_KG = 0.45359237

    fun parseText(text: String): InBodyReading? {
        if (text.isBlank()) return null
        val normalized = text.replace(' ', ' ')
        // Sheets set to imperial print "lb" in place of "kg" throughout.
        val pounds = Regex("""\blbs?\b""", RegexOption.IGNORE_CASE).containsMatchIn(normalized) &&
            !Regex("""\bkg\b""", RegexOption.IGNORE_CASE).containsMatchIn(normalized)
        val values = patterns.mapValues { (key, regexes) ->
            regexes.firstNotNullOfOrNull { re ->
                re.findAll(normalized).firstNotNullOfOrNull { m ->
                    val raw = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@firstNotNullOfOrNull null
                    val kgValue = if (pounds && key in massKeys) raw * LB_TO_KG else raw
                    kgValue.takeIf { it in ranges.getValue(key) }
                }
            }
        }
        val reading = InBodyReading(
            testDate = parseDate(normalized),
            weightKg = values["weight"],
            percentBodyFat = values["pbf"],
            bodyFatMassKg = values["bfm"],
            skeletalMuscleMassKg = values["smm"],
            fatFreeMassKg = values["ffm"],
            totalBodyWaterKg = values["tbw"],
            bmrKcal = values["bmr"],
            visceralFatLevel = values["vfl"],
        ).completed()
        return reading.takeIf { it.isUsable }
    }

    private val datePatterns = listOf(
        Regex("""\b(20\d{2})[./-](\d{1,2})[./-](\d{1,2})\b""") to { g: List<String> -> Triple(g[1], g[2], g[3]) },
        Regex("""\b(\d{1,2})[./-](\d{1,2})[./-](20\d{2})\b""") to { g: List<String> -> Triple(g[3], g[2], g[1]) },
    )

    /** First plausible date in the sheet (the test date sits in the header). Year-first, then day-first. */
    internal fun parseDate(text: String): LocalDate? {
        val today = LocalDate.now()
        for ((re, pick) in datePatterns) {
            for (m in re.findAll(text)) {
                val (y, a, b) = pick(m.groupValues)
                val date = runCatching { LocalDate.of(y.toInt(), a.toInt(), b.toInt()) }.getOrNull()
                    ?: runCatching { LocalDate.of(y.toInt(), b.toInt(), a.toInt()) }.getOrNull()
                if (date != null && !date.isAfter(today) && date.year >= 2000) return date
            }
        }
        return null
    }

    /** Vision prompt for an image-only report page. */
    val AI_PROMPT: String = """
        This image is a body-composition result sheet (InBody or similar BIA scale).
        Read the measured values (not the normal ranges, not targets or control values).
        Respond ONLY with JSON, numbers in kg / % / kcal, null when not shown:
        {"test_date":"YYYY-MM-DD","weight_kg":null,"percent_body_fat":null,"body_fat_mass_kg":null,"skeletal_muscle_mass_kg":null,"fat_free_mass_kg":null,"total_body_water_kg":null,"bmr_kcal":null,"visceral_fat_level":null}
        If the sheet uses lb, convert masses to kg.
    """.trimIndent()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseAiJson(raw: String): InBodyReading? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj: JsonObject = runCatching { json.parseToJsonElement(raw.substring(start, end + 1)).jsonObject }
            .getOrNull() ?: return null
        fun num(key: String, range: String): Double? =
            (obj[key] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.replace(',', '.').toDoubleOrNull() }
                ?.takeIf { it in ranges.getValue(range) }
        val date = (obj["test_date"] as? JsonPrimitive)?.content?.let { s ->
            runCatching { LocalDate.parse(s) }.getOrNull()?.takeIf { !it.isAfter(LocalDate.now()) }
        }
        return InBodyReading(
            testDate = date,
            weightKg = num("weight_kg", "weight"),
            percentBodyFat = num("percent_body_fat", "pbf"),
            bodyFatMassKg = num("body_fat_mass_kg", "bfm"),
            skeletalMuscleMassKg = num("skeletal_muscle_mass_kg", "smm"),
            fatFreeMassKg = num("fat_free_mass_kg", "ffm"),
            totalBodyWaterKg = num("total_body_water_kg", "tbw"),
            bmrKcal = num("bmr_kcal", "bmr"),
            visceralFatLevel = num("visceral_fat_level", "vfl"),
        ).completed().takeIf { it.isUsable }
    }
}

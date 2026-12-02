package app.chompass.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InBodyReportParserTest {

    private val sheet = """
        InBody570  ID 123  Height 178cm  Age 30  Gender Male  Test Date / Time 2026.11.20 08:15
        Body Composition Analysis
        Total Body Water (L) 47.2 (40.6 ~ 49.6)
        Weight (kg) 80.4 (59.8 ~ 81.0)
        Muscle-Fat Analysis
        Skeletal Muscle Mass (kg) 36.9 (29.8 ~ 36.4)
        Body Fat Mass (kg) 14.3 (8.1 ~ 16.2)
        Obesity Analysis
        PBF Percent Body Fat (%) 17.8 (10.0 ~ 20.0)
        Fat Free Mass 66.1
        Weight Control
        Target Weight 76.2  Weight Control -4.2  Fat Control -4.2
        Basal Metabolic Rate 1798 kcal
        Visceral Fat Level 6
    """.trimIndent()

    @Test
    fun parsesLookinBodyText() {
        val r = InBodyReportParser.parseText(sheet)!!
        assertEquals(LocalDate.of(2026, 11, 20), r.testDate)
        assertEquals(80.4, r.weightKg!!, 0.01)
        assertEquals(17.8, r.percentBodyFat!!, 0.01)
        assertEquals(14.3, r.bodyFatMassKg!!, 0.01)
        assertEquals(36.9, r.skeletalMuscleMassKg!!, 0.01)
        assertEquals(66.1, r.fatFreeMassKg!!, 0.01)
        assertEquals(47.2, r.totalBodyWaterKg!!, 0.01)
        assertEquals(1798.0, r.bmrKcal!!, 0.01)
        assertEquals(6.0, r.visceralFatLevel!!, 0.01)
    }

    @Test
    fun derivesPercentAndLeanMassFromFatMass() {
        val r = InBodyReportParser.parseText("Weight 80.0 kg\nBody Fat Mass 16.0 kg")!!
        assertEquals(20.0, r.percentBodyFat!!, 0.01)
        assertEquals(64.0, r.fatFreeMassKg!!, 0.01)
    }

    @Test
    fun convertsPoundSheets() {
        val r = InBodyReportParser.parseText("Weight (lb) 176.0\nPercent Body Fat (%) 18.0")!!
        assertEquals(79.83, r.weightKg!!, 0.05)
    }

    @Test
    fun rejectsTextWithoutBodyFat() {
        assertNull(InBodyReportParser.parseText("Weight 80.0 kg"))
        assertNull(InBodyReportParser.parseText(""))
    }

    @Test
    fun parsesVisionJson() {
        val raw = """```json
            {"test_date":"2026-11-20","weight_kg":80.4,"percent_body_fat":"17,8","body_fat_mass_kg":null,
             "skeletal_muscle_mass_kg":36.9,"fat_free_mass_kg":null,"total_body_water_kg":47.2,"bmr_kcal":1798,"visceral_fat_level":999}
            ```"""
        val r = InBodyReportParser.parseAiJson(raw)!!
        assertEquals(17.8, r.percentBodyFat!!, 0.01)
        assertEquals(66.09, r.fatFreeMassKg!!, 0.05)
        assertNull("out-of-range value is dropped", r.visceralFatLevel)
    }

    @Test
    fun importResultCarriesWeightFatAndComposition() {
        val result = InBodyReportParser.parseText(sheet)!!.toImportResult()
        assertTrue(result is BodyMetricsImportResult.Success)
        result as BodyMetricsImportResult.Success
        assertEquals(0.178, result.bodyFats.single().bodyFatFraction, 0.0001)
        assertNotNull(result.compositions.single().leanMassKg)
        assertEquals(BodyMetricsSourceFormat.INBODY_PDF, result.sourceFormat)
    }
}

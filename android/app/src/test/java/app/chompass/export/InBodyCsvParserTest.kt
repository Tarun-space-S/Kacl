package app.chompass.export

import app.chompass.models.Gender
import app.chompass.models.InBodyAnalysis
import app.chompass.models.TrainingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** Synthetic rows in the InBody app's CSV export layout (not real user data). */
class InBodyCsvParserTest {
    private val header = "﻿Date,Measurement device.,Weight(kg),Skeletal Muscle Mass(kg),Soft Lean Mass(kg),Body Fat Mass(kg)," +
        "BMI(kg/m²),Percent Body Fat(%),Basal Metabolic Rate(kcal),InBody Age,InBody Score," +
        "Right Arm Lean Mass(kg),Left Arm Lean Mass(kg),Trunk Lean Mass(kg),Right Leg Lean Mass(kg),Left leg Lean Mass(kg)," +
        "Right Arm Fat Mass(kg),Left Arm Fat Mass(kg),Trunk Fat Mass(kg),Right Leg Fat Mass(kg),Left Leg Fat Mass(kg)," +
        "Visceral Fat Level(Level),Total Body Water(L)"
    private val csv = listOf(
        header,
        "20260601090000,260,80.0,38.0,-,12.0,25.0,15.0,1800,-,85.0,4.0,4.0,30.0,10.0,9.0,0.4,0.4,6.0,2.0,2.0,4.0,49.0",
        "20260501090000,260,81.0,37.0,-,14.0,25.3,17.3,1780,-,83.0,3.9,3.9,29.5,9.8,9.8,0.5,0.5,7.0,2.2,2.2,5.0,48.0",
    ).joinToString("\n")

    @Test
    fun detectsAndParsesRowsOldestFirst() {
        assertTrue(InBodyCsvParser.looksLikeInBody(csv))
        val scans = InBodyCsvParser.parse(csv, ZoneOffset.UTC)
        assertEquals(2, scans.size)
        val latest = scans.last()
        assertEquals(80.0, latest.weightKg!!, 0.001)
        assertEquals(38.0, latest.skeletalMuscleMassKg!!, 0.001)
        assertEquals(15.0, latest.pbf!!, 0.001)
        assertEquals(68.0, latest.leanMassKg!!, 0.001)
        assertEquals(1800.0, latest.bmrKcal!!, 0.001)
        assertEquals(4.0, latest.visceralFatLevel!!, 0.001)
        assertNull(latest.fatFreeMassKg)
        assertEquals(listOf(4.0, 4.0, 30.0, 10.0, 9.0), latest.segmentLeanKg)
    }

    @Test
    fun importResultFeedsHistory() {
        val r = InBodyCsvParser.toImportResult(InBodyCsvParser.parse(csv, ZoneOffset.UTC)) as BodyMetricsImportResult.Success
        assertEquals(2, r.weights.size)
        assertEquals(0.15, r.bodyFats.last().bodyFatFraction, 1e-9)
        assertEquals(68.0, r.compositions.last().leanMassKg!!, 1e-9)
    }

    @Test
    fun analysisSpotsRecompAndLegImbalance() {
        val report = InBodyAnalysis.analyse(InBodyCsvParser.parse(csv, ZoneOffset.UTC), Gender.MALE, TrainingMode.BULK)!!
        assertEquals(InBodyAnalysis.Trend.RECOMP, report.trend)
        assertTrue(report.insights.any { "left leg" in it })
        assertEquals(TrainingMode.LEAN_BUILD, report.suggestedMode)
    }

    @Test
    fun rejectsOtherCsv() {
        assertTrue(!InBodyCsvParser.looksLikeInBody("date,weight\n2026-01-01,80"))
    }
}

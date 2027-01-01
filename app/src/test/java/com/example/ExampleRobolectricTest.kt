package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.blockblast.bot.BotBrainV32
import com.example.bot.BotPreferences
import com.example.bot.BrainUpdateResult
import com.example.bot.BrainUpdater
import com.example.vision.NormalizedRect
import com.example.vision.VisionEngine
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @After
    fun tearDown() {
        BrainUpdater.resetToDefault()
        val context = ApplicationProvider.getApplicationContext<Context>()
        BotPreferences.clearSavedBrainJson(context)
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `apply partial valid json updates brain and vision rect and clamps alpha`() {
        val json = """
            {
              "brainVersion": "v33.0 TEST",
              "weights8": [0.9, 1.1, 0.8, 0.85, 1.0, 0.75, 0.82, 1.2],
              "nnAlpha": 0.95,
              "boardRect": [0.06, 0.24, 0.94, 0.64],
              "dragMs": 125,
              "delayNormalMs": 180,
              "delayClearMs": 390
            }
        """.trimIndent()

        val result = BrainUpdater.applyJson(json)
        assertTrue(result is BrainUpdateResult.Success)
        val ok = result as BrainUpdateResult.Success
        assertEquals("v33.0 TEST", BotBrainV32.brainVersion)
        assertEquals("v33.0 TEST", ok.version)
        assertEquals(0.9, BotBrainV32.weights8[0], 1e-6)
        assertEquals(1.2, BotBrainV32.weights8[7], 1e-6)
        assertEquals(0.5, BotBrainV32.nnAlpha, 1e-6)
        assertEquals(125L, BotBrainV32.dragMs)
        assertEquals(180L, BotBrainV32.delayNormalMs)
        assertEquals(390L, BotBrainV32.delayClearMs)
        assertEquals(NormalizedRect(0.06f, 0.24f, 0.94f, 0.64f), VisionEngine.activeBoardRect)
        assertEquals(0.06f, BotBrainV32.boardRect[0], 1e-6f)

        val negativeAlpha = BrainUpdater.applyJson("""{"nnAlpha": -0.4}""")
        assertTrue(negativeAlpha is BrainUpdateResult.Success)
        assertEquals(0.0, BotBrainV32.nnAlpha, 1e-6)
    }

    @Test
    fun `invalid json syntax fails safely without changing brain`() {
        val originalVersion = BotBrainV32.brainVersion
        val originalW0 = BotBrainV32.weights8[0]

        val result = BrainUpdater.applyJson("{broken json ...")
        assertTrue(result is BrainUpdateResult.Failure)
        assertEquals(originalVersion, BotBrainV32.brainVersion)
        assertEquals(originalW0, BotBrainV32.weights8[0], 1e-9)
    }

    @Test
    fun `invalid field lengths nan infinity small std and bad rect are rejected safely`() {
        val originalW0 = BotBrainV32.weights8[0]
        val originalStd0 = BotBrainV32.nnStd[0]
        val originalRect = VisionEngine.activeBoardRect

        val badJson = JSONObject().apply {
            put("brainVersion", "v34.0 PARTIAL")
            put("weights8", JSONArray(listOf(1.0, 2.0, 3.0, 4.0, 5.0))) // wrong length
            put("nnAlpha", "NaN")
            put("nnYStd", "Infinity")
            put("nnStd", JSONArray(List(24) { 0.0 })) // all <= 1e-6
            put("boardRect", JSONArray(listOf(0.8, 0.2, 0.4, 0.6))) // left >= right
        }.toString()

        val result = BrainUpdater.applyJson(badJson)
        assertTrue(result is BrainUpdateResult.Success)
        val ok = result as BrainUpdateResult.Success
        assertEquals("v34.0 PARTIAL", ok.version)
        assertTrue(ok.skippedFields.contains("weights8"))
        assertTrue(ok.skippedFields.contains("nnAlpha"))
        assertTrue(ok.skippedFields.contains("nnYStd"))
        assertTrue(ok.skippedFields.contains("nnStd"))
        assertTrue(ok.skippedFields.contains("boardRect"))
        assertEquals(originalW0, BotBrainV32.weights8[0], 1e-9)
        assertEquals(originalStd0, BotBrainV32.nnStd[0], 1e-9f)
        assertEquals(originalRect, VisionEngine.activeBoardRect)

        // All-invalid payload without brainVersion must return Failure
        val onlyBad = BrainUpdater.applyJson("""{"weights8": [1, 2], "nnAlpha": "Infinity"}""")
        assertTrue(onlyBad is BrainUpdateResult.Failure)
    }

    @Test
    fun `full 24x32 neural network update evaluates finite value and keeps small std guarded`() {
        val origStd0 = BotBrainV32.nnStd[0]
        val stdList = MutableList(24) { 1.5 }
        stdList[0] = 1e-8 // must be ignored, preserving origStd0

        val w1Matrix = JSONArray().apply {
            repeat(24) {
                put(JSONArray(List(32) { 0.01 }))
            }
        }

        val fullJson = JSONObject().apply {
            put("brainVersion", "v35.0 FULL_NN")
            put("nnMean", JSONArray(List(24) { 1.0 }))
            put("nnStd", JSONArray(stdList))
            put("nnYMean", 300.0)
            put("nnYStd", 50.0)
            put("nnB1", JSONArray(List(32) { 0.05 }))
            put("nnW2", JSONArray(List(32) { 0.02 }))
            put("nnB2", 0.1)
            put("nnW1", w1Matrix)
        }.toString()

        val result = BrainUpdater.applyJson(fullJson)
        assertTrue(result is BrainUpdateResult.Success)
        assertEquals("v35.0 FULL_NN", BotBrainV32.brainVersion)
        assertEquals(origStd0, BotBrainV32.nnStd[0], 1e-9f)
        assertEquals(1.5f, BotBrainV32.nnStd[1], 1e-6f)
        assertEquals(300.0f, BotBrainV32.nnYMean, 1e-6f)
        assertEquals(50.0f, BotBrainV32.nnYStd, 1e-6f)
        assertEquals(0.01f, BotBrainV32.nnW1[23][31], 1e-6f)

        val nnVal = BotBrainV32.nnValueBoard(0L, 0, 0)
        assertTrue("Expected finite nnValueBoard, got $nnVal", nnVal.isFinite())
        assertFalse(nnVal.isNaN())
    }

    @Test
    fun `resetToDefault restores exact v32 champion defaults`() {
        BrainUpdater.applyJson(
            """
            {
              "brainVersion": "v99.0 CUSTOM",
              "weights8": [2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0],
              "nnAlpha": 0.45,
              "boardRect": [0.1, 0.2, 0.9, 0.7]
            }
            """.trimIndent()
        )
        assertEquals("v99.0 CUSTOM", BotBrainV32.brainVersion)

        BrainUpdater.resetToDefault()
        assertEquals(BotBrainV32.DEFAULT_VERSION_LABEL, BotBrainV32.brainVersion)
        assertEquals(0.836, BotBrainV32.weights8[0], 1e-9)
        assertEquals(0.15, BotBrainV32.nnAlpha, 1e-9)
        assertEquals(VisionEngine.DEFAULT_BOARD_RECT, VisionEngine.activeBoardRect)
    }

    @Test
    fun `bot preferences saves loads and clears brain json`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNull(BotPreferences.loadSavedBrainJson(context))

        val payload = """{"brainVersion":"v32.5 SAVED","nnAlpha":0.2}"""
        BotPreferences.saveBrainJson(context, payload)
        assertEquals(payload, BotPreferences.loadSavedBrainJson(context))

        BotPreferences.clearSavedBrainJson(context)
        assertNull(BotPreferences.loadSavedBrainJson(context))
    }
}

package com.example

import com.blockblast.bot.BotBrainV32
import com.blockblast.bot.PieceInput
import com.example.vision.VisionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotBrainAndVisionTest {

    private fun rgb(r: Int, g: Int, b: Int): Int {
        return (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }

    @Test
    fun botBrainV32_preservesWeightsAndAlpha() {
        assertEquals(0.15, BotBrainV32.NN_ALPHA, 1e-9)
        assertEquals(8, BotBrainV32.DEFAULT_WEIGHTS_8.size)
        assertEquals(0.836, BotBrainV32.DEFAULT_WEIGHTS_8[0], 1e-6)
        assertEquals(1.167, BotBrainV32.DEFAULT_WEIGHTS_8[7], 1e-6)
    }

    @Test
    fun botBrainV32_solvesValidClearPlan() {
        // Row 0 has 7 cells filled, missing col 7
        val boardMask = 0x7FL
        val single = PieceInput(
            slotIndex = 0,
            matrix = arrayOf(byteArrayOf(1)),
        )
        val plan = BotBrainV32.solveBestPlan(
            boardMask = boardMask,
            pieces = listOf(single),
            movesSinceClear = 0,
            comboStreak = 2,
        )
        assertNotNull(plan)
        assertEquals(1, plan!!.steps.size)
        assertEquals(0, plan.steps[0].row)
        assertEquals(7, plan.steps[0].col)
        assertEquals(1, plan.steps[0].clears)
        assertEquals(0, plan.expectedFilled)
    }

    @Test
    fun visionEngine_lightPinkPearlThemeDoesNotInvertBoard() {
        val w = 360
        val h = 800
        val pixels = IntArray(w * h) { rgb(248, 224, 232) } // Light pink pearl empty background

        val rect = VisionEngine.DEFAULT_BOARD_RECT
        val bLeft = (rect.left * w).toInt()
        val bTop = (rect.top * h).toInt()
        val bRight = (rect.right * w).toInt()
        val bBottom = (rect.bottom * h).toInt()
        val cellW = (bRight - bLeft) / 8f
        val cellH = (bBottom - bTop) / 8f

        // Fill only 3 beveled bright cyan/blue blocks at (0,0), (2,3), (5,6)
        val filledCoords = listOf(0 to 0, 2 to 3, 5 to 6)
        for ((r, c) in filledCoords) {
            val x0 = (bLeft + c * cellW).toInt()
            val y0 = (bTop + r * cellH).toInt()
            val x1 = (bLeft + (c + 1) * cellW).toInt()
            val y1 = (bTop + (r + 1) * cellH).toInt()
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    val bevel = ((x - x0) + (y - y0)) % 7 * 6
                    pixels[y * w + x] = rgb(30 + bevel, 140 + bevel, 220)
                }
            }
        }

        // Inject bright white sparkles (> 245) into the narrow strip y=[0.652..0.672]
        val sY0 = (VisionEngine.TRAY_BG_STRIP_TOP * h).toInt()
        val sY1 = (VisionEngine.TRAY_BG_STRIP_BOTTOM * h).toInt()
        for (y in sY0 until sY1) {
            for (x in bLeft until bRight) {
                if ((x + y) % 3 == 0) {
                    pixels[y * w + x] = rgb(252, 252, 255)
                } else {
                    pixels[y * w + x] = rgb(235, 208, 220)
                }
            }
        }

        // Place a 2x2 green square piece in tray slot 1
        val (sx0f, sx1f) = VisionEngine.TRAY_X_RANGES[1]
        val slotCenterX = ((sx0f + sx1f) * 0.5f * w).toInt()
        val slotCenterY = ((VisionEngine.TRAY_TOP + VisionEngine.TRAY_BOTTOM) * 0.5f * h).toInt()
        val pitch = (cellW * 0.56f).toInt()
        for (y in (slotCenterY - pitch) until (slotCenterY + pitch)) {
            for (x in (slotCenterX - pitch) until (slotCenterX + pitch)) {
                pixels[y * w + x] = rgb(20, 190, 120)
            }
        }

        val result = VisionEngine.analyzeArgbArray(pixels, w, h)
        assertEquals(3, result.filledCount)
        assertTrue(result.skippedBrightTrayPixels > 0)
        assertEquals(1, result.pieces.size)
        assertEquals(1, result.pieces[0].slotIndex)
        assertTrue(result.pieces[0].h in 1..5)
        assertTrue(result.pieces[0].w in 1..5)
    }

    @Test
    fun foregroundGuard_matchesBlockBlastAndBlocksOtherApps() {
        val selfPkg = "com.aistudio.blocksolver.kvwqnz"
        assertTrue(com.example.bot.BotPreferences.isAllowedTargetPackage("com.block.juggle", "", selfPkg))
        assertTrue(com.example.bot.BotPreferences.isAllowedTargetPackage("com.hungry.blockblast", "", selfPkg))
        assertTrue(!com.example.bot.BotPreferences.isAllowedTargetPackage(selfPkg, "", selfPkg))
        assertTrue(!com.example.bot.BotPreferences.isAllowedTargetPackage("com.android.systemui", "", selfPkg))
        assertTrue(!com.example.bot.BotPreferences.isAllowedTargetPackage("com.google.android.apps.nexuslauncher", "", selfPkg))
        assertTrue(!com.example.bot.BotPreferences.isAllowedTargetPackage("com.facebook.katana", "", selfPkg))

        // Custom package override restricts strictly to saved package
        assertTrue(com.example.bot.BotPreferences.isAllowedTargetPackage("com.mygame.puzzle", "com.mygame.puzzle", selfPkg))
        assertTrue(!com.example.bot.BotPreferences.isAllowedTargetPackage("com.block.juggle", "com.mygame.puzzle", selfPkg))
    }

    @Test
    fun guardStateHolder_autoPausesOnLeaveGameOrScreenOff() {
        com.example.bot.GuardStateHolder.configure("com.aistudio.blocksolver.kvwqnz", "")
        com.example.bot.GuardStateHolder.updateForegroundPackage("com.block.juggle")
        com.example.bot.GuardStateHolder.updateScreenOn(true)
        com.example.bot.GuardStateHolder.updateAccessibilityEnabled(true)
        com.example.bot.GuardStateHolder.updateBotRunState(com.example.bot.BotRunState.RUNNING)

        assertTrue(com.example.bot.GuardStateHolder.snapshot.value.isGameInForeground)

        // Exiting to launcher immediately flips bot to PAUSED
        com.example.bot.GuardStateHolder.updateForegroundPackage("com.google.android.apps.nexuslauncher")
        assertEquals(com.example.bot.BotRunState.PAUSED, com.example.bot.GuardStateHolder.snapshot.value.botRunState)

        // Screen off immediately flips running bot to PAUSED
        com.example.bot.GuardStateHolder.updateForegroundPackage("com.block.juggle")
        com.example.bot.GuardStateHolder.updateBotRunState(com.example.bot.BotRunState.RUNNING)
        com.example.bot.GuardStateHolder.updateScreenOn(false)
        assertEquals(com.example.bot.BotRunState.PAUSED, com.example.bot.GuardStateHolder.snapshot.value.botRunState)
    }
}

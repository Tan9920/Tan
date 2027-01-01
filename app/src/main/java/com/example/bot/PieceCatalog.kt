package com.example.bot

import com.blockblast.bot.PieceInput
import kotlin.random.Random

data class StyledPiece(
    val input: PieceInput,
    val colorArgb: Long,
    val label: String,
)

/**
 * Standard Block Blast piece catalog (max 5x5) used for live in-app board auto-play
 * and instant testing of BotBrainV32 without requiring prohibited cross-app AccessibilityService.
 */
object PieceCatalog {
    data class Template(
        val name: String,
        val rows: List<String>,
        val colorArgb: Long,
        val weight: Int = 10,
    ) {
        fun toMatrix(): Array<ByteArray> = Array(rows.size) { r ->
            ByteArray(rows[r].length) { c -> if (rows[r][c] == '#') 1 else 0 }
        }
    }

    private val templates = listOf(
        // Singles & bars
        Template("1x1", listOf("#"), 0xFF38BDF8, 8),
        Template("1x2", listOf("##"), 0xFF22D3EE, 12),
        Template("2x1", listOf("#", "#"), 0xFF22D3EE, 12),
        Template("1x3", listOf("###"), 0xFF3B82F6, 14),
        Template("3x1", listOf("#", "#", "#"), 0xFF3B82F6, 14),
        Template("1x4", listOf("####"), 0xFF6366F1, 10),
        Template("4x1", listOf("#", "#", "#", "#"), 0xFF6366F1, 10),
        Template("1x5", listOf("#####"), 0xFF8B5CF6, 7),
        Template("5x1", listOf("#", "#", "#", "#", "#"), 0xFF8B5CF6, 7),

        // Squares & rectangles
        Template("2x2", listOf("##", "##"), 0xFF10B981, 16),
        Template("2x3", listOf("###", "###"), 0xFF14B8A6, 9),
        Template("3x2", listOf("##", "##", "##"), 0xFF14B8A6, 9),
        Template("3x3", listOf("###", "###", "###"), 0xFFEF4444, 7),

        // L & corner shapes
        Template("L2-a", listOf("#.", "##"), 0xFFF59E0B, 11),
        Template("L2-b", listOf(".#", "##"), 0xFFF59E0B, 11),
        Template("L2-c", listOf("##", "#."), 0xFFF59E0B, 11),
        Template("L2-d", listOf("##", ".#"), 0xFFF59E0B, 11),

        Template("L3-a", listOf("#..", "#..", "###"), 0xFFFB923C, 8),
        Template("L3-b", listOf("..#", "..#", "###"), 0xFFFB923C, 8),
        Template("L3-c", listOf("###", "#..", "#.."), 0xFFFB923C, 8),
        Template("L3-d", listOf("###", "..#", "..#"), 0xFFFB923C, 8),

        // T, S, Z
        Template("T-u", listOf(".#.", "###"), 0xFFEC4899, 10),
        Template("T-d", listOf("###", ".#."), 0xFFEC4899, 10),
        Template("S-h", listOf(".##", "##."), 0xFFA3E635, 9),
        Template("Z-h", listOf("##.", ".##"), 0xFFF43F5E, 9),
        Template("J-s", listOf("#..", "###"), 0xFFFBBF24, 10),
        Template("L-s", listOf("..#", "###"), 0xFFFBBF24, 10),
        Template("Diag-2", listOf("#.", ".#"), 0xFF2DD4BF, 4),
    )

    private val totalWeight = templates.sumOf { it.weight }

    fun drawTray(rng: Random = Random.Default): List<StyledPiece> {
        return List(3) { slot ->
            val pick = weightedPick(rng)
            StyledPiece(
                input = PieceInput(
                    slotIndex = slot,
                    matrix = pick.toMatrix(),
                ),
                colorArgb = pick.colorArgb,
                label = pick.name,
            )
        }
    }

    private fun weightedPick(rng: Random): Template {
        var r = rng.nextInt(totalWeight)
        for (t in templates) {
            r -= t.weight
            if (r < 0) return t
        }
        return templates.first()
    }
}

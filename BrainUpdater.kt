package com.example.bot

import com.blockblast.bot.BotBrainV32
import com.example.vision.NormalizedRect
import com.example.vision.VisionEngine
import org.json.JSONArray
import org.json.JSONObject

sealed class BrainUpdateResult {
    data class Success(
        val version: String,
        val updatedFields: List<String>,
        val skippedFields: List<String>,
        val dragMs: Long?,
        val delayNormalMs: Long?,
        val delayClearMs: Long?,
        val boardRect: NormalizedRect?,
    ) : BrainUpdateResult()

    data class Failure(val errorMessage: String) : BrainUpdateResult()
}

/**
 * Crash-proof live JSON hot-updater for BotBrainV32.
 * - Uses built-in org.json.JSONObject (zero extra dependencies, zero DCL/executable code).
 * - Only overrides fields that are present AND valid (exact lengths, finite numbers, nnStd > 1e-6).
 * - Leaves the currently running brain 100% untouched on any syntax error or invalid JSON.
 */
object BrainUpdater {

    fun applyJson(rawJson: String): BrainUpdateResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return BrainUpdateResult.Failure("Văn bản JSON đang trống.")
        }

        val root = try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            return BrainUpdateResult.Failure("JSON sai cú pháp — giữ nguyên não hiện tại.")
        }

        val updated = ArrayList<String>()
        val skipped = ArrayList<String>()

        var newVersion: String? = null
        var newWeights8: DoubleArray? = null
        var newAlpha: Double? = null
        var newNnMean: FloatArray? = null
        var newNnStd: FloatArray? = null
        var newNnYMean: Float? = null
        var newNnYStd: Float? = null
        var newNnB1: FloatArray? = null
        var newNnW2: FloatArray? = null
        var newNnB2: Float? = null
        var newNnW1: Array<FloatArray>? = null
        var newBoardRect: NormalizedRect? = null
        var newDragMs: Long? = null
        var newDelayNormalMs: Long? = null
        var newDelayClearMs: Long? = null
        var newDragXGain: Float? = null
        var newDragXOffset: Float? = null
        var newDragYGain: Float? = null
        var newDragHCoef: Float? = null
        var newDragYLiftCells: Float? = null

        // 1. brainVersion
        val verKey = listOf("brainVersion", "version", "name").firstOrNull { root.has(it) && !root.isNull(it) }
        if (verKey != null) {
            val v = root.optString(verKey, "").trim()
            if (v.isNotEmpty()) {
                newVersion = v.take(64)
                updated.add("brainVersion")
            } else {
                skipped.add("brainVersion")
            }
        }

        // 2. weights8 (Double[8])
        val w8Arr = firstJsonArray(root, "weights8", "w8")
        if (w8Arr != null) {
            val parsed = parseDoubleArray(w8Arr, 8)
            if (parsed != null) {
                newWeights8 = parsed
                updated.add("weights8")
            } else {
                skipped.add("weights8")
            }
        } else if (hasAnyKey(root, "weights8", "w8")) {
            skipped.add("weights8")
        }

        // 3. nnAlpha (Double clamped safely to 0.0..0.5)
        val alphaVal = firstFiniteDouble(root, "nnAlpha", "alpha")
        if (alphaVal != null) {
            newAlpha = alphaVal.coerceIn(0.0, 0.5)
            updated.add("nnAlpha")
        } else if (hasAnyKey(root, "nnAlpha", "alpha")) {
            skipped.add("nnAlpha")
        }

        // 4. nnMean (Float[24])
        val meanArr = firstJsonArray(root, "nnMean", "fMean", "mean")
        if (meanArr != null) {
            val parsed = parseFloatArray(meanArr, 24)
            if (parsed != null) {
                newNnMean = parsed
                updated.add("nnMean")
            } else {
                skipped.add("nnMean")
            }
        } else if (hasAnyKey(root, "nnMean", "fMean", "mean")) {
            skipped.add("nnMean")
        }

        // 5. nnStd (Float[24], ignore/skip entries <= 1e-6f to avoid division by zero)
        val stdArr = firstJsonArray(root, "nnStd", "fStd", "std")
        if (stdArr != null) {
            val parsed = parseFloatArray(stdArr, 24)
            if (parsed != null) {
                val safeStd = BotBrainV32.nnStd.copyOf()
                var changedAny = false
                for (i in 0 until 24) {
                    if (parsed[i] > 1e-6f) {
                        safeStd[i] = parsed[i]
                        changedAny = true
                    }
                }
                if (changedAny) {
                    newNnStd = safeStd
                    updated.add("nnStd")
                } else {
                    skipped.add("nnStd")
                }
            } else {
                skipped.add("nnStd")
            }
        } else if (hasAnyKey(root, "nnStd", "fStd", "std")) {
            skipped.add("nnStd")
        }

        // 6. nnYMean (Float)
        val yMeanVal = firstFiniteDouble(root, "nnYMean", "yMean")?.toFloat()
        if (yMeanVal != null && yMeanVal.isFinite()) {
            newNnYMean = yMeanVal
            updated.add("nnYMean")
        } else if (hasAnyKey(root, "nnYMean", "yMean")) {
            skipped.add("nnYMean")
        }

        // 7. nnYStd (Float > 1e-6f)
        val yStdVal = firstFiniteDouble(root, "nnYStd", "yStd")?.toFloat()
        if (yStdVal != null && yStdVal.isFinite() && yStdVal > 1e-6f) {
            newNnYStd = yStdVal
            updated.add("nnYStd")
        } else if (hasAnyKey(root, "nnYStd", "yStd")) {
            skipped.add("nnYStd")
        }

        // 8. nnB1 (Float[32])
        val b1Arr = firstJsonArray(root, "nnB1", "b1")
        if (b1Arr != null) {
            val parsed = parseFloatArray(b1Arr, 32)
            if (parsed != null) {
                newNnB1 = parsed
                updated.add("nnB1")
            } else {
                skipped.add("nnB1")
            }
        } else if (hasAnyKey(root, "nnB1", "b1")) {
            skipped.add("nnB1")
        }

        // 9. nnW2 (Float[32])
        val w2Arr = firstJsonArray(root, "nnW2", "w2")
        if (w2Arr != null) {
            val parsed = parseFloatArray(w2Arr, 32)
            if (parsed != null) {
                newNnW2 = parsed
                updated.add("nnW2")
            } else {
                skipped.add("nnW2")
            }
        } else if (hasAnyKey(root, "nnW2", "w2")) {
            skipped.add("nnW2")
        }

        // 10. nnB2 (Float)
        val b2Val = firstFiniteDouble(root, "nnB2", "b2")?.toFloat()
        if (b2Val != null && b2Val.isFinite()) {
            newNnB2 = b2Val
            updated.add("nnB2")
        } else if (hasAnyKey(root, "nnB2", "b2")) {
            skipped.add("nnB2")
        }

        // 11. nnW1 (Float[24][32])
        val w1Arr = firstJsonArray(root, "nnW1", "w1")
        if (w1Arr != null) {
            val parsed = parseFloatMatrix(w1Arr, 24, 32)
            if (parsed != null) {
                newNnW1 = parsed
                updated.add("nnW1")
            } else {
                skipped.add("nnW1")
            }
        } else if (hasAnyKey(root, "nnW1", "w1")) {
            skipped.add("nnW1")
        }

        // 12. Optional boardRect (4 floats: array [l,t,r,b] or object {left,top,right,bottom})
        if (root.has("boardRect") && !root.isNull("boardRect")) {
            val parsedRect = parseBoardRect(root.opt("boardRect"))
            if (parsedRect != null) {
                newBoardRect = parsedRect
                updated.add("boardRect")
            } else {
                skipped.add("boardRect")
            }
        }

        // 13. Optional timing values
        val dragVal = firstFiniteLong(root, "dragMs", "swipeDurationMs")
        if (dragVal != null) {
            newDragMs = dragVal.coerceIn(40L, 300L)
            updated.add("dragMs")
        } else if (hasAnyKey(root, "dragMs", "swipeDurationMs")) {
            skipped.add("dragMs")
        }

        val normalVal = firstFiniteLong(root, "delayNormalMs", "normalDelayMs")
        if (normalVal != null) {
            newDelayNormalMs = normalVal.coerceIn(40L, 600L)
            updated.add("delayNormalMs")
        } else if (hasAnyKey(root, "delayNormalMs", "normalDelayMs")) {
            skipped.add("delayNormalMs")
        }

        val clearVal = firstFiniteLong(root, "delayClearMs", "clearDelayMs")
        if (clearVal != null) {
            newDelayClearMs = clearVal.coerceIn(100L, 800L)
            updated.add("delayClearMs")
        } else if (hasAnyKey(root, "delayClearMs", "clearDelayMs")) {
            skipped.add("delayClearMs")
        }

        // 14. Optional OPPO Reno5 drag calibration parameters
        firstFiniteDouble(root, "dragXGain")?.toFloat()?.let { v ->
            if (v in 0.90f..1.90f) { newDragXGain = v; updated.add("dragXGain") } else skipped.add("dragXGain")
        }
        firstFiniteDouble(root, "dragXOffset")?.toFloat()?.let { v ->
            if (v in -1.0f..1.0f) { newDragXOffset = v; updated.add("dragXOffset") } else skipped.add("dragXOffset")
        }
        firstFiniteDouble(root, "dragYGain")?.toFloat()?.let { v ->
            if (v in 0.75f..1.45f) { newDragYGain = v; updated.add("dragYGain") } else skipped.add("dragYGain")
        }
        firstFiniteDouble(root, "dragHCoef")?.toFloat()?.let { v ->
            if (v in -0.80f..0.80f) { newDragHCoef = v; updated.add("dragHCoef") } else skipped.add("dragHCoef")
        }
        firstFiniteDouble(root, "dragYLiftCells")?.toFloat()?.let { v ->
            if (v in 1.20f..5.20f) { newDragYLiftCells = v; updated.add("dragYLiftCells") } else skipped.add("dragYLiftCells")
        }

        if (updated.isEmpty()) {
            return BrainUpdateResult.Failure(
                if (skipped.isNotEmpty()) {
                    "Không có trường hợp lệ nào (bỏ qua: ${skipped.joinToString(", ")})."
                } else {
                    "JSON không chứa thông số não nào được hỗ trợ."
                }
            )
        }

        // Apply all validated updates safely onto BotBrainV32 @Volatile state
        synchronized(BotBrainV32) {
            newVersion?.let { BotBrainV32.brainVersion = it }
            newWeights8?.let { BotBrainV32.weights8 = it }
            newAlpha?.let { BotBrainV32.nnAlpha = it }
            newNnMean?.let { BotBrainV32.nnMean = it }
            newNnStd?.let { BotBrainV32.nnStd = it }
            newNnYMean?.let { BotBrainV32.nnYMean = it }
            newNnYStd?.let { BotBrainV32.nnYStd = it }
            newNnB1?.let { BotBrainV32.nnB1 = it }
            newNnW2?.let { BotBrainV32.nnW2 = it }
            newNnB2?.let { BotBrainV32.nnB2 = it }
            newNnW1?.let { BotBrainV32.nnW1 = it }
            newBoardRect?.let {
                BotBrainV32.boardRect = floatArrayOf(it.left, it.top, it.right, it.bottom)
                VisionEngine.activeBoardRect = it
            }
            newDragMs?.let { BotBrainV32.dragMs = it }
            newDelayNormalMs?.let { BotBrainV32.delayNormalMs = it }
            newDelayClearMs?.let { BotBrainV32.delayClearMs = it }
            newDragXGain?.let { BotBrainV32.dragXGain = it }
            newDragXOffset?.let { BotBrainV32.dragXOffset = it }
            newDragYGain?.let { BotBrainV32.dragYGain = it }
            newDragHCoef?.let { BotBrainV32.dragHCoef = it }
            newDragYLiftCells?.let { BotBrainV32.dragYLiftCells = it }
        }

        return BrainUpdateResult.Success(
            version = BotBrainV32.brainVersion,
            updatedFields = updated,
            skippedFields = skipped,
            dragMs = newDragMs,
            delayNormalMs = newDelayNormalMs,
            delayClearMs = newDelayClearMs,
            boardRect = newBoardRect,
        )
    }

    fun resetToDefault() {
        BotBrainV32.resetToDefault()
        VisionEngine.activeBoardRect = VisionEngine.DEFAULT_BOARD_RECT
    }

    private fun hasAnyKey(obj: JSONObject, vararg keys: String): Boolean {
        return keys.any { obj.has(it) }
    }

    private fun firstJsonArray(obj: JSONObject, vararg keys: String): JSONArray? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val arr = obj.optJSONArray(k)
                if (arr != null) return arr
            }
        }
        return null
    }

    private fun firstFiniteDouble(obj: JSONObject, vararg keys: String): Double? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val raw = obj.opt(k)
                if (raw is Number) {
                    val v = raw.toDouble()
                    if (v.isFinite()) return v
                } else if (raw is String) {
                    val v = raw.toDoubleOrNull()
                    if (v != null && v.isFinite()) return v
                }
                return null
            }
        }
        return null
    }

    private fun firstFiniteLong(obj: JSONObject, vararg keys: String): Long? {
        val d = firstFiniteDouble(obj, *keys) ?: return null
        return d.toLong()
    }

    private fun parseDoubleArray(arr: JSONArray, expectedLen: Int): DoubleArray? {
        if (arr.length() != expectedLen) return null
        val out = DoubleArray(expectedLen)
        for (i in 0 until expectedLen) {
            val raw = arr.opt(i)
            val v = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull() ?: return null
                else -> return null
            }
            if (!v.isFinite()) return null
            out[i] = v
        }
        return out
    }

    private fun parseFloatArray(arr: JSONArray, expectedLen: Int): FloatArray? {
        if (arr.length() != expectedLen) return null
        val out = FloatArray(expectedLen)
        for (i in 0 until expectedLen) {
            val raw = arr.opt(i)
            val d = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull() ?: return null
                else -> return null
            }
            if (!d.isFinite()) return null
            val f = d.toFloat()
            if (!f.isFinite()) return null
            out[i] = f
        }
        return out
    }

    private fun parseFloatMatrix(arr: JSONArray, rows: Int, cols: Int): Array<FloatArray>? {
        if (arr.length() != rows) return null
        val out = Array(rows) { FloatArray(cols) }
        for (r in 0 until rows) {
            val rowArr = arr.optJSONArray(r) ?: return null
            val parsedRow = parseFloatArray(rowArr, cols) ?: return null
            out[r] = parsedRow
        }
        return out
    }

    private fun parseBoardRect(raw: Any?): NormalizedRect? {
        val l: Float
        val t: Float
        val r: Float
        val b: Float
        when (raw) {
            is JSONArray -> {
                val arr = parseFloatArray(raw, 4) ?: return null
                l = arr[0]; t = arr[1]; r = arr[2]; b = arr[3]
            }
            is JSONObject -> {
                val lf = firstFiniteDouble(raw, "left")?.toFloat() ?: return null
                val tf = firstFiniteDouble(raw, "top")?.toFloat() ?: return null
                val rf = firstFiniteDouble(raw, "right")?.toFloat() ?: return null
                val bf = firstFiniteDouble(raw, "bottom")?.toFloat() ?: return null
                l = lf; t = tf; r = rf; b = bf
            }
            else -> return null
        }
        if (l < 0f || t < 0f || r > 1f || b > 1f || r <= l + 0.1f || b <= t + 0.1f) {
            return null
        }
        return NormalizedRect(l, t, r, b)
    }
}

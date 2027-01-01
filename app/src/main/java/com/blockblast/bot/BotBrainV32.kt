package com.blockblast.bot

import kotlin.math.max
import kotlin.math.min

/**
 * Block Blast Bot v32.0 CHAMPION — Pure Kotlin Bitboard Brain (Zero C/NDK needed!).
 * Ready to drop directly into Google AI Studio -> "Build an Android app" (Kotlin + Jetpack Compose).
 *
 * Embedded pre-trained intelligence (trained offline in C -O3):
 *  - 30K 4-regime CEM weights: [0.836, 1.050, 0.780, 0.880, 1.079, 0.780, 0.799, 1.167]
 *  - Neural Value Net 24 -> 32 -> 1 ReLU MLP (Val R^2 = 0.8934)
 *  - Proven optimal neural blend: alpha = 0.15 (40-seed 4-regime ablation winner, FIT = 3225)
 *  - Supports safe live hot-updating via @Volatile parameters without reinstalling APK.
 */
data class PieceInput(
    val slotIndex: Int,
    val matrix: Array<ByteArray>,
    val centerX: Float = 0f,
    val centerY: Float = 0f,
) {
    val h: Int get() = matrix.size
    val w: Int get() = if (matrix.isNotEmpty()) matrix[0].size else 0
}

data class MoveStep(
    val pieceIndex: Int,
    val row: Int,
    val col: Int,
    val clears: Int,
)

data class BestPlan(
    val steps: List<MoveStep>,
    val score: Double,
    val expectedFilled: Int,
)

object BotBrainV32 {
    const val VERSION = "v33.0 PRO-SHIELD (Kotlin CRN-MC)"
    const val DEFAULT_VERSION_LABEL = "v33.0 PRO-SHIELD"
    const val NN_ALPHA = 0.15

    // Immutable baseline v32.0 CHAMPION defaults (preserved intact for instant reset)
    val DEFAULT_WEIGHTS_8 = doubleArrayOf(
        0.836, 1.050, 0.780, 0.880, 1.079, 0.780, 0.799, 1.167
    )

    private val ROW_MASKS = LongArray(8) { r -> 0xFFL shl (r * 8) }
    private val COL_MASKS = LongArray(8) { c -> 0x0101010101010101L shl c }
    private const val NOT_RIGHT = 0x7F7F7F7F7F7F7F7FL
    private val NOT_LEFT = 0xFEFEFEFEFEFEFEFEUL.toLong()
    private const val CENTER_MASK = 0x00003C3C3C3C0000L

    // Exact pre-trained 24->32->1 MLP baseline weights from v32.0 CHAMPION
    private val DEFAULT_NN_F_MEAN = floatArrayOf(15.395469f, 0.033906f, 1.219531f, 0.143281f, 8.280625f, 0.238437f, 0.726250f, 0.000000f, 9.132656f, 3.553437f, 2.952031f, 2.951250f, 0.994844f, 0.995156f, 0.999531f, 14.052812f, 16.282031f, 7.189531f, 4.252344f, 0.138125f, 26.203750f, 2.811389f, 2.646077f, 3.483125f)
    private val DEFAULT_NN_F_STD = floatArrayOf(5.425577f, 0.209031f, 0.526272f, 0.589440f, 2.950371f, 0.470396f, 0.712214f, 0.000100f, 5.607366f, 0.969353f, 0.291085f, 0.296013f, 0.071622f, 0.069428f, 0.021646f, 5.807271f, 6.176694f, 3.958715f, 2.479587f, 0.621477f, 17.749640f, 1.730439f, 1.691851f, 2.406118f)
    private const val DEFAULT_NN_Y_MEAN = 355.646142f
    private const val DEFAULT_NN_Y_STD = 56.817619f
    private val DEFAULT_NN_B1 = floatArrayOf(-0.126941f, 0.067500f, -0.102902f, -0.021014f, -0.203634f, 0.174886f, -0.211551f, -0.409485f, -0.894339f, -1.083652f, -0.096426f, 0.067102f, -1.975974f, 0.081634f, -0.272003f, -1.068200f, -1.082088f, -0.112415f, -0.156994f, 0.467833f, -0.712427f, 0.167192f, 0.059574f, 0.027941f, -0.162983f, -0.098254f, 0.027538f, -0.040607f, -0.678081f, 0.134905f, -0.230580f, -0.404120f)
    private val DEFAULT_NN_W2 = floatArrayOf(0.254214f, 0.117617f, 0.121142f, 0.103441f, 0.162626f, -0.200311f, -0.121363f, -0.148458f, -0.364664f, -0.449899f, -0.164184f, 0.190673f, -1.625107f, 0.112676f, 0.218885f, -0.468457f, -0.196752f, -0.113948f, -0.175496f, 0.119906f, -0.189826f, 0.232393f, 0.118771f, -0.191518f, -0.250721f, 0.184193f, 0.120543f, -0.151292f, -0.201802f, 0.167197f, -0.081679f, -0.139248f)
    private const val DEFAULT_NN_B2 = 0.112901f
    private val DEFAULT_NN_W1: Array<FloatArray> = arrayOf(
        floatArrayOf(0.054626f, -0.008348f, 0.434917f, -0.075777f, 0.034354f, 0.177170f, 0.073805f, 0.201333f, -0.010992f, -0.126876f, 0.110361f, 0.003141f, 0.112965f, 0.304218f, 0.153887f, -0.210797f, -0.160216f, -0.158755f, 0.084290f, 0.083660f, -0.243055f, -0.085082f, -0.093243f, 0.608408f, -0.021520f, 0.299083f, -0.054700f, -0.149687f, 0.056853f, -0.131851f, 0.081252f, -0.093039f),
        floatArrayOf(-0.069930f, -0.478972f, 0.121850f, -0.181231f, -0.205030f, 0.231886f, -0.156456f, 0.208620f, 0.105079f, -0.051376f, -0.282152f, 0.271735f, -0.009380f, 0.132652f, -0.162601f, 0.007955f, -0.113320f, 0.408614f, 0.051161f, -0.148463f, -0.499538f, -0.013814f, 0.296112f, -0.563183f, 0.121940f, -0.243782f, -0.192312f, 0.061970f, -0.083188f, 0.225590f, -0.172810f, -0.169200f),
        floatArrayOf(-0.073570f, 0.782183f, -0.235388f, -0.144141f, 0.324575f, 0.174998f, -0.197886f, -0.090355f, 0.245856f, 0.174902f, 0.460495f, -0.018645f, -0.021777f, 0.054060f, -0.286611f, -0.164139f, -0.058909f, -0.175044f, 0.062096f, 0.004944f, 0.366069f, -0.009116f, -0.321622f, -0.022266f, -0.207005f, 0.146146f, 0.331836f, -0.017482f, 0.058600f, 0.094695f, -0.151748f, 0.158103f),
        floatArrayOf(-0.150947f, 0.129931f, -0.373501f, 0.112345f, 0.051669f, 0.036043f, 0.320760f, 0.015023f, -0.353983f, 0.005732f, 0.022749f, 0.068249f, 0.038003f, -0.161021f, -0.276551f, 0.099773f, 0.067744f, -0.265298f, -0.564855f, -0.115081f, -0.021124f, -0.033940f, 0.163071f, -0.267454f, 0.141436f, 0.160181f, -0.622679f, 0.083003f, 0.122167f, 0.128261f, 0.281243f, -0.305196f),
        floatArrayOf(0.079789f, -0.259306f, 0.049385f, -0.315736f, 0.198897f, -0.204862f, 0.087827f, 0.026395f, -0.081434f, 0.104123f, -0.129586f, 0.079810f, 0.016253f, -0.249886f, 0.273570f, -0.033411f, -0.008941f, 0.114013f, 0.435353f, -0.149682f, 0.237394f, 0.209718f, 0.001695f, -0.184124f, 0.070452f, 0.126533f, -0.258771f, -0.189517f, 0.318839f, -0.154482f, 0.440886f, 0.199466f),
        floatArrayOf(0.130643f, -0.124432f, -0.396139f, 0.287700f, 0.275539f, -0.445102f, 0.436926f, 0.475859f, 0.360410f, 0.340530f, -0.001120f, -0.160954f, -0.008100f, 0.257514f, 0.652238f, 0.088337f, 0.126268f, -0.017694f, 0.081119f, -0.144047f, -0.249827f, -0.443499f, -0.085663f, -0.126755f, -0.164053f, -0.838267f, -0.258470f, 0.040106f, -0.147505f, -0.095931f, -0.265942f, 0.438719f),
        floatArrayOf(-0.119820f, -0.425697f, 0.135443f, 0.499090f, 0.119617f, 0.122265f, 0.116039f, -0.155852f, -0.184277f, 0.035801f, -0.616918f, -0.370862f, -0.049435f, -0.272967f, -0.168486f, 0.291942f, -0.060033f, 0.168018f, -0.050099f, -0.618715f, 0.244441f, 0.152960f, 0.173015f, -0.337986f, -0.406181f, -0.576879f, -0.464377f, -0.187149f, 0.034738f, 0.149417f, 0.469444f, 0.261554f),
        floatArrayOf(0.000000f, -0.000000f, -0.000000f, -0.000000f, 0.000000f, -0.000000f, -0.000000f, 0.000000f, 0.000000f, -0.000000f, -0.000000f, -0.000000f, -0.000000f, 0.000000f, -0.000000f, 0.000000f, 0.000000f, 0.000000f, 0.000000f, 0.000000f, -0.000000f, 0.000000f, 0.000000f, 0.000000f, -0.000000f, 0.000000f, -0.000000f, 0.000000f, -0.000000f, 0.000000f, 0.000000f, 0.000000f),
        floatArrayOf(0.302971f, 0.366691f, -0.083496f, 0.599810f, -0.217674f, 0.351458f, 0.051137f, -0.445944f, -0.825463f, -0.536806f, 0.319410f, 0.052931f, -0.022857f, -0.040920f, 0.011239f, -0.027036f, 0.558723f, -0.000362f, -0.395066f, -0.294015f, -0.249398f, 0.401816f, 0.562679f, 0.322747f, -0.665542f, 0.058147f, 0.307338f, 0.217138f, -0.269555f, 0.131053f, 0.024320f, -0.340107f),
        floatArrayOf(0.014234f, -0.310698f, 0.106929f, 0.258673f, -0.028092f, 0.395076f, -0.047288f, -0.341939f, 0.180111f, 0.063497f, 0.011006f, 0.176408f, -0.058694f, 0.416139f, -0.121349f, -0.032136f, -0.132192f, -0.296871f, -0.042774f, 0.186737f, 0.345639f, 0.127820f, 0.018357f, 0.216334f, 0.170629f, -0.221808f, -0.080491f, 0.403257f, -0.285032f, 0.044549f, -0.343318f, -0.326211f),
        floatArrayOf(0.175542f, 0.192349f, 0.125940f, 0.081860f, -0.005204f, -0.025950f, 0.249370f, -0.023004f, 0.085348f, 0.089368f, 0.249331f, -0.193514f, 0.014017f, 0.084241f, 0.001870f, -0.003143f, -0.219719f, 0.404830f, -0.318580f, 0.108850f, -0.252786f, -0.255094f, -0.214023f, 0.077611f, -0.230015f, 0.246172f, -0.099984f, 0.076694f, -0.231304f, 0.263101f, 0.322316f, 0.366642f),
        floatArrayOf(-0.040879f, -0.190124f, -0.138192f, -0.257122f, -0.469501f, 0.046901f, -0.117929f, -0.494126f, -0.061801f, -0.093119f, -0.023880f, 0.047846f, 0.014451f, -0.018089f, -0.121530f, 0.003966f, -0.047831f, 0.161969f, 0.162664f, 0.555450f, -0.151453f, 0.353026f, 0.132734f, -0.178050f, 0.294133f, -0.312284f, 0.178144f, 0.322982f, 0.043732f, 0.552048f, -0.125432f, -0.483928f),
        floatArrayOf(-0.348023f, 0.034482f, 0.259074f, -0.382146f, 0.134203f, 0.463960f, -0.172180f, 0.109679f, 0.225500f, 0.174017f, -0.309002f, -0.107997f, 0.038837f, -0.328758f, 0.156470f, -0.210618f, 0.303732f, 0.154429f, -0.240971f, -0.335346f, -0.444622f, -0.138918f, 0.117723f, 0.345251f, -0.302723f, -0.007437f, 0.020471f, 0.049151f, -0.116644f, 0.227319f, -0.150041f, 0.017583f),
        floatArrayOf(0.083241f, 0.081747f, -0.264609f, -0.193865f, -0.236163f, -0.125413f, 0.271931f, 0.439076f, -0.050335f, -0.153817f, -0.071565f, 0.118848f, 0.056908f, 0.243218f, -0.092309f, -0.222677f, -0.081036f, -0.202752f, 0.006682f, -0.281891f, 0.154272f, -0.123732f, -0.316213f, -0.218424f, 0.068817f, 0.053864f, 0.291953f, 0.129260f, -0.084322f, -0.054610f, 0.569148f, 0.218879f),
        floatArrayOf(-0.060006f, -0.199746f, -0.032859f, -0.185325f, -0.174065f, 0.052710f, 0.073356f, -0.113553f, 0.041241f, 0.073960f, 0.052148f, 0.066805f, -0.017346f, -0.023677f, 0.078220f, -0.204454f, -0.015445f, -0.032943f, 0.124445f, 0.047456f, 0.058643f, -0.056479f, 0.088601f, -0.339905f, 0.073267f, -0.042545f, -0.365552f, -0.065180f, 0.233964f, -0.004185f, -0.406710f, -0.009173f),
        floatArrayOf(0.328102f, -0.380271f, -0.185033f, 0.027095f, -0.132969f, 0.335041f, 0.356879f, -0.299905f, 0.207593f, 0.157924f, -0.226452f, -0.020989f, -0.034467f, 0.064266f, 0.108395f, -0.025383f, -0.084981f, 0.170492f, 0.420191f, -0.041156f, -0.019491f, 0.450555f, -0.205165f, 0.151605f, -0.320340f, -0.518132f, -0.250686f, -0.430531f, 0.477224f, -0.145511f, -0.164637f, -0.098356f),
        floatArrayOf(0.028328f, 0.066050f, -0.028694f, 0.040927f, -0.333049f, -0.035072f, -0.419338f, 0.431926f, -0.066158f, 0.199609f, -0.032170f, 0.257900f, -0.089045f, 0.519881f, -0.111091f, 0.040209f, -0.598467f, -0.342040f, 0.341541f, 0.094630f, -0.247140f, -0.170641f, 0.177569f, 0.354385f, 0.309571f, -0.106367f, 0.059708f, 0.174428f, 0.127399f, -0.210009f, -0.060958f, -0.260400f),
        floatArrayOf(-0.235970f, -0.029037f, -0.251161f, 0.144087f, 0.011771f, 0.170661f, -0.074624f, -0.182951f, -0.409271f, 0.057138f, 0.381236f, -0.178784f, -0.031026f, 0.442609f, -0.227316f, 0.060183f, 0.123730f, 0.259899f, -0.203316f, 0.349393f, -0.573191f, -0.102061f, 0.335396f, -0.494198f, 0.003361f, -0.017699f, 0.062774f, 0.357018f, 0.018067f, 0.092430f, 0.625109f, -0.348715f),
        floatArrayOf(0.026023f, -0.162881f, -0.097853f, 0.072222f, -0.125723f, -0.363297f, -0.107770f, 0.090222f, -0.127956f, -0.232667f, 0.107278f, -0.065587f, -0.011375f, -0.028491f, 0.421981f, -0.021822f, 0.054432f, 0.278130f, 0.046293f, -0.178172f, -0.185803f, -0.094965f, -0.197298f, -0.106613f, 0.119309f, 0.196637f, 0.025090f, 0.053583f, 0.222456f, -0.197367f, -0.204787f, 0.491808f),
        floatArrayOf(0.000058f, 0.193621f, 0.043423f, -0.388957f, 0.190298f, 0.340153f, 0.170777f, 0.088305f, 0.425245f, -0.328684f, -0.354176f, 0.414849f, -0.056841f, -0.212741f, 0.186556f, 0.050063f, 0.314600f, -0.524682f, -0.333627f, -0.025533f, -0.012521f, -0.310691f, 0.142446f, 0.588116f, 0.217285f, -0.075334f, 0.388083f, 0.251170f, 0.521571f, -0.175487f, 0.101766f, -0.314273f),
        floatArrayOf(0.570710f, 0.104315f, 0.383083f, 0.231699f, -0.008612f, -0.419290f, -0.867224f, -0.281189f, 0.068601f, -0.003525f, -0.089561f, 0.107829f, -1.610088f, 0.531082f, 0.097262f, -0.920759f, -0.472564f, 0.039983f, 0.151403f, 0.142674f, -0.396991f, -0.008331f, 0.636095f, 0.121653f, -0.254414f, 0.304526f, 0.363542f, -0.260282f, -0.757644f, 0.301786f, 0.342725f, -0.387698f),
        floatArrayOf(-0.130395f, 0.353076f, 0.031415f, 0.234633f, 0.026233f, 0.279916f, -0.113765f, -0.512590f, 0.085584f, -0.620536f, 0.464556f, -0.027677f, 0.050412f, -0.088212f, -0.159291f, -0.137223f, 0.069813f, -0.094258f, -0.131120f, 0.016867f, 0.198665f, -0.045310f, 0.165918f, 0.172322f, 0.282088f, -0.003463f, 0.214471f, -0.549598f, 0.430372f, 0.203477f, -0.222440f, -0.198862f),
        floatArrayOf(0.305648f, -0.471219f, 0.034181f, 0.292847f, -0.046869f, -0.032849f, 0.088364f, -0.488316f, -0.016043f, -0.528156f, -0.170088f, -0.159202f, 0.027919f, -0.363925f, -0.117614f, -0.051731f, -0.277201f, 0.424198f, 0.298386f, 0.539907f, -0.235417f, -0.052386f, -0.154132f, 0.351018f, -0.140995f, -0.008414f, -0.001118f, 0.604821f, -0.331908f, 0.526458f, -0.313299f, 0.080185f),
        floatArrayOf(0.322256f, -0.133070f, -0.657139f, 0.265106f, 0.379005f, 0.226375f, 0.085722f, -0.061719f, 0.006951f, 0.163126f, 0.054022f, -0.069681f, -0.014769f, 0.199974f, -0.186801f, -0.064787f, -0.192060f, 0.173752f, 0.384009f, -0.217323f, -0.196866f, 0.337477f, -0.026759f, -0.224470f, -0.331591f, 0.145133f, -0.481947f, 0.151317f, 0.201458f, -0.295302f, -0.088456f, 0.300396f)
    )

    // Hot-updatable @Volatile brain state (initialized to v32.0 CHAMPION defaults)
    @Volatile var brainVersion: String = DEFAULT_VERSION_LABEL
    @Volatile var weights8: DoubleArray = DEFAULT_WEIGHTS_8.copyOf()
    @Volatile var nnAlpha: Double = NN_ALPHA
    @Volatile var nnMean: FloatArray = DEFAULT_NN_F_MEAN.copyOf()
    @Volatile var nnStd: FloatArray = DEFAULT_NN_F_STD.copyOf()
    @Volatile var nnYMean: Float = DEFAULT_NN_Y_MEAN
    @Volatile var nnYStd: Float = DEFAULT_NN_Y_STD
    @Volatile var nnB1: FloatArray = DEFAULT_NN_B1.copyOf()
    @Volatile var nnW2: FloatArray = DEFAULT_NN_W2.copyOf()
    @Volatile var nnB2: Float = DEFAULT_NN_B2
    @Volatile var nnW1: Array<FloatArray> = Array(24) { i -> DEFAULT_NN_W1[i].copyOf() }

    /** Optional dynamic coordinate & timing defaults loaded from JSON brain updates. */
    @Volatile var boardRect: FloatArray = floatArrayOf(0.0519f, 0.2392f, 0.9472f, 0.6396f)
    @Volatile var dragMs: Long = 110L
    @Volatile var delayNormalMs: Long = 160L
    @Volatile var delayClearMs: Long = 360L

    /** OPPO Reno5 (1080x2400) drag-lift inverse calibration priors from Termux v32.0. */
    @Volatile var dragXGain: Float = 1.382f
    @Volatile var dragXOffset: Float = 0.021f
    @Volatile var dragYGain: Float = 1.167f
    @Volatile var dragHCoef: Float = 0.041f
    @Volatile var dragYLiftCells: Float = 3.100f

    fun predictFingerEnd(
        screenWidth: Int,
        screenHeight: Int,
        cellW: Float,
        cellH: Float,
        startX: Float,
        startY: Float,
        targetCenterX: Float,
        targetCenterY: Float,
        pieceH: Int,
        xNudgeCells: Float = 0f,
        yNudgeCells: Float = 0f,
    ): Pair<Float, Float> {
        val wantAdx = (targetCenterX - startX) / cellW
        val wantAdy = (targetCenterY - startY) / cellH
        val fdx = (wantAdx - dragXOffset) / dragXGain
        val fdy = (wantAdy - dragHCoef * pieceH + dragYLiftCells) / dragYGain
        val endX = (startX + (fdx + xNudgeCells) * cellW).coerceIn(10f, (screenWidth - 10).toFloat())
        val endY = (startY + (fdy + yNudgeCells) * cellH).coerceIn(10f, (screenHeight - 10).toFloat())
        return endX to endY
    }

    /**
     * Immediately restores all weights, MLP matrices, timings, coordinates, and version label
     * back to the built-in v32.0 CHAMPION defaults.
     */
    @Synchronized
    fun resetToDefault() {
        brainVersion = DEFAULT_VERSION_LABEL
        weights8 = DEFAULT_WEIGHTS_8.copyOf()
        nnAlpha = NN_ALPHA
        nnMean = DEFAULT_NN_F_MEAN.copyOf()
        nnStd = DEFAULT_NN_F_STD.copyOf()
        nnYMean = DEFAULT_NN_Y_MEAN
        nnYStd = DEFAULT_NN_Y_STD
        nnB1 = DEFAULT_NN_B1.copyOf()
        nnW2 = DEFAULT_NN_W2.copyOf()
        nnB2 = DEFAULT_NN_B2
        nnW1 = Array(24) { i -> DEFAULT_NN_W1[i].copyOf() }
        boardRect = floatArrayOf(0.0519f, 0.2392f, 0.9472f, 0.6396f)
        dragMs = 110L
        delayNormalMs = 160L
        delayClearMs = 360L
        dragXGain = 1.382f
        dragXOffset = 0.021f
        dragYGain = 1.167f
        dragHCoef = 0.041f
        dragYLiftCells = 3.100f
    }

    private val PERMS_3 = arrayOf(
        intArrayOf(0, 1, 2), intArrayOf(0, 2, 1),
        intArrayOf(1, 0, 2), intArrayOf(1, 2, 0),
        intArrayOf(2, 0, 1), intArrayOf(2, 1, 0),
    )
    private val PERMS_2 = arrayOf(intArrayOf(0, 1), intArrayOf(1, 0))
    private val PERMS_1 = arrayOf(intArrayOf(0))

    private data class Placement(val r: Int, val c: Int, val mask: Long)

    // Precompute all legal placements for a piece shape
    private fun compilePlacements(p: PieceInput): List<Placement> {
        val out = ArrayList<Placement>(36)
        val h = p.h
        val w = p.w
        if (h <= 0 || w <= 0 || h > 8 || w > 8) return out
        var base = 0L
        for (r in 0 until h) {
            for (c in 0 until w) {
                if (p.matrix[r][c].toInt() != 0) {
                    base = base or (1L shl (r * 8 + c))
                }
            }
        }
        if (base == 0L) return out
        for (r in 0..(8 - h)) {
            for (c in 0..(8 - w)) {
                out.add(Placement(r, c, base shl (r * 8 + c)))
            }
        }
        return out
    }

    private fun placeAndClear(board: Long, pieceMask: Long): LongArray {
        val b = board or pieceMask
        var clearMask = 0L
        var cleared = 0L
        for (i in 0 until 8) {
            val rm = ROW_MASKS[i]
            if ((b and rm) == rm) {
                clearMask = clearMask or rm
                cleared++
            }
            val cm = COL_MASKS[i]
            if ((b and cm) == cm) {
                clearMask = clearMask or cm
                cleared++
            }
        }
        return longArrayOf(b and clearMask.inv(), cleared)
    }

    private fun canFitRect(board: Long, h: Int, w: Int): Int {
        var rMask = 0L
        for (r in 0 until h) {
            for (c in 0 until w) rMask = rMask or (1L shl (r * 8 + c))
        }
        for (r in 0..(8 - h)) {
            for (c in 0..(8 - w)) {
                if ((board and (rMask shl (r * 8 + c))) == 0L) return 1
            }
        }
        return 0
    }

    private fun countFitRect(board: Long, h: Int, w: Int, cap: Int): Int {
        var rMask = 0L
        for (r in 0 until h) {
            for (c in 0 until w) rMask = rMask or (1L shl (r * 8 + c))
        }
        var cnt = 0
        for (r in 0..(8 - h)) {
            for (c in 0..(8 - w)) {
                if ((board and (rMask shl (r * 8 + c))) == 0L) {
                    cnt++
                    if (cnt >= cap) return cap
                }
            }
        }
        return cnt
    }

    private fun countHoles4(board: Long): Int {
        val empty = board.inv()
        val up = (board ushr 8) or 0xFF00000000000000UL.toLong()
        val dn = (board shl 8) or 0x00000000000000FFL
        val lt = ((board and NOT_RIGHT) shl 1) or 0x0101010101010101L
        val rt = ((board and NOT_LEFT) ushr 1) or 0x8080808080808080UL.toLong()
        return java.lang.Long.bitCount(empty and up and dn and lt and rt)
    }

    private fun emptyRegionStats(board: Long): IntArray {
        var unvisited = board.inv()
        var regions = 0
        var tiny = 0
        while (unvisited != 0L) {
            var frontier = unvisited and (-unvisited)
            var comp = 0L
            while (frontier != 0L) {
                comp = comp or frontier
                unvisited = unvisited and frontier.inv()
                val n1 = ((frontier shl 1) and 0xFEFEFEFEFEFEFEFEUL.toLong())
                val n2 = ((frontier ushr 1) and 0x7F7F7F7F7F7F7F7FL)
                val n3 = frontier shl 8
                val n4 = frontier ushr 8
                frontier = (n1 or n2 or n3 or n4) and unvisited
            }
            regions++
            val sz = java.lang.Long.bitCount(comp)
            if (sz <= 3) tiny += (4 - sz)
        }
        return intArrayOf(regions, tiny)
    }

    private fun countOpenLanes(board: Long): Int {
        var lanes = 0
        for (i in 0 until 8) {
            val r = (board ushr (i * 8)).toInt() and 0xFF
            var run = 0
            for (c in 0 until 8) {
                if (((r ushr c) and 1) == 0) {
                    run++
                    if (run == 5) { lanes++; break }
                } else run = 0
            }
            var crun = 0
            for (row in 0 until 8) {
                if (((board ushr (row * 8 + i)) and 1L) == 0L) {
                    crun++
                    if (crun == 5) { lanes++; break }
                } else crun = 0
            }
        }
        return lanes
    }

    private fun heartReadyScore(board: Long): Int {
        var sc = 0
        for (i in 0 until 8) {
            val rc = java.lang.Long.bitCount(board and ROW_MASKS[i])
            val cc = java.lang.Long.bitCount(board and COL_MASKS[i])
            if (rc == 7) sc += 3 else if (rc == 6) sc += 1
            if (cc == 7) sc += 3 else if (cc == 6) sc += 1
        }
        return sc
    }

    // Exact 24->32->1 ReLU MLP value predictor (<2us per board on Android ART)
    fun nnValueBoard(board: Long, msc: Int, combo: Int): Float {
        val fMean = nnMean
        val fStd = nnStd
        val b1 = nnB1
        val w1 = nnW1
        val w2 = nnW2
        val b2 = nnB2
        val yMean = nnYMean
        val yStd = nnYStd

        val filled = java.lang.Long.bitCount(board)
        val holes4 = countHoles4(board)
        val reg = emptyRegionStats(board)
        val lanes5 = countOpenLanes(board)
        var almost7 = 0
        var almost6 = 0
        var r7 = 0L
        var c7 = 0L
        var rSum = 0f; var rSq = 0f; var cSum = 0f; var cSq = 0f
        for (i in 0 until 8) {
            val rc = java.lang.Long.bitCount(board and ROW_MASKS[i])
            val cc = java.lang.Long.bitCount(board and COL_MASKS[i])
            if (rc == 7) { almost7++; r7 = r7 or ROW_MASKS[i] } else if (rc == 6) almost6++
            if (cc == 7) { almost7++; c7 = c7 or COL_MASKS[i] } else if (cc == 6) almost6++
            rSum += rc; rSq += rc * rc
            cSum += cc; cSq += cc * cc
        }
        val rVar = (rSq * 0.125f) - (rSum * 0.125f) * (rSum * 0.125f)
        val cVar = (cSq * 0.125f) - (cSum * 0.125f) * (cSum * 0.125f)
        val gcross = java.lang.Long.bitCount(board.inv() and r7 and c7)
        val hr = heartReadyScore(board)
        val fit33 = countFitRect(board, 3, 3, 4)
        val fit15 = countFitRect(board, 1, 5, 3)
        val fit51 = countFitRect(board, 5, 1, 3)
        val fit23 = canFitRect(board, 2, 3)
        val fit32 = canFitRect(board, 3, 2)
        val fit22 = canFitRect(board, 2, 2)
        val horiz = java.lang.Long.bitCount((board xor (board ushr 1)) and NOT_RIGHT)
        val vert = java.lang.Long.bitCount(board xor (board ushr 8))
        val edges = java.lang.Long.bitCount(board and COL_MASKS[0]) +
            java.lang.Long.bitCount(board and COL_MASKS[7]) +
            java.lang.Long.bitCount(board and ROW_MASKS[0]) +
            java.lang.Long.bitCount(board and ROW_MASKS[7])
        val cfill = java.lang.Long.bitCount(board and CENTER_MASK)
        val cornerFill = java.lang.Long.bitCount(board and 0xC3C300000000C3C3UL.toLong())

        val raw = floatArrayOf(
            filled.toFloat(), holes4.toFloat(), reg[0].toFloat(), reg[1].toFloat(),
            lanes5.toFloat(), almost7.toFloat(), almost6.toFloat(), gcross.toFloat(),
            hr.toFloat(), fit33.toFloat(), fit15.toFloat(), fit51.toFloat(),
            fit23.toFloat(), fit32.toFloat(), fit22.toFloat(), horiz.toFloat(),
            vert.toFloat(), edges.toFloat(), cfill.toFloat(), msc.toFloat(),
            min(combo, 120).toFloat(), rVar, cVar, cornerFill.toFloat()
        )
        val x = FloatArray(24) { i ->
            val denom = if (fStd[i] > 1e-6f) fStd[i] else 1f
            (raw[i] - fMean[i]) / denom
        }
        var out = b2
        for (j in 0 until 32) {
            var s = b1[j]
            for (i in 0 until 24) s += x[i] * w1[i][j]
            if (s > 0f) out += s * w2[j]
        }
        return out * yStd + yMean
    }

    // Canonical 27 shapes matching Termux C v32.0 MC_POOL_META exactly
    private val MC_SHAPES_MASK = longArrayOf(
        0x03L, 0x0101L, 0x07L, 0x010101L, 0x0303L,
        0x0FL, 0x01010101L, 0x1FL, 0x0101010101L, 0x0707L,
        0x030303L, 0x070707L, 0x01L,
        0x0301L, 0x0302L, 0x0103L, 0x0203L,
        0x070101L, 0x070404L, 0x010107L, 0x040407L,
        0x0702L, 0x0207L, 0x010301L, 0x020302L,
        0x0306L, 0x0603L
    )
    private val MC_SHAPES_H = intArrayOf(
        1,2,1,3,2, 1,4,1,5,2, 3,3,1, 2,2,2,2, 3,3,3,3, 2,2,3,3, 2,2
    )
    private val MC_SHAPES_W = intArrayOf(
        2,1,3,1,2, 4,1,5,1,3, 2,3,1, 2,2,2,2, 3,3,3,3, 3,3,2,2, 3,3
    )
    private val MC_CDF: DoubleArray = run {
        val w = doubleArrayOf(
            2.0,2.0,2.0,2.0,2.0, 1.0,1.0,1.0,1.0,1.0,
            1.0,1.0,1.0, 1.0,1.0,1.0,1.0, 1.0,1.0,1.0,1.0,
            1.0,1.0,1.0,1.0, 1.0,1.0
        )
        val sum = w.sum()
        var acc = 0.0
        DoubleArray(w.size) { i -> acc += w[i] / sum; if (i == w.lastIndex) 1.0 else acc }
    }

    private fun xorshift32(state: IntArray): Int {
        var x = state[0]
        if (x == 0) x = 0x9E3779B9.toInt()
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        state[0] = x
        return x
    }

    private fun sampleShapeCdf(r: Int): Int {
        val u = ((r and 0xFFFFFF).toDouble()) / 16777216.0
        var lo = 0
        var hi = MC_CDF.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (MC_CDF[mid] < u) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun mcBestPlace(board: Long, shapeIdx: Int, wantClear: Boolean): LongArray? {
        val shMask = MC_SHAPES_MASK[shapeIdx]
        val shH = MC_SHAPES_H[shapeIdx]
        val shW = MC_SHAPES_W[shapeIdx]
        var found = false
        var bestSc = -1e18
        var bestNb = board
        var bestClr = 0L
        for (r in 0..(8 - shH)) {
            val rm = shMask shl (r * 8)
            for (c in 0..(8 - shW)) {
                val pm = rm shl c
                if ((board and pm) == 0L) {
                    val res = placeAndClear(board, pm)
                    val nb = res[0]
                    val clr = res[1]
                    var sc = clr.toDouble() * (if (wantClear) 115.0 else 32.0) -
                        java.lang.Long.bitCount(nb).toDouble() * 1.90
                    val hTr = java.lang.Long.bitCount((nb xor (nb ushr 1)) and NOT_RIGHT)
                    val vTr = java.lang.Long.bitCount(nb xor (nb ushr 8))
                    sc -= (hTr + vTr).toDouble() * 0.48
                    if (wantClear && clr == 0L) {
                        for (i in 0 until 8) {
                            if (java.lang.Long.bitCount(nb and ROW_MASKS[i]) == 7) sc += 9.0
                            if (java.lang.Long.bitCount(nb and COL_MASKS[i]) == 7) sc += 9.0
                        }
                    }
                    if (sc > bestSc) {
                        bestSc = sc
                        bestNb = nb
                        bestClr = clr
                        found = true
                    }
                }
            }
        }
        return if (found) longArrayOf(bestNb, bestClr) else null
    }

    /**
     * Common Random Numbers (CRN) Monte Carlo next-tray lookahead (ported from Termux C v32.0).
     * Checks all 4 (or 6 in danger/high-combo) orderings so combo-preserving plans are scored accurately.
     */
    private fun evalNextTrayMcCrn(
        board: Long,
        msc: Int,
        combo: Int,
        trays: Array<IntArray>,
        nOrders: Int,
    ): Double {
        val nTrays = trays.size
        var survived = 0
        var keptCombo = 0
        var healthFillSum = 0
        val wantClear = msc <= 2

        for (t in 0 until nTrays) {
            val tr = trays[t]
            var ok = false
            var anyKeptAlive = false
            var bestEndFill = 64
            for (pass in 0 until nOrders) {
                if (ok && anyKeptAlive) break
                if (ok && !wantClear) break
                val perm = PERMS_3[pass]
                var b = board
                var lmsc = msc
                var alive = true
                var broken = false
                var cls = 0L
                for (k in 0 until 3) {
                    val needClr = wantClear && !broken && lmsc >= 1
                    val placed = mcBestPlace(b, tr[perm[k]], needClr)
                    if (placed == null) {
                        alive = false
                        break
                    }
                    b = placed[0]
                    val clr = placed[1]
                    if (clr > 0L) {
                        cls += clr
                        lmsc = 0
                    } else {
                        lmsc++
                        if (lmsc >= 3) broken = true
                    }
                }
                if (alive) {
                    val ef = java.lang.Long.bitCount(b)
                    if (!ok || ef < bestEndFill) bestEndFill = ef
                    ok = true
                    if (!broken && cls > 0L) anyKeptAlive = true
                }
            }
            if (ok) {
                survived++
                healthFillSum += bestEndFill
            }
            if (ok && anyKeptAlive) keptCombo++
        }

        val survRate = survived.toDouble() / nTrays
        val comboRate = keptCombo.toDouble() / nTrays
        val avgEndFill = if (survived > 0) healthFillSum.toDouble() / survived else 50.0
        val dropRate = if (combo >= 3) 1.0 - comboRate else 0.0
        val cCap = min(combo, 100).toDouble()
        val comboW = if (combo >= 3) 185.0 + cCap * 1.65 else 100.0
        val dropPen = dropRate * (if (combo >= 3) 78.0 + cCap * 1.05 else 0.0)
        val healthBonus = (30.0 - avgEndFill) * 1.25
        return survRate * 140.0 + comboRate * comboW - dropPen + healthBonus
    }

    private fun evalStepBonus(
        cleared: Int,
        msc: Int,
        combo: Int,
        filledBefore: Int,
        fit33Before: Boolean,
        wKeep: Double,
    ): Pair<Double, IntArray> {
        val danger = filledBefore >= 42 || (!fit33Before && filledBefore >= 34)
        var nextMsc: Int
        var nextCombo: Int
        var bonus = 0.0
        if (cleared > 0) {
            var multiPts = (cleared * cleared).toDouble() * 20.0
            if (msc <= 2) {
                nextCombo = combo + 1
                val urgency = if (msc == 2) 1.48 else if (msc == 1) 1.15 else 0.80
                val heartMult = (if (nextCombo >= 3) 1.0 + 0.040 * nextCombo else 1.0).coerceAtMost(2.4)
                var keepW = if (!danger) 175.0 else 108.0
                if (nextCombo == 3) keepW += 65.0
                val streakTerm = (nextCombo * 11.5).coerceAtMost(165.0)
                if (msc == 0 && filledBefore < 28 && cleared >= 2) multiPts *= 0.65
                bonus += (keepW + streakTerm) * urgency + multiPts * heartMult
            } else {
                nextCombo = 1
                bonus += 98.0 + multiPts
            }
            nextMsc = 0
        } else {
            if (msc == 2 && combo > 0) {
                nextCombo = 0
                nextMsc = 3
                val fullPen = (if (combo >= 3) 520.0 + combo * 19.0 else 220.0).coerceAtMost(2600.0)
                val damp = when {
                    filledBefore >= 46 -> 0.35
                    filledBefore >= 42 -> 0.55
                    !fit33Before && filledBefore >= 36 -> 0.62
                    filledBefore >= 36 -> 1.0 - (filledBefore - 36) * 0.05
                    else -> 1.0
                }
                bonus -= fullPen * damp
            } else {
                nextCombo = combo
                nextMsc = if (msc < 3) msc + 1 else 3
            }
        }
        return (bonus * wKeep) to intArrayOf(nextMsc, nextCombo)
    }

    /**
     * Exact v32.0/v33.0 terminal evaluation with aligned 8 weights:
     * w8 = [fill, holes, regions, lanes, heart_ready, keep_combo, fuel7, fit33]
     */
    private fun evalBoard(
        board: Long,
        msc: Int,
        combo: Int,
        w8: DoubleArray = weights8,
    ): Double {
        val wFill = w8[0]
        val wHoles = w8[1]
        val wReg = w8[2]
        val wLanes = w8[3]
        val wHr = w8[4]
        val wFuel7 = w8[6]
        val wFit33 = w8[7]
        val alpha = nnAlpha.coerceIn(0.0, 0.5)

        val filled = java.lang.Long.bitCount(board)
        val fit33Cnt = countFitRect(board, 3, 3, 4)
        val fit15Cnt = countFitRect(board, 1, 5, 3)
        val fit51Cnt = countFitRect(board, 5, 1, 3)
        val caution = filled >= 26
        val panic = filled >= 42 || (fit33Cnt == 0 && filled >= 34)

        var score = 0.0
        if (filled == 0) score += if (combo >= 10) 180.0 else 280.0
        val fillW = if (filled > 46) 12.8 else if (panic) 8.2 else if (caution) 4.8 else 2.6
        score -= filled * fillW * wFill

        val lanes5 = countOpenLanes(board)
        if (caution) {
            score += lanes5 * (if (panic) 9.0 else 4.6) * wLanes
            val cfill = java.lang.Long.bitCount(board and CENTER_MASK)
            if (cfill > 8) score -= (cfill - 8) * (if (panic) 5.6 else 2.8)
        } else if (lanes5 == 0) {
            score -= 22.0 * wLanes
        }

        val bufScale = if (panic) 0.60 else 1.0
        val streakScale = (1.0 + combo * 0.015).coerceAtMost(3.2)
        val bs = bufScale * streakScale
        score += when (msc) {
            0 -> 105.0 * bs
            1 -> 52.0 * bs
            2 -> -95.0 * bs
            else -> -160.0 * bs
        }

        val horiz = java.lang.Long.bitCount((board xor (board ushr 1)) and NOT_RIGHT)
        val vert = java.lang.Long.bitCount(board xor (board ushr 8))
        val edges = java.lang.Long.bitCount(board and COL_MASKS[0]) +
            java.lang.Long.bitCount(board and COL_MASKS[7]) +
            java.lang.Long.bitCount(board and ROW_MASKS[0]) +
            java.lang.Long.bitCount(board and ROW_MASKS[7])
        score -= (horiz + vert + edges) * 1.42

        val holes4 = countHoles4(board)
        score -= holes4 * 27.0 * wHoles

        val reg = emptyRegionStats(board)
        if (reg[0] > 1) score -= (reg[0] - 1) * 17.0 * wReg
        score -= reg[1] * 16.0 * wReg

        // Fuel Reserve + Golden Cross
        var almost7 = 0
        var almost6 = 0
        var r7Mask = 0L
        var c7Mask = 0L
        for (i in 0 until 8) {
            val rc = java.lang.Long.bitCount(board and ROW_MASKS[i])
            val cc = java.lang.Long.bitCount(board and COL_MASKS[i])
            if (rc == 7) { score += 19.0 * wFuel7; almost7++; r7Mask = r7Mask or ROW_MASKS[i] }
            else if (rc == 6) { score += 8.0 * wFuel7; almost6++ }
            if (cc == 7) { score += 19.0 * wFuel7; almost7++; c7Mask = c7Mask or COL_MASKS[i] }
            else if (cc == 6) { score += 8.0 * wFuel7; almost6++ }
        }
        if (almost7 >= 2) score += (almost7 - 1) * 12.0 * wFuel7
        if (combo >= 3 && filled < 32 && almost7 == 0 && almost6 == 0) score -= 36.0 * wFuel7
        val goldenCross = java.lang.Long.bitCount((board.inv()) and r7Mask and c7Mask)
        if (goldenCross > 0) score += goldenCross * 26.0 * wFuel7

        // Heart-ready combo defense
        val hr = heartReadyScore(board)
        val hrW = if (combo >= 3) 7.0 else 3.6
        score += hr * hrW * wHr
        if (combo >= 3 && msc >= 1 && hr == 0) score -= 58.0 * wHr

        // Space preservation (3x3, 1x5, 5x1, 2x3, 3x2, 2x2)
        score += if (fit33Cnt > 0) (if (panic) 78.0 else 34.0) * wFit33 + (fit33Cnt - 1) * 12.0 * wFit33
        else -(if (combo >= 3) 65.0 else 38.0) * wFit33
        if (fit15Cnt > 0) score += (if (panic) 36.0 else 17.0) * wFit33 + (fit15Cnt - 1) * 7.0 * wFit33
        if (fit51Cnt > 0) score += (if (panic) 36.0 else 17.0) * wFit33 + (fit51Cnt - 1) * 7.0 * wFit33
        if (canFitRect(board, 2, 3) != 0) score += 9.0
        if (canFitRect(board, 3, 2) != 0) score += 9.0
        if (canFitRect(board, 2, 2) != 0) score += 7.0

        score += combo * 1.6
        score += alpha * nnValueBoard(board, msc, combo).toDouble()
        return score
    }

    private class SearchCand(
        val quick: Double,
        val pl: Placement,
        val nb: Long,
        val clr: Int,
        val nMsc: Int,
        val nCombo: Int,
        val sb: Double,
    )

    private data class TopPlan(
        var score: Double,
        val board: Long,
        val msc: Int,
        val combo: Int,
        val steps: List<MoveStep>,
        val expectedFilled: Int,
    )

    private fun insertTopK(top: ArrayList<TopPlan>, cap: Int, cand: TopPlan) {
        for (existing in top) {
            if (existing.board == cand.board && existing.msc == cand.msc && existing.combo == cand.combo) {
                if (cand.score > existing.score) {
                    val idx = top.indexOf(existing)
                    top[idx] = cand
                }
                return
            }
        }
        if (top.size < cap) {
            top.add(cand)
        } else {
            var minIdx = 0
            for (i in 1 until top.size) {
                if (top[i].score < top[minIdx].score) minIdx = i
            }
            if (cand.score > top[minIdx].score) {
                top[minIdx] = cand
            }
        }
    }

    /**
     * v33.0 PRO-SHIELD solver:
     *  - Aligned w8[0..7] matching Termux C v32.0 CHAMPION exactly
     *  - Dynamic beam search (36/22/14 calm -> 56/32/18 danger/high-combo)
     *  - Top-K Common Random Numbers (CRN) Monte Carlo next-tray lookahead (16..28 trays x 4..6 orders)
     */
    fun solveBestPlan(
        boardMask: Long,
        pieces: List<PieceInput>,
        movesSinceClear: Int,
        comboStreak: Int,
        w8: DoubleArray = weights8,
    ): BestPlan? {
        val n = pieces.size
        if (n <= 0 || n > 3) return null
        val plLists = pieces.map { compilePlacements(it) }
        if (plLists.any { it.isEmpty() }) return null

        val initFill = java.lang.Long.bitCount(boardMask)
        val initFit33 = canFitRect(boardMask, 3, 3) != 0
        val highDefense = initFill >= 38 || !initFit33 || (comboStreak >= 15 && movesSinceClear >= 2)
        val midDefense = initFill >= 28 || (comboStreak >= 15 && movesSinceClear >= 1)

        val beams = when (n) {
            3 -> if (highDefense) intArrayOf(56, 32, 18) else if (midDefense) intArrayOf(44, 26, 16) else intArrayOf(36, 22, 14)
            2 -> if (highDefense) intArrayOf(48, 32) else intArrayOf(36, 24)
            else -> intArrayOf(48)
        }
        val topCap = if (highDefense) 14 else if (midDefense) 12 else 10
        val mcTraysCount = if (highDefense) 28 else if (midDefense) 20 else 16
        val mcOrders = if (highDefense || midDefense) 6 else 4

        val perms = when (n) {
            3 -> PERMS_3
            2 -> PERMS_2
            else -> PERMS_1
        }
        val top = ArrayList<TopPlan>(topCap)

        fun rec(
            board: Long,
            perm: IntArray,
            depth: Int,
            msc: Int,
            combo: Int,
            bonus: Double,
            curSteps: MutableList<MoveStep>,
        ) {
            if (depth == n) {
                val s = bonus + evalBoard(board, msc, combo, w8)
                insertTopK(
                    top, topCap,
                    TopPlan(s, board, msc, combo, ArrayList(curSteps), java.lang.Long.bitCount(board)),
                )
                return
            }
            val pIdx = perm[depth]
            val pList = plLists[pIdx]
            val bf = java.lang.Long.bitCount(board)
            val bFit33 = canFitRect(board, 3, 3) != 0
            val beam = beams[depth]



            val cands = ArrayList<SearchCand>(pList.size)
            for (pl in pList) {
                if ((board and pl.mask) != 0L) continue
                val res = placeAndClear(board, pl.mask)
                val nb = res[0]
                val clr = res[1].toInt()
                val (sb, nxt) = evalStepBonus(clr, msc, combo, bf, bFit33, w8[5])
                val nMsc = nxt[0]
                val nCombo = nxt[1]
                val nf = java.lang.Long.bitCount(nb)
                val horiz = java.lang.Long.bitCount((nb xor (nb ushr 1)) and NOT_RIGHT)
                val vert = java.lang.Long.bitCount(nb xor (nb ushr 8))
                val holes = countHoles4(nb)
                val clrW = if (combo >= 3 && nf < 30) 14.0 else 26.0
                val cPts = (clr * clr) * (clrW * 0.65) + clr * clrW
                val quick = sb * 0.85 + cPts - nf * 3.1 - (horiz + vert) * 0.95 - holes * 7.5
                cands.add(SearchCand(quick, pl, nb, clr, nMsc, nCombo, sb))
            }
            if (cands.isEmpty()) return
            if (cands.size > beam) {
                cands.sortByDescending { it.quick }
            }
            val limit = min(cands.size, beam)
            for (i in 0 until limit) {
                val c = cands[i]
                curSteps.add(MoveStep(pIdx, c.pl.r, c.pl.c, c.clr))
                rec(c.nb, perm, depth + 1, c.nMsc, c.nCombo, bonus + c.sb, curSteps)
                curSteps.removeAt(curSteps.lastIndex)
            }
        }

        val buf = ArrayList<MoveStep>(n)
        for (perm in perms) {
            rec(boardMask, perm, 0, movesSinceClear, comboStreak, 0.0, buf)
        }
        if (top.isEmpty()) return null

        // Single-plan fast path when only 1 distinct leaf exists
        if (top.size == 1) {
            val only = top[0]
            return BestPlan(only.steps, only.score, only.expectedFilled)
        }

        // Common Random Numbers sampled ONCE from root board state
        val seed = (0x9E3779B9.toInt() xor boardMask.toInt() xor (boardMask ushr 32).toInt() xor (comboStreak * 2654435761L).toInt())
        val rng = intArrayOf(if (seed == 0) 987654321 else seed)
        val trays = Array(mcTraysCount) {
            intArrayOf(
                sampleShapeCdf(xorshift32(rng)),
                sampleShapeCdf(xorshift32(rng)),
                sampleShapeCdf(xorshift32(rng)),
            )
        }

        var best = top[0]
        var bestTotal = -1e18
        for (cand in top) {
            val mc = evalNextTrayMcCrn(cand.board, cand.msc, cand.combo, trays, mcOrders)
            val total = cand.score + mc
            if (total > bestTotal) {
                bestTotal = total
                best = cand
            }
        }
        return BestPlan(best.steps, bestTotal, best.expectedFilled)
    }
}

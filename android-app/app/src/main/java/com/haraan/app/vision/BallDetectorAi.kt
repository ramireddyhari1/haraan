package com.haraan.app.vision

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The trained ball detector v2 (scripts/ball-detector/train_detector.py) on LiteRT.
 * Every build since 2026-12-19; loaded through [BallCheck.sync] when the AI tracker is on.
 *
 * 59 KB int8 model: uint8 96x96x3 in, float32 [prob, offX, offY] out.
 */
class BallDetectorAi private constructor(
    private val interpreter: Interpreter,
    /** The model, kept for the batched interpreters. */
    private val model: ByteBuffer,
) : BallCheck {

    private val input = ByteBuffer.allocateDirect(BallCheck.CROP * BallCheck.CROP * 3).order(ByteOrder.nativeOrder())
    private val output = Array(1) { FloatArray(3) }

    @Synchronized
    override fun score(crop: ByteArray, out: FloatArray) {
        input.clear()
        input.put(crop, 0, input.capacity())
        input.rewind()
        interpreter.run(input, output)
        output[0].copyInto(out, 0, 0, 3)
    }

    /**
     * One scoring lane: interpreters for batches of [SIZES] crops, on one thread each. A batch
     * costs what its full size costs, however few crops are in it — the AI's second looks at a
     * frame's few spots paid for 32 — so each call is cut into the largest batches that fit.
     */
    private class Lane(model: ByteBuffer) {
        val byBatch: Map<Int, Interpreter> = SIZES.associateWith { n ->
            Interpreter(model, Interpreter.Options().setNumThreads(1)).also {
                if (n != 1) it.resizeInput(0, intArrayOf(n, BallCheck.CROP, BallCheck.CROP, 3))
                it.allocateTensors()
            }
        }
        // One input per size: the runtime takes a buffer whose whole capacity is the tensor.
        val inputs: Map<Int, ByteBuffer> = SIZES.associateWith { n -> ByteBuffer.allocateDirect(n * SIZE).order(ByteOrder.nativeOrder()) }
        val outputs: Map<Int, Array<FloatArray>> = SIZES.associateWith { n -> Array(n) { FloatArray(3) } }

        /** Crops [from] until [to] of [crops] scored into [out]. */
        fun score(crops: ByteArray, from: Int, to: Int, out: FloatArray) {
            var done = from
            while (done < to) {
                val m = SIZES.first { it <= to - done }
                val i = byBatch.getValue(m)
                val o = outputs.getValue(m)
                val input = inputs.getValue(m)
                input.clear()
                input.put(crops, done * SIZE, m * SIZE)
                input.rewind()
                i.run(input, o)
                for (k in 0 until m) o[k].copyInto(out, (done + k) * 3)
                done += m
            }
        }

        fun close() = byBatch.values.forEach { it.close() }
    }

    private var lanes: List<Lane>? = null
    private var lanesFailed = false
    private var pool: java.util.concurrent.ExecutorService? = null

    /**
     * Many crops, split across [threads] lanes run at once: one interpreter per thread (an
     * interpreter's own threads gained nothing on this 59 KB model — 1.08 against 1.03 ms a crop).
     */
    @Synchronized
    override fun scoreMany(crops: ByteArray, n: Int, out: FloatArray, threads: Int) {
        if (n <= 0) return
        val want = threads.coerceIn(1, MAX_LANES)
        if (!lanesFailed && (lanes?.size ?: 0) < want) {
            runCatching {
                val more = (lanes?.size ?: 0) until want
                lanes = lanes.orEmpty() + more.map { Lane(model) }
            }.onFailure {
                lanesFailed = true
                android.util.Log.w("BallDetectorAi", "no batches: one crop at a time", it)
            }
        }
        val ls = lanes
        if (ls.isNullOrEmpty()) {
            super.scoreMany(crops, n, out, threads)
            return
        }
        // Enough crops for each lane to fill a batch of 8 before another lane is used.
        val use = minOf(want, ls.size, maxOf(1, n / 8))
        if (use == 1) {
            ls[0].score(crops, 0, n, out)
            return
        }
        val p = pool ?: java.util.concurrent.Executors.newFixedThreadPool(MAX_LANES - 1) { r ->
            Thread(r, "ball-ai").apply { isDaemon = true }
        }.also { pool = it }
        val per = (n + use - 1) / use
        val jobs = (1 until use).map { k ->
            p.submit { ls[k].score(crops, k * per, minOf(n, (k + 1) * per), out) }
        }
        ls[0].score(crops, 0, minOf(n, per), out)
        jobs.forEach { it.get() }
    }

    @Synchronized
    override fun close() {
        interpreter.close()
        pool?.shutdownNow()
        lanes?.forEach { it.close() }
    }

    companion object {
        private const val MODEL = "ball-detector/v2.tflite"
        private const val SIZE = BallCheck.CROP * BallCheck.CROP * 3
        /** Batch sizes each lane can run, largest first. */
        private val SIZES = listOf(32, 16, 8, 4, 2, 1)
        private const val MAX_LANES = 4

        @JvmStatic
        fun load(context: Context): BallCheck {
            val bytes = context.assets.open(MODEL).use { it.readBytes() }
            val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
            model.rewind()
            // One thread: the camera analyser already competes with recording for the CPU.
            return BallDetectorAi(Interpreter(model, Interpreter.Options().setNumThreads(1)), model)
        }

        /**
         * Runs the bundled held-out crops (4 balls, 4 empty) and compares with what the PC's
         * TFLite gave for the same model: proves the model, the runtime and the input layout
         * agree on this phone.
         */
        @JvmStatic
        fun selfTest(context: Context): String {
            val crops = context.assets.open("ball-detector/parity-crops.bin").use { it.readBytes() }
            val expected = context.assets.open("ball-detector/parity-expected.txt").bufferedReader().readLines()
                .filter { it.isNotBlank() }.map { l -> l.trim().split(" ").map { it.toFloat() } }
            val size = BallCheck.CROP * BallCheck.CROP * 3
            val check = load(context)
            try {
                val out = FloatArray(3)
                var worst = 0f
                var agree = 0
                val crop = ByteArray(size)
                check.score(crops.copyOfRange(0, size), out) // warm-up
                val t0 = System.nanoTime()
                for ((i, e) in expected.withIndex()) {
                    crops.copyInto(crop, 0, i * size, (i + 1) * size)
                    check.score(crop, out)
                    for (k in 0 until 3) worst = maxOf(worst, kotlin.math.abs(out[k] - e[k]))
                    if ((out[0] >= 0.5f) == (e[0] >= 0.5f)) agree++
                }
                val ms = (System.nanoTime() - t0) / 1e6 / expected.size
                // The same crops in batches, as the AI's own look scores them: 8 crops x 8, 4 threads.
                val many = ByteArray(64 * size)
                for (r in 0 until 8) crops.copyInto(many, r * expected.size * size, 0, expected.size * size)
                val outs = FloatArray(64 * 3)
                check.scoreMany(many, 64, outs, 4) // warm-up
                val t1 = System.nanoTime()
                check.scoreMany(many, 64, outs, 4)
                val msMany = (System.nanoTime() - t1) / 1e6 / 64
                var worstMany = 0f
                for (i in 0 until 64) for (k in 0 until 3) worstMany = maxOf(worstMany, kotlin.math.abs(outs[i * 3 + k] - expected[i % expected.size][k]))
                val ok = agree == expected.size && worst < 0.05f && worstMany < 0.05f
                return "%s %d/%d agree, max diff %.3f, %.2f ms/crop; batched %.2f ms/crop, max diff %.3f".format(
                    if (ok) "PASS" else "FAIL", agree, expected.size, worst, ms, msMany, worstMany,
                )
            } finally {
                check.close()
            }
        }
    }
}

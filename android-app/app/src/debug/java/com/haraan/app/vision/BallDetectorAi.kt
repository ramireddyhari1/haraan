package com.haraan.app.vision

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The trained ball detector v2 (scripts/ball-detector/train_detector.py) on LiteRT.
 * DEBUG BUILDS ONLY: reached from main code by name, through [BallCheck].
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

    /** An interpreter taking [BATCH] crops at once, on its own threads; null where the model refuses a batch. */
    private class Batched(val interpreter: Interpreter) {
        val input: ByteBuffer = ByteBuffer.allocateDirect(BATCH * SIZE).order(ByteOrder.nativeOrder())
        val output = Array(BATCH) { FloatArray(3) }
    }

    private val batched = HashMap<Int, Batched?>()

    @Synchronized
    override fun scoreMany(crops: ByteArray, n: Int, out: FloatArray, threads: Int) {
        val b = batched.getOrPut(threads) {
            runCatching {
                val i = Interpreter(model, Interpreter.Options().setNumThreads(threads))
                i.resizeInput(0, intArrayOf(BATCH, BallCheck.CROP, BallCheck.CROP, 3))
                i.allocateTensors()
                Batched(i)
            }.onFailure { android.util.Log.w("BallDetectorAi", "no batches: one crop at a time", it) }.getOrNull()
        }
        if (b == null) {
            super.scoreMany(crops, n, out, threads)
            return
        }
        var done = 0
        while (done < n) {
            val m = minOf(BATCH, n - done)
            b.input.clear()
            b.input.put(crops, done * SIZE, m * SIZE)
            b.input.rewind() // a part batch: the rest of the buffer is stale and its answers unread
            b.interpreter.run(b.input, b.output)
            for (k in 0 until m) b.output[k].copyInto(out, (done + k) * 3)
            done += m
        }
    }

    @Synchronized
    override fun close() {
        interpreter.close()
        batched.values.forEach { it?.interpreter?.close() }
    }

    companion object {
        private const val MODEL = "ball-detector/v2.tflite"
        private const val SIZE = BallCheck.CROP * BallCheck.CROP * 3
        private const val BATCH = 32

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

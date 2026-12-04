package com.haraan.app.vision

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The trained ball detector v1 (scripts/ball-detector/train_detector.py) on LiteRT.
 * DEBUG BUILDS ONLY: reached from main code by name, through [BallCheck].
 *
 * 59 KB int8 model: uint8 96x96x3 in, float32 [prob, offX, offY] out.
 */
class BallDetectorAi private constructor(private val interpreter: Interpreter) : BallCheck {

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

    @Synchronized
    override fun close() = interpreter.close()

    companion object {
        private const val MODEL = "ball-detector/v1.tflite"

        @JvmStatic
        fun load(context: Context): BallCheck {
            val bytes = context.assets.open(MODEL).use { it.readBytes() }
            val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
            model.rewind()
            // One thread: the camera analyser already competes with recording for the CPU.
            return BallDetectorAi(Interpreter(model, Interpreter.Options().setNumThreads(1)))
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
                val ok = agree == expected.size && worst < 0.05f
                return "%s %d/%d agree, max diff %.3f, %.2f ms/crop".format(
                    if (ok) "PASS" else "FAIL", agree, expected.size, worst, ms,
                )
            } finally {
                check.close()
            }
        }
    }
}

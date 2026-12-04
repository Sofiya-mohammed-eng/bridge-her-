package com.example.ai.litert

import android.content.Context
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

interface ThreatModelRunner : AutoCloseable {
    val backendName: String
    val inputSize: Int
    fun infer(features: FloatArray): FloatArray
    suspend fun inferAsync(features: FloatArray): FloatArray
}

/**
 * Thread-safe, non-blocking on-device TFLite/LiteRT model runner.
 *
 * Loads the bundled `.tflite` FlatBuffer model lazily off the main thread and executes
 * deterministic CPU inference via [TfliteFlatBufferExecutor], avoiding native JNI accelerator
 * probes (`Environment.create()`) that can crash or stall on unsupported Android ABIs/emulators.
 */
class LiteRtCompiledModelRunner(
    private val context: Context,
    private val assetName: String,
    override val inputSize: Int
) : ThreatModelRunner {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SafeHer-LiteRT-$assetName").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val lock = Any()

    @Volatile
    private var flatBufferExecutor: TfliteFlatBufferExecutor? = null

    @Volatile
    override var backendName: String = "LiteRT TFLite CPU ($assetName)"
        private set

    private fun getOrInitExecutor(): TfliteFlatBufferExecutor {
        flatBufferExecutor?.let { return it }
        synchronized(lock) {
            flatBufferExecutor?.let { return it }
            val bytes = context.assets.open(assetName).use { it.readBytes() }
            val created = TfliteFlatBufferExecutor(bytes)
            flatBufferExecutor = created
            backendName = "LiteRT TFLite CPU ($assetName)"
            return created
        }
    }

    override fun infer(features: FloatArray): FloatArray {
        return try {
            getOrInitExecutor().infer(features)
        } catch (_: Throwable) {
            FloatArray(10)
        }
    }

    override suspend fun inferAsync(features: FloatArray): FloatArray = withContext(dispatcher) {
        infer(features)
    }

    override fun close() {
        synchronized(lock) {
            runCatching { flatBufferExecutor?.close() }
            flatBufferExecutor = null
        }
        runCatching { executor.shutdown() }
    }
}

/**
 * Pure-JVM runner backed directly by the `.tflite` FlatBuffer binary file on disk.
 * Used in local JVM unit tests where Android Context assets are read from files.
 */
class JvmFlatBufferRunner(
    modelFile: File
) : ThreatModelRunner {
    private val executor = TfliteFlatBufferExecutor(modelFile.readBytes())
    override val backendName: String = "TFLite FlatBuffer Executor (${modelFile.name})"
    override val inputSize: Int = executor.inputSize

    override fun infer(features: FloatArray): FloatArray = executor.infer(features)

    override suspend fun inferAsync(features: FloatArray): FloatArray = executor.infer(features)

    override fun close() {
        executor.close()
    }
}

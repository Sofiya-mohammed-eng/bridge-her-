package com.example.ai.litert

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Pure-Kotlin TFLite v3 ("TFL3") FlatBuffer model parser and CPU operator executor.
 *
 * Used by:
 * 1. Pure-JVM unit tests (where Android NDK shared libraries for LiteRT JNI are absent) so tests
 *    load, parse, and execute the exact bundled `.tflite` binaries in `app/src/main/assets/`.
 * 2. Safe deterministic runtime fallback if native LiteRT shared libraries cannot load on an unsupported ABI.
 */
class TfliteFlatBufferExecutor(modelBytes: ByteArray) : AutoCloseable {

    private data class TensorSpec(
        val shape: IntArray,
        val bufferIndex: Int
    )

    private data class OpSpec(
        val builtinCode: Int,
        val inputIndices: IntArray,
        val outputIndices: IntArray,
        val fusedActivation: Int
    )

    private val buf = ByteBuffer.wrap(modelBytes).order(ByteOrder.LITTLE_ENDIAN)
    private val tensors: List<TensorSpec>
    private val ops: List<OpSpec>
    private val buffers: List<FloatArray>
    val inputSize: Int
    val outputSize: Int

    init {
        require(modelBytes.size >= 16) { "Invalid .tflite file: too small" }
        val magic = String(modelBytes, 4, 4, Charsets.US_ASCII)
        require(magic == "TFL3") { "Invalid .tflite header magic: $magic" }

        val rootPos = buf.getInt(0)
        // Model slots: 0=version, 1=operator_codes, 2=subgraphs, 3=description, 4=buffers
        val opcodes = readTableVector(rootPos, 1).map { ocPos ->
            val dep = readByteSlot(ocPos, 0, 0)
            readIntSlot(ocPos, 3, dep)
        }
        val subgraphs = readTableVector(rootPos, 2)
        require(subgraphs.isNotEmpty()) { "TFLite model has no subgraphs" }
        val sgPos = subgraphs[0]

        buffers = readTableVector(rootPos, 4).map { bPos ->
            readBufferFloats(bPos)
        }

        tensors = readTableVector(sgPos, 0).map { tPos ->
            val shape = readIntVectorSlot(tPos, 0)
            val bufIdx = readIntSlot(tPos, 2, 0)
            TensorSpec(shape, bufIdx)
        }

        val sgInputs = readIntVectorSlot(sgPos, 1)
        val sgOutputs = readIntVectorSlot(sgPos, 2)
        inputSize = tensors[sgInputs[0]].shape.fold(1) { acc, v -> acc * v }
        outputSize = tensors[sgOutputs[0]].shape.fold(1) { acc, v -> acc * v }

        ops = readTableVector(sgPos, 3).map { opPos ->
            val opcodeIdx = readIntSlot(opPos, 0, 0)
            val builtin = opcodes[opcodeIdx]
            val inputs = readIntVectorSlot(opPos, 1)
            val outputs = readIntVectorSlot(opPos, 2)
            val optsType = readByteSlot(opPos, 3, 0) and 0xFF
            var fusedActivation = 0
            if (optsType == 8) {
                val optsPos = readTableSlot(opPos, 4)
                if (optsPos > 0) {
                    fusedActivation = readByteSlot(optsPos, 0, 0)
                }
            }
            OpSpec(builtin, inputs, outputs, fusedActivation)
        }
    }

    fun infer(input: FloatArray): FloatArray {
        require(input.size == inputSize) { "Expected input size $inputSize, got ${input.size}" }
        val activations = HashMap<Int, FloatArray>()
        activations[0] = input

        for (op in ops) {
            when (op.builtinCode) {
                BUILTIN_FULLY_CONNECTED -> {
                    val x = activations[op.inputIndices[0]]
                        ?: error("Missing activation tensor ${op.inputIndices[0]}")
                    val wSpec = tensors[op.inputIndices[1]]
                    val bSpec = tensors[op.inputIndices[2]]
                    val weights = buffers[wSpec.bufferIndex]
                    val bias = buffers[bSpec.bufferIndex]
                    val outDim = wSpec.shape[0]
                    val inDim = wSpec.shape[1]
                    val out = FloatArray(outDim)
                    for (o in 0 until outDim) {
                        val rowBase = o * inDim
                        var sum = bias[o]
                        for (i in 0 until inDim) {
                            val xv = x[i]
                            if (xv != 0f) {
                                sum += weights[rowBase + i] * xv
                            }
                        }
                        out[o] = if (op.fusedActivation == ACT_RELU && sum < 0f) 0f else sum
                    }
                    activations[op.outputIndices[0]] = out
                }
                BUILTIN_LOGISTIC -> {
                    val x = activations[op.inputIndices[0]]
                        ?: error("Missing logits tensor ${op.inputIndices[0]}")
                    val out = FloatArray(x.size) { i ->
                        val v = x[i]
                        if (v >= 0f) {
                            1f / (1f + exp(-v))
                        } else {
                            val e = exp(v)
                            e / (1f + e)
                        }
                    }
                    activations[op.outputIndices[0]] = out
                }
                BUILTIN_SOFTMAX -> {
                    val x = activations[op.inputIndices[0]]
                        ?: error("Missing logits tensor ${op.inputIndices[0]}")
                    var maxVal = Float.NEGATIVE_INFINITY
                    for (v in x) if (v > maxVal) maxVal = v
                    val out = FloatArray(x.size)
                    var sum = 0f
                    for (i in x.indices) {
                        val e = exp(x[i] - maxVal)
                        out[i] = e
                        sum += e
                    }
                    if (sum > 0f) {
                        for (i in out.indices) out[i] /= sum
                    }
                    activations[op.outputIndices[0]] = out
                }
                else -> error("Unsupported TFLite builtin opcode: ${op.builtinCode}")
            }
        }

        val finalTensorIdx = ops.last().outputIndices[0]
        return activations[finalTensorIdx] ?: FloatArray(outputSize)
    }

    override fun close() {
        // Pure JVM buffers require no native deallocation
    }

    private fun slotOffset(tablePos: Int, slot: Int): Int {
        val vtablePos = tablePos - buf.getInt(tablePos)
        val vtableSize = buf.getShort(vtablePos).toInt() and 0xFFFF
        val slotBytePos = 4 + 2 * slot
        if (slotBytePos >= vtableSize) return 0
        return buf.getShort(vtablePos + slotBytePos).toInt() and 0xFFFF
    }

    private fun readByteSlot(tablePos: Int, slot: Int, default: Int): Int {
        val off = slotOffset(tablePos, slot)
        return if (off == 0) default else buf.get(tablePos + off).toInt()
    }

    private fun readIntSlot(tablePos: Int, slot: Int, default: Int): Int {
        val off = slotOffset(tablePos, slot)
        return if (off == 0) default else buf.getInt(tablePos + off)
    }

    private fun readTableSlot(tablePos: Int, slot: Int): Int {
        val off = slotOffset(tablePos, slot)
        if (off == 0) return 0
        val fieldPos = tablePos + off
        return fieldPos + buf.getInt(fieldPos)
    }

    private fun readIntVectorSlot(tablePos: Int, slot: Int): IntArray {
        val off = slotOffset(tablePos, slot)
        if (off == 0) return IntArray(0)
        val fieldPos = tablePos + off
        val vecPos = fieldPos + buf.getInt(fieldPos)
        val len = buf.getInt(vecPos)
        return IntArray(len) { i -> buf.getInt(vecPos + 4 + i * 4) }
    }

    private fun readTableVector(tablePos: Int, slot: Int): List<Int> {
        val off = slotOffset(tablePos, slot)
        if (off == 0) return emptyList()
        val fieldPos = tablePos + off
        val vecPos = fieldPos + buf.getInt(fieldPos)
        val len = buf.getInt(vecPos)
        return List(len) { i ->
            val elemPos = vecPos + 4 + i * 4
            elemPos + buf.getInt(elemPos)
        }
    }

    private fun readBufferFloats(bufferTablePos: Int): FloatArray {
        val off = slotOffset(bufferTablePos, 0)
        if (off == 0) return FloatArray(0)
        val fieldPos = bufferTablePos + off
        val vecPos = fieldPos + buf.getInt(fieldPos)
        val byteLen = buf.getInt(vecPos)
        val floatCount = byteLen / 4
        return FloatArray(floatCount) { i -> buf.getFloat(vecPos + 4 + i * 4) }
    }

    companion object {
        private const val BUILTIN_FULLY_CONNECTED = 9
        private const val BUILTIN_LOGISTIC = 14
        private const val BUILTIN_SOFTMAX = 25
        private const val ACT_RELU = 1
    }
}

package com.voltcraft.lab.core

/**
 * Fixed-capacity primitive float ring buffer that performs zero allocations on push/read.
 * Safe for high-frequency telemetry sampling and direct Compose Canvas rendering.
 */
class FloatRingBuffer(val capacity: Int) {
    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val data = FloatArray(capacity)
    private var head = 0
    private var count = 0

    val size: Int
        get() = count

    val isEmpty: Boolean
        get() = count == 0

    fun push(value: Float) {
        data[head] = value
        head = (head + 1) % capacity
        if (count < capacity) count++
    }

    /** Returns element at logical index 0 (oldest) .. size - 1 (newest). */
    fun getAt(index: Int): Float {
        if (index < 0 || index >= count) throw IndexOutOfBoundsException("index=$index, size=$count")
        val start = if (count < capacity) 0 else head
        return data[(start + index) % capacity]
    }

    fun latestOr(defaultValue: Float): Float {
        if (count == 0) return defaultValue
        val idx = (head - 1 + capacity) % capacity
        return data[idx]
    }

    fun copyInto(dest: FloatArray): Int {
        val n = minOf(count, dest.size)
        val start = if (count < capacity) 0 else head
        val offset = count - n
        for (i in 0 until n) {
            dest[i] = data[(start + offset + i) % capacity]
        }
        return n
    }

    fun clear() {
        head = 0
        count = 0
    }
}

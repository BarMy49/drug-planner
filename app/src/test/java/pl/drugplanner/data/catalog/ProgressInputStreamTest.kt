package pl.drugplanner.data.catalog

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProgressInputStreamTest {
    @Test
    fun `reports every step and passes data through`() {
        val data = ByteArray(25) { it.toByte() }
        val reports = mutableListOf<Long>()
        val stream = ProgressInputStream(data.inputStream(), step = 10) { reports += it }
        val buffer = ByteArray(4)
        val copy = mutableListOf(stream.read().toByte())
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            copy += buffer.take(count)
        }
        assertArrayEquals(data, copy.toByteArray())
        assertEquals(listOf(13L, 25L), reports)
    }
}

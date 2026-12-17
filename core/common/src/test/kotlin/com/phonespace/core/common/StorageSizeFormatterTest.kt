package com.phonespace.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 测试 1000 进制体积格式化与分页参数边界。
 */
class StorageSizeFormatterTest {

    @Test
    fun `format uses base 1000 units consistently`() {
        assertEquals("0 B", StorageSizeFormatter.format(0L))
        assertEquals("999 B", StorageSizeFormatter.format(999L))
        assertEquals("1 KB", StorageSizeFormatter.format(1_000L))
        assertEquals("1.5 GB", StorageSizeFormatter.format(1_500_000_000L))
        assertEquals("256 GB", StorageSizeFormatter.format(256_000_000_000L))
        assertEquals("1 TB", StorageSizeFormatter.format(1_000_000_000_000L))
    }

    @Test
    fun `formatSignedDelta prints explicit plus and minus signs`() {
        assertEquals("0 B", StorageSizeFormatter.formatSignedDelta(0L))
        assertEquals("+2.6 GB", StorageSizeFormatter.formatSignedDelta(2_600_000_000L))
        assertEquals("-350 MB", StorageSizeFormatter.formatSignedDelta(-350_000_000L))
    }

    @Test
    fun `formatStructured splits number and unit cleanly`() {
        val formatted = StorageSizeFormatter.formatStructured(12_340_000_000L)
        assertEquals("12.34", formatted.valueText)
        assertEquals("GB", formatted.unitText)
        assertEquals(12_340_000_000L, formatted.bytes)
    }

    @Test
    fun `pageRequest rejects invalid bounds`() {
        assertThrows(IllegalArgumentException::class.java) {
            PageRequest(offset = -1, limit = 20)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PageRequest(offset = 0, limit = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PageRequest(offset = 0, limit = 501)
        }
    }
}

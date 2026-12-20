package com.weibotest.app.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CacheLimitHelperTest {

    @Test
    fun defaultDiskCacheLimitIsOneGigabyte() {
        assertEquals(1024, DEFAULT_DISK_CACHE_LIMIT_MB)
        assertEquals(1024L * 1024L * 1024L, diskCacheLimitMbToBytes(DEFAULT_DISK_CACHE_LIMIT_MB))
    }

    @Test
    fun sanitizeClampsAndFallsBackToDefault() {
        assertEquals(1024, sanitizeDiskCacheLimitMb(0))
        assertEquals(1024, sanitizeDiskCacheLimitMb(-128))
        assertEquals(256, sanitizeDiskCacheLimitMb(64))
        assertEquals(512, sanitizeDiskCacheLimitMb(512))
        assertEquals(4096, sanitizeDiskCacheLimitMb(8192))
    }

    @Test
    fun formatLabelsForMbAndGbOptions() {
        assertEquals("256 MB", formatCacheLimitLabel(256))
        assertEquals("512 MB", formatCacheLimitLabel(512))
        assertEquals("1 GB", formatCacheLimitLabel(1024))
        assertEquals("2 GB", formatCacheLimitLabel(2048))

        assertEquals("256M", formatCacheLimitShortLabel(256))
        assertEquals("512M", formatCacheLimitShortLabel(512))
        assertEquals("1G", formatCacheLimitShortLabel(1024))
        assertEquals("2G", formatCacheLimitShortLabel(2048))
    }

    @Test
    fun formatCacheSizeBytesFormatsRangesClearly() {
        assertEquals("0 MB", formatCacheSizeBytes(0L))
        assertEquals("0 MB", formatCacheSizeBytes(-5L))
        assertEquals("0.1 MB", formatCacheSizeBytes(1024L))
        assertEquals("12.5 MB", formatCacheSizeBytes((12.5 * 1024 * 1024).toLong()))
        assertEquals("1.25 GB", formatCacheSizeBytes((1.25 * 1024 * 1024 * 1024).toLong()))
    }
}

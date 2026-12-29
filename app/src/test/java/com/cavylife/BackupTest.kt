package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupTest {
    private fun zip(name: String, text: String) = ByteArrayOutputStream().also { b ->
        ZipOutputStream(b).use { it.putNextEntry(ZipEntry(name)); it.write(text.toByteArray()); it.closeEntry() }
    }.toByteArray()

    @Test fun roundTrip() {
        val out = ByteArrayOutputStream()
        writeBackup(sampleState(), out)
        assertEquals(sampleState(), readBackup(ByteArrayInputStream(out.toByteArray())))
    }

    @Test(expected = IllegalArgumentException::class) fun randomBytesRejected() { readBackup(ByteArrayInputStream(ByteArray(200) { it.toByte() })) }
    @Test(expected = IllegalArgumentException::class) fun zipWithoutDataRejected() { readBackup(ByteArrayInputStream(zip("other.txt", "hi"))) }
    @Test(expected = IllegalArgumentException::class) fun brokenJsonRejected() { readBackup(ByteArrayInputStream(zip("data.json", "{oops"))) }

    @Test(expected = IllegalArgumentException::class) fun emptyStateRejected() { readBackup(ByteArrayInputStream(zip("data.json", "{}"))) }
    @Test(expected = IllegalArgumentException::class) fun noProfileRejected() { readBackup(ByteArrayInputStream(zip("data.json", "{\"version\":1}"))) }

    @Test fun keepsNewestFourteen() {
        val names = (10..25).map { "CavyLife-backup-2026-11-$it.zip" } + "unrelated.txt"
        assertEquals(listOf("CavyLife-backup-2026-11-10.zip", "CavyLife-backup-2026-11-11.zip"), filesToDelete(names.shuffled()))
    }
}

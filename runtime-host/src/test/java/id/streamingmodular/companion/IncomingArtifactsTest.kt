package id.streamingmodular.companion

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Balapan impor yang dulu menghasilkan BAD_PACKAGE pada proses segar:
 *  banyak artefak tiba bersamaan dan masing-masing harus terbaca utuh. */
class IncomingArtifactsTest {

    private fun packageBytes(marker: String): ByteArray {
        val tmp = Files.createTempFile("pkg", ".zip").toFile()
        ZipOutputStream(tmp.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"name":"$marker"}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(ByteArray(4096) { (it % 251).toByte() })
            zip.closeEntry()
        }
        val bytes = tmp.readBytes()
        tmp.delete()
        return bytes
    }

    @Test
    fun concurrentImportsNeverShareAFile() {
        val dir = Files.createTempDirectory("incoming").toFile()
        try {
            val payloads = (1..8).map { packageBytes("P$it") }
            val files = arrayOfNulls<File>(payloads.size)
            val threads = payloads.indices.map { i ->
                Thread { files[i] = IncomingArtifacts.writeAtomically(dir, "incoming", "cs3", payloads[i]) }
            }
            threads.forEach { it.start() }
            threads.forEach { it.join() }

            val written = files.map { it!! }
            assertEquals("setiap impor harus mendapat berkasnya sendiri", written.size, written.toSet().size)
            written.forEachIndexed { i, f ->
                assertTrue(f.exists())
                assertEquals("isi berkas impor ${i + 1} harus utuh", payloads[i].size.toLong(), f.length())
                ZipFile(f).use { zip ->
                    assertEquals("""{"name":"P${i + 1}"}""", zip.getInputStream(zip.getEntry("manifest.json")).readBytes().decodeToString())
                    assertEquals(4096, zip.getInputStream(zip.getEntry("classes.dex")).readBytes().size)
                }
            }
            assertFalse("tidak boleh ada berkas temporer tertinggal", dir.listFiles()!!.any { it.name.endsWith(".tmp") })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun writtenFileIsReadableWhileAnotherImportIsBeingWritten() {
        val dir = Files.createTempDirectory("incoming").toFile()
        try {
            val first = packageBytes("First")
            val f1 = IncomingArtifacts.writeAtomically(dir, "incoming", "cs3", first)
            // Impor kedua menulis payload besar sesudahnya; berkas pertama
            // tidak boleh berubah isinya (dulu: tertimpa di tempat).
            val f2 = IncomingArtifacts.writeAtomically(dir, "incoming", "cs3", packageBytes("Second"))
            assertEquals(first.size.toLong(), f1.length())
            ZipFile(f1).use { zip ->
                assertEquals("""{"name":"First"}""", zip.getInputStream(zip.getEntry("manifest.json")).readBytes().decodeToString())
            }
            IncomingArtifacts.discard(f1)
            assertFalse(f1.exists())
            assertTrue(f2.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}

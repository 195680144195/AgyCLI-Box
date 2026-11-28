package com.msls1441.agyclibox.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ProotElfAlignmentTest {

    private data class DynamicInfo(
        val needed: List<String>,
        val soname: String?,
        val runpath: String?,
    )

    private fun jniLibFile(name: String): File {
        val candidates = listOf(
            File("src/main/jniLibs/arm64-v8a/$name"),
            File("app/src/main/jniLibs/arm64-v8a/$name"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Missing jniLib $name in ${candidates.map { it.absolutePath }}")
    }

    private fun readLoadAlignments(elfBytes: ByteArray): List<Long> {
        val buf = ByteBuffer.wrap(elfBytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x7f.toByte(), elfBytes[0])
        assertEquals('E'.code.toByte(), elfBytes[1])
        assertEquals('L'.code.toByte(), elfBytes[2])
        assertEquals('F'.code.toByte(), elfBytes[3])
        assertEquals(2.toByte(), elfBytes[4]) // ELFCLASS64

        val phoff = buf.getLong(32).toInt()
        val phentsize = buf.getShort(54).toInt() and 0xFFFF
        val phnum = buf.getShort(56).toInt() and 0xFFFF

        val alignments = mutableListOf<Long>()
        for (i in 0 until phnum) {
            val off = phoff + i * phentsize
            val pType = buf.getInt(off)
            if (pType == 1) { // PT_LOAD
                alignments += buf.getLong(off + 48)
            }
        }
        return alignments
    }

    private fun readDynamicInfo(elfBytes: ByteArray): DynamicInfo {
        val buf = ByteBuffer.wrap(elfBytes).order(ByteOrder.LITTLE_ENDIAN)
        val phoff = buf.getLong(32).toInt()
        val phentsize = buf.getShort(54).toInt() and 0xFFFF
        val phnum = buf.getShort(56).toInt() and 0xFFFF

        data class LoadSeg(val offset: Long, val vaddr: Long, val filesz: Long)
        val loads = mutableListOf<LoadSeg>()
        var dynOff = -1
        var dynSize = 0

        for (i in 0 until phnum) {
            val off = phoff + i * phentsize
            val pType = buf.getInt(off)
            val pOffset = buf.getLong(off + 8)
            val pVaddr = buf.getLong(off + 16)
            val pFilesz = buf.getLong(off + 32)
            if (pType == 1) { // PT_LOAD
                loads += LoadSeg(pOffset, pVaddr, pFilesz)
            } else if (pType == 2) { // PT_DYNAMIC
                dynOff = pOffset.toInt()
                dynSize = pFilesz.toInt()
            }
        }
        assertTrue("Missing PT_DYNAMIC", dynOff >= 0 && dynSize > 0)

        fun vaddrToOffset(vaddr: Long): Int {
            for (seg in loads) {
                if (vaddr >= seg.vaddr && vaddr < seg.vaddr + seg.filesz) {
                    return (seg.offset + (vaddr - seg.vaddr)).toInt()
                }
            }
            return vaddr.toInt()
        }

        var strtabVaddr = -1L
        val neededIdx = mutableListOf<Int>()
        var sonameIdx = -1
        var runpathIdx = -1

        var pos = dynOff
        while (pos + 16 <= dynOff + dynSize) {
            val tag = buf.getLong(pos)
            val valOrPtr = buf.getLong(pos + 8)
            if (tag == 0L) break
            when (tag) {
                1L -> neededIdx += valOrPtr.toInt() // DT_NEEDED
                5L -> strtabVaddr = valOrPtr       // DT_STRTAB
                14L -> sonameIdx = valOrPtr.toInt() // DT_SONAME
                29L -> runpathIdx = valOrPtr.toInt() // DT_RUNPATH
            }
            pos += 16
        }
        assertTrue("Missing DT_STRTAB", strtabVaddr >= 0)
        val strtabOff = vaddrToOffset(strtabVaddr)

        fun readStr(idx: Int): String {
            var end = strtabOff + idx
            while (end < elfBytes.size && elfBytes[end] != 0.toByte()) {
                end++
            }
            return String(elfBytes, strtabOff + idx, end - (strtabOff + idx), Charsets.US_ASCII)
        }

        return DynamicInfo(
            needed = neededIdx.map(::readStr),
            soname = if (sonameIdx >= 0) readStr(sonameIdx) else null,
            runpath = if (runpathIdx >= 0) readStr(runpathIdx) else null,
        )
    }

    @Test
    fun `all jniLibs arm64-v8a ELF PT_LOAD segments are 16KB aligned`() {
        val libs = listOf(
            "libproot.so",
            "libproot-loader.so",
            "libtalloc.so",
            "libandroid-shmem.so",
            "libtermux.so",
        )
        for (name in libs) {
            val bytes = jniLibFile(name).readBytes()
            val alignments = readLoadAlignments(bytes)
            assertTrue("$name must have at least one PT_LOAD segment", alignments.isNotEmpty())
            for (align in alignments) {
                assertEquals("$name PT_LOAD p_align must be 0x4000", 0x4000L, align)
            }
        }
    }

    @Test
    fun `libproot and libtalloc reference libtalloc_so and ORIGIN without Termux RUNPATH`() {
        val prootDyn = readDynamicInfo(jniLibFile("libproot.so").readBytes())
        assertTrue(prootDyn.needed.contains("libtalloc.so"))
        assertFalse(prootDyn.needed.contains("libtalloc.so.2"))
        assertEquals("\$ORIGIN", prootDyn.runpath)

        val tallocDyn = readDynamicInfo(jniLibFile("libtalloc.so").readBytes())
        assertEquals("libtalloc.so", tallocDyn.soname)
        assertEquals("\$ORIGIN", tallocDyn.runpath)

        val shmemDyn = readDynamicInfo(jniLibFile("libandroid-shmem.so").readBytes())
        assertEquals("\$ORIGIN", shmemDyn.runpath)
    }
}

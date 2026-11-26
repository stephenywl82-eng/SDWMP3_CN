package com.sdw.music.player.core.audio.metadata
import com.sdw.music.player.core.audio.DebugLog
import com.sdw.music.player.core.audio.metadata.AudioCoverEmbedder
import com.sdw.music.player.core.audio.metadata.LyricsEmbedder

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

object AudioCoverEmbedder {

    // 【V8.107】Failure 增加 unsupportedFormat：非空 = 「该格式暂不支持嵌入封面」，
    // 与真正的「嵌入失败」区分开，UI 给出不同提示。
    sealed class EmbedResult {
        data object Success : EmbedResult()
        data class Failure(
            val reason: String,
            val unsupportedFormat: String? = null
        ) : EmbedResult()
    }

    // 【V9.48】独立修复结果：区分「修好了/本来就正常/失败」，UI 分别计数提示。
    sealed class RepairResult {
        data object Fixed : RepairResult()      // 检测到偏移错位并已修复
        data object Healthy : RepairResult()    // 偏移正常，无需改动
        data class Failure(val reason: String) : RepairResult()
    }

    private const val TAG = "CoverEmbed"

    // 【V8.107】FLAC 元数据块长度是 24 位字段（单块上限 16MB）。
    // 旧代码把 64KB 当成单块上限，导致内嵌大封面(>64KB)的文件全部误报
    // "Invalid FLAC block size" —— 实测设备 538 个 FLAC 里 416 个中招。
    private const val MAX_METADATA_BLOCK = 0xFFFFFF
    private const val MAX_METADATA_TOTAL = 64 * 1024 * 1024

    fun embedCover(
        context: Context,
        filePath: String,
        coverBytes: ByteArray
    ): EmbedResult {
        val songFile = File(filePath)
        if (!songFile.exists() || !songFile.canRead())
            return EmbedResult.Failure("Cannot read: $filePath")
        if (!canWriteAudioFile(songFile))
            return EmbedResult.Failure("Cannot write: $filePath. Grant 'All files access' in Settings.")

        return try {
            // Detect format from header only (first 16 bytes)
            val header = ByteArray(16)
            FileInputStream(songFile).use { it.read(header) }
            val format = detectFormat(header)
            DebugLog.v(TAG, "start ${songFile.name} format=$format cover=${coverBytes.size}B")

            val result = when (format) {
                "flac" -> embedFlacStream(songFile, coverBytes)
                "mp3" -> embedMp3Stream(songFile, coverBytes)
                // 【V9.44】M4A/MP4 封面写入：moov/udta/meta/ilst/covr
                "m4a" -> embedM4aStream(songFile, coverBytes)
                else -> EmbedResult.Failure(
                    "Unsupported format: $format",
                    unsupportedFormat = format
                )
            }

            when (result) {
                is EmbedResult.Success -> DebugLog.v(TAG, "OK ${songFile.name}")
                is EmbedResult.Failure -> DebugLog.v(TAG, "FAIL ${songFile.name} -> ${result.reason}")
            }
            result
        } catch (e: Exception) {
            DebugLog.v(TAG, "ERROR $filePath -> ${e.message}")
            EmbedResult.Failure(e.message ?: "Unknown error")
        }
    }

    // 【V8.107】旧实现只认 flac/mp3，其余一律归 "m4a" —— 于是 WAV/OGG/OPUS/APE
    // 全都弹「M4A not supported yet」，既不准确也误导。改为按魔数返回真实容器名。
    private fun detectFormat(data: ByteArray): String {
        fun u(i: Int) = data[i].toInt() and 0xFF
        return when {
            data.size >= 4 && u(0) == 0x66 && u(1) == 0x4C && u(2) == 0x61 && u(3) == 0x43 -> "flac"
            data.size >= 3 && u(0) == 0x49 && u(1) == 0x44 && u(2) == 0x33 -> "mp3"
            data.size >= 2 && u(0) == 0xFF && (u(1) and 0xE0) == 0xE0 -> "mp3"
            data.size >= 4 && u(0) == 0x52 && u(1) == 0x49 && u(2) == 0x46 && u(3) == 0x46 -> "wav"
            data.size >= 4 && u(0) == 0x4F && u(1) == 0x67 && u(2) == 0x67 && u(3) == 0x53 -> "ogg"
            data.size >= 8 && u(4) == 0x66 && u(5) == 0x74 && u(6) == 0x79 && u(7) == 0x70 -> "m4a"
            data.size >= 4 && u(0) == 0x4D && u(1) == 0x41 && u(2) == 0x43 && u(3) == 0x20 -> "ape"
            data.size >= 4 && u(0) == 0x77 && u(1) == 0x76 && u(2) == 0x70 && u(3) == 0x6B -> "wavpack"
            data.size >= 4 && u(0) == 0x46 && u(1) == 0x4F && u(2) == 0x52 && u(3) == 0x4D -> "aiff"
            data.size >= 4 && u(0) == 0x44 && u(1) == 0x53 && u(2) == 0x44 && u(3) == 0x20 -> "dsd"
            else -> "unknown"
        }
    }

    /**
     * 真实可写判断（同 LyricsEmbedder）：
     * Android 11+ 重写共享存储音频文件需 All Files Access，canWrite() 会误判。
     */
    private fun canWriteAudioFile(file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager()
        }
        return file.canWrite()
    }

    // ---- FLAC streaming ----
    // Only reads metadata blocks into memory, audio data is copied via stream
    private fun embedFlacStream(file: File, coverBytes: ByteArray): EmbedResult {
        val raf = RandomAccessFile(file, "r")
        return try {
            // Read "fLaC" marker
            val marker = ByteArray(4)
            raf.read(marker)
            if (marker[0] != 0x66.toByte() || marker[1] != 0x4C.toByte()
                || marker[2] != 0x61.toByte() || marker[3] != 0x43.toByte()) {
                return EmbedResult.Failure("Not a valid FLAC file")
            }

            // Collect metadata blocks (they're small �?usually < 8KB total)
            val metaBlocks = mutableListOf<ByteArray>()
            var lastBlock = false

            while (!lastBlock && raf.filePointer < raf.length()) {
                if (raf.filePointer >= MAX_METADATA_TOTAL) {
                    return EmbedResult.Failure("FLAC metadata too large")
                }
                val header = raf.readUnsignedByte()
                if (header == 0xFF) break // audio frames
                lastBlock = (header and 0x80) != 0
                val blockType = header and 0x7F
                val b0 = raf.readUnsignedByte()
                val b1 = raf.readUnsignedByte()
                val b2 = raf.readUnsignedByte()
                val blockSize = (b0 shl 16) or (b1 shl 8) or b2
                if (blockSize > MAX_METADATA_BLOCK || blockSize > raf.length() - raf.filePointer) {
                    return EmbedResult.Failure("Invalid FLAC block size: $blockSize")
                }
                if (blockType == 6) {
                    // 【V8.107】已有 PICTURE：不读进内存直接跳过，稍后统一写新封面替换。
                    // 旧代码在这里直接 return Success（假成功：既不写入也不替换）。
                    DebugLog.v(TAG, "existing PICTURE ${blockSize}B -> will be replaced")
                    raf.seek(raf.filePointer + blockSize)
                    continue
                }

                val blockData = ByteArray(4 + blockSize)
                blockData[0] = header.toByte()
                blockData[1] = b0.toByte()
                blockData[2] = b1.toByte()
                blockData[3] = b2.toByte()
                raf.readFully(blockData, 4, blockSize)
                metaBlocks.add(blockData)
            }

            if (metaBlocks.isEmpty()) return EmbedResult.Failure("No FLAC metadata blocks found")

            val audioStart = raf.filePointer

            // Build PICTURE block
            val picBlock = buildFlacPictureBlock(coverBytes)

            // Update last meta block header: clear is_last flag
            val lastBlockData = metaBlocks.last()
            lastBlockData[0] = (lastBlockData[0].toInt() and 0x7F).toByte() // clear bit 7

            // Write to temp file
            val tempFile = File(file.absolutePath + ".tmp")
            try {
                FileOutputStream(tempFile).use { out ->
                    out.write(marker)
                    for (block in metaBlocks) out.write(block)
                    out.write(picBlock)

                    // Stream audio data in 64KB chunks
                    val buf = ByteArray(65536)
                    raf.seek(audioStart)
                    var n: Int
                    while (raf.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                    }
                }
                // Atomic replace
                raf.close()
                if (!tempFile.renameTo(file)) {
                    tempFile.delete()
                    return EmbedResult.Failure("Failed to replace file")
                }
                EmbedResult.Success
            } catch (e: Exception) {
                tempFile.delete()
                throw e
            }
        } finally {
            try { raf.close() } catch (_: Exception) {}
        }
    }

    private fun buildFlacPictureBlock(imageBytes: ByteArray): ByteArray {
        val mime = "image/jpeg".toByteArray(StandardCharsets.US_ASCII)
        val desc = "".toByteArray(StandardCharsets.US_ASCII)
        var width = 500; var height = 500; var cd = 24
        if (imageBytes.size > 100 && imageBytes[0] == 0xFF.toByte() && imageBytes[1] == 0xD8.toByte()) {
            var i = 2
            while (i < imageBytes.size - 9) {
                if (imageBytes[i] == 0xFF.toByte() && imageBytes[i + 1] == 0xC0.toByte()) {
                    height = ((imageBytes[i + 5].toInt() and 0xFF) shl 8) or (imageBytes[i + 6].toInt() and 0xFF)
                    width = ((imageBytes[i + 7].toInt() and 0xFF) shl 8) or (imageBytes[i + 8].toInt() and 0xFF)
                    cd = imageBytes[i + 4].toInt() and 0xFF
                    break
                }
                i += ((imageBytes[i + 2].toInt() and 0xFF) shl 8 or (imageBytes[i + 3].toInt() and 0xFF)) + 2
            }
        }
        val bos = ByteArrayOutputStream()
        bos.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(3).array()) // type: front cover
        bos.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(mime.size).array()); bos.write(mime)
        bos.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(desc.size).array()); bos.write(desc)
        bos.write(ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).putInt(width).putInt(height).putInt(cd).putInt(0).array())
        bos.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(imageBytes.size).array()); bos.write(imageBytes)
        val body = bos.toByteArray()
        val header = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
            .put((0x80 or 6).toByte()).put((body.size shr 16).toByte())
            .put(((body.size shr 8) and 0xFF).toByte()).put((body.size and 0xFF).toByte())
        header.rewind()
        return header.array() + body
    }

    // ---- MP3 streaming ----
    // ID3v2 tag is at the beginning. Read tag, audio is copied via stream.
    private fun embedMp3Stream(file: File, coverBytes: ByteArray): EmbedResult {
        val raf = RandomAccessFile(file, "r")
        return try {
            val first3 = ByteArray(3)
            if (raf.length() >= 3) {
                raf.read(first3)
            }
            val hasId3v2 = first3[0] == 0x49.toByte() && first3[1] == 0x44.toByte() && first3[2] == 0x33.toByte()

            var existingId3: ByteArray? = null
            var id3Size = 0
            var audioStart = 0L

            if (hasId3v2 && raf.length() >= 10) {
                val sizeBytes = ByteArray(4)
                raf.seek(6); raf.read(sizeBytes)
                id3Size = synchSafeInt(sizeBytes[0], sizeBytes[1], sizeBytes[2], sizeBytes[3]) + 10
                audioStart = id3Size.toLong()
                if (id3Size <= 262144 && id3Size <= raf.length()) { // max 256KB tag
                    raf.seek(0)
                    existingId3 = ByteArray(id3Size)
                    raf.readFully(existingId3)
                } else {
                    audioStart = 0 // corrupt tag, skip
                }
            }

            val apicBody = buildId3ApicFrame(coverBytes)
            var newTagSize: Int
            var tagHeader: ByteArray

            if (existingId3 != null && existingId3.size > 10) {
                val stripped = stripId3Frame(existingId3, "APIC")
                newTagSize = (stripped.size - 10) + apicBody.size
                tagHeader = ByteArray(10)
                tagHeader[0] = 'I'.code.toByte(); tagHeader[1] = 'D'.code.toByte(); tagHeader[2] = '3'.code.toByte()
                tagHeader[3] = 3; tagHeader[4] = 0; tagHeader[5] = 0
                writeSynchSafeInt(tagHeader, 6, newTagSize)

                val tempFile = File(file.absolutePath + ".tmp")
                try {
                    FileOutputStream(tempFile).use { out ->
                        out.write(tagHeader)
                        if (stripped.size > 10) out.write(stripped, 10, stripped.size - 10)
                        out.write(apicBody)
                        // Stream audio
                        raf.seek(audioStart)
                        val buf = ByteArray(65536)
                        var n: Int
                        while (raf.read(buf).also { n = it } != -1) out.write(buf, 0, n)
                    }
                    raf.close()
                    if (!tempFile.renameTo(file)) { tempFile.delete(); return EmbedResult.Failure("Failed to replace file") }
                    EmbedResult.Success
                } catch (e: Exception) {
                    tempFile.delete()
                    throw e
                }
            } else {
                newTagSize = apicBody.size
                tagHeader = ByteArray(10)
                tagHeader[0] = 'I'.code.toByte(); tagHeader[1] = 'D'.code.toByte(); tagHeader[2] = '3'.code.toByte()
                tagHeader[3] = 3; tagHeader[4] = 0; tagHeader[5] = 0
                writeSynchSafeInt(tagHeader, 6, newTagSize)

                val tempFile = File(file.absolutePath + ".tmp")
                try {
                    FileOutputStream(tempFile).use { out ->
                        out.write(tagHeader)
                        out.write(apicBody)
                        raf.seek(audioStart)
                        val buf = ByteArray(65536)
                        var n: Int
                        while (raf.read(buf).also { n = it } != -1) out.write(buf, 0, n)
                    }
                    raf.close()
                    if (!tempFile.renameTo(file)) { tempFile.delete(); return EmbedResult.Failure("Failed to replace file") }
                    EmbedResult.Success
                } catch (e: Exception) {
                    tempFile.delete()
                    throw e
                }
            }
        } finally {
            try { raf.close() } catch (_: Exception) {}
        }
    }

    private fun buildId3ApicFrame(imageBytes: ByteArray): ByteArray {
        val mime = "image/jpeg".toByteArray(StandardCharsets.US_ASCII)
        val desc = "".toByteArray(StandardCharsets.US_ASCII)
        // 【V9.46修复】旧代码 frameBodySize 少算了 picture-type(1) 和 desc 结尾 NUL(1) 共 2 字节：
        // 实际写入 = 1(encoding) + mime + 1(NUL) + 1(picture type) + desc + 1(NUL) + image。
        // 播放器按偏小的 size 截断，JPEG 尾部被吃掉 → "Input was incomplete"、封面写不进去。
        val frameBodySize = 1 + mime.size + 1 + 1 + desc.size + 1 + imageBytes.size
        val bos = ByteArrayOutputStream()
        bos.write("APIC".toByteArray(StandardCharsets.US_ASCII))
        bos.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(frameBodySize).array())
        bos.write(ByteArray(2)) // flags
        bos.write(0) // text encoding
        bos.write(mime); bos.write(0)
        bos.write(3) // front cover
        bos.write(desc); bos.write(0)
        bos.write(imageBytes)
        return bos.toByteArray()
    }

    private fun stripId3Frame(tag: ByteArray, frameId: String): ByteArray {
        val bos = ByteArrayOutputStream()
        bos.write(tag, 0, 10)
        var pos = 10
        while (pos + 10 <= tag.size) {
            if (tag[pos] == 0.toByte()) break
            val size = ((tag[pos + 4].toInt() and 0xFF) shl 24) or
                ((tag[pos + 5].toInt() and 0xFF) shl 16) or
                ((tag[pos + 6].toInt() and 0xFF) shl 8) or (tag[pos + 7].toInt() and 0xFF)
            val id = String(tag, pos, 4, StandardCharsets.US_ASCII)
            if (id != frameId) bos.write(tag, pos, 10 + size)
            pos += 10 + size
        }
        return bos.toByteArray()
    }

    private fun synchSafeInt(b0: Byte, b1: Byte, b2: Byte, b3: Byte): Int =
        ((b0.toInt() and 0xFF) shl 21) or ((b1.toInt() and 0xFF) shl 14) or
            ((b2.toInt() and 0xFF) shl 7) or (b3.toInt() and 0xFF)

    private fun writeSynchSafeInt(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value shr 21) and 0x7F).toByte()
        buf[offset + 1] = ((value shr 14) and 0x7F).toByte()
        buf[offset + 2] = ((value shr 7) and 0x7F).toByte()
        buf[offset + 3] = (value and 0x7F).toByte()
    }

    // ============================================================
    // 【V9.44】M4A / MP4 封面写入：moov → udta → meta → ilst → covr
    // 用临时文件 + 原子替换：任何一步失败都保留原文件不动，绝不损坏曲库。
    // meta 是 FullBox，子 atom 从 header+4(version/flags) 开始，解析时需跳过。
    // ============================================================
    // 【V9.45】只把 moov atom 读进内存（正常几十 KB），音频数据流式复制。
    // moov 上限 64MB 仅防损坏/恶意文件，与歌曲总大小无关——221MB 的歌也不会 OOM。
    private const val MAX_MOOV_BYTES = 64 * 1024 * 1024

    private data class Mp4Atom(val type: String, val start: Int, val size: Int, val headerSize: Int) {
        val end: Int get() = start + size
        val bodyStart: Int get() = start + headerSize
    }

    private fun u32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

    private fun be32(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(v).array()

    private fun mp4Box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(be32(8 + payload.size))
        out.write(type.toByteArray(StandardCharsets.US_ASCII))
        out.write(payload)
        return out.toByteArray()
    }

    /** 解析 [start, end) 区间内的相邻 box；遇到损坏/64-bit 超界即停止（容错）。 */
    private fun parseMp4Boxes(b: ByteArray, start: Int, end: Int): List<Mp4Atom> {
        val out = mutableListOf<Mp4Atom>()
        var p = start
        while (p + 8 <= end) {
            val size32 = u32(b, p)
            var header = 8
            var size: Long = size32
            if (size32 == 1L) {
                if (p + 16 > end) break
                var ext = 0L
                for (k in 0 until 8) ext = (ext shl 8) or (b[p + 8 + k].toLong() and 0xFF)
                size = ext
                header = 16
            } else if (size32 == 0L) {
                size = (end - p).toLong()
            }
            if (size < header || size > Int.MAX_VALUE || p + size > end) break
            val type = String(b, p + 4, 4, StandardCharsets.US_ASCII)
            out.add(Mp4Atom(type, p, size.toInt(), header))
            p += size.toInt()
        }
        return out
    }

    private fun buildMp4CovrAtom(image: ByteArray): ByteArray {
        val isPng = image.size >= 8 && image[0] == 0x89.toByte() && image[1] == 0x50.toByte() &&
            image[2] == 0x4E.toByte() && image[3] == 0x47.toByte()
        val typeCode = if (isPng) 0x0000000E else 0x0000000D // 0x0D=JPEG, 0x0E=PNG
        val body = ByteArrayOutputStream()
        body.write(be32(typeCode))
        body.write(be32(0)) // locale
        body.write(image)
        return mp4Box("covr", mp4Box("data", body.toByteArray()))
    }

    private fun buildMetaWithCovr(covr: ByteArray): ByteArray {
        // meta = header + [4B version/flags] + ilst(covr)
        val body = ByteArrayOutputStream()
        body.write(be32(0)) // version + flags
        body.write(mp4Box("ilst", covr))
        return mp4Box("meta", body.toByteArray())
    }

    /** 重建 ilst：保留其它 atom，covr 只留一个（替换首个、删除重复）。 */
    private fun replaceCovrInIlst(b: ByteArray, ilst: Mp4Atom, covr: ByteArray): ByteArray {
        val children = parseMp4Boxes(b, ilst.bodyStart, ilst.end)
        val body = ByteArrayOutputStream()
        var written = false
        for (c in children) {
            if (c.type == "covr") {
                if (!written) { body.write(covr); written = true }
            } else {
                body.write(b, c.start, c.size)
            }
        }
        if (!written) body.write(covr)
        return mp4Box("ilst", body.toByteArray())
    }

    private fun replaceCovrInMeta(b: ByteArray, meta: Mp4Atom, covr: ByteArray): ByteArray? {
        // meta 是 FullBox：子 atom 从 bodyStart+4 开始
        val childStart = meta.bodyStart + 4
        if (childStart > meta.end) return null
        val children = parseMp4Boxes(b, childStart, meta.end)
        val ilstIdx = children.indexOfFirst { it.type == "ilst" }
        val body = ByteArrayOutputStream()
        body.write(b, meta.bodyStart, 4) // 原样保留 version/flags
        for (i in children.indices) {
            val c = children[i]
            if (i == ilstIdx) {
                body.write(replaceCovrInIlst(b, c, covr))
            } else {
                body.write(b, c.start, c.size)
            }
        }
        if (ilstIdx < 0) body.write(mp4Box("ilst", covr))
        return mp4Box("meta", body.toByteArray())
    }

    private fun replaceCovrInUdta(b: ByteArray, udta: Mp4Atom, covr: ByteArray): ByteArray? {
        val children = parseMp4Boxes(b, udta.bodyStart, udta.end)
        val metaIdx = children.indexOfFirst { it.type == "meta" }
        val newMeta = if (metaIdx >= 0) replaceCovrInMeta(b, children[metaIdx], covr)
                      else buildMetaWithCovr(covr) ?: return null
        val body = ByteArrayOutputStream()
        for (i in children.indices) {
            if (i == metaIdx) body.write(newMeta) else body.write(b, children[i].start, children[i].size)
        }
        if (metaIdx < 0) body.write(newMeta)
        return mp4Box("udta", body.toByteArray())
    }

    private fun replaceCovrInMoov(b: ByteArray, moov: Mp4Atom, covr: ByteArray): ByteArray? {
        val children = parseMp4Boxes(b, moov.bodyStart, moov.end)
        if (children.isEmpty()) return null
        val udtaIdx = children.indexOfFirst { it.type == "udta" }
        val newUdta = if (udtaIdx >= 0) replaceCovrInUdta(b, children[udtaIdx], covr)
                      else mp4Box("udta", buildMetaWithCovr(covr)) ?: return null
        val body = ByteArrayOutputStream()
        for (i in children.indices) {
            if (i == udtaIdx) body.write(newUdta) else body.write(b, children[i].start, children[i].size)
        }
        if (udtaIdx < 0) body.write(newUdta)
        return mp4Box("moov", body.toByteArray())
    }

    /**
     * 【V9.47重写】修正 faststart 布局(ftyp→moov→mdat)媒体数据块的绝对偏移 stco/co64。
     *
     * 核心公式：shift = 写入后 mdat 数据起点 − 当前最小 stco。
     *  - 未损坏文件：min(stco)=原 mdat 数据起点，写入后 mdat 后移 delta → shift=delta ✓
     *  - 已被旧版写坏的文件：min(stco) 偏小（少了上次插入的 covr 大小），
     *    公式会把这部分一起补回 ✓ —— 这是 V9.46 只做「+delta」修不好的关键。
     *
     * 只对 moov 在 mdat 之前(faststart)的文件生效；moov 在末尾时 mdat 不受影响，直接返回。
     * 整组无差别平移，不用逐条判断（逐条判断在已损坏文件上会跳过修复，越修越坏）。
     *
     * @param moov              待修改 moov（原地改）
     * @param newMdatDataStart  写入后 mdat 数据区的文件绝对起点 = mdatStart + header + delta
     */
    private fun fixMp4ChunkOffsets(moov: ByteArray, newMdatDataStart: Long): Long {
        data class Entry(val pos: Int, val is64: Boolean)
        val entries = mutableListOf<Entry>()
        var minOff = Long.MAX_VALUE
        fun collect(start: Int, end: Int, depth: Int) {
            if (depth > 10) return
            var p = start
            while (p + 8 <= end) {
                val size32 = u32(moov, p)
                var size = size32
                var header = 8
                if (size32 == 1L) {
                    if (p + 16 > end) break
                    var ext = 0L
                    for (k in 0 until 8) ext = (ext shl 8) or (moov[p + 8 + k].toLong() and 0xFF)
                    size = ext; header = 16
                } else if (size32 == 0L) {
                    size = (end - p).toLong()
                }
                if (size < header || size > Int.MAX_VALUE || p + size > end) break
                val sz = size.toInt()
                val type = String(moov, p + 4, 4, StandardCharsets.US_ASCII)
                if (type == "stco" || type == "co64") {
                    val body = p + header
                    if (body + 8 <= p + sz) {
                        val count = u32(moov, body + 4).toInt()
                        val es = if (type == "stco") 4 else 8
                        var e = body + 8
                        var i = 0
                        while (i < count && e + es <= p + sz) {
                            val v = if (type == "stco") u32(moov, e) else {
                                var x = 0L
                                for (k in 0 until 8) x = (x shl 8) or (moov[e + k].toLong() and 0xFF)
                                x
                            }
                            if (v > 0 && v < minOff) minOff = v
                            entries.add(Entry(e, type == "co64"))
                            e += es; i++
                        }
                    }
                }
                if (type == "moov" || type == "trak" || type == "mdia" ||
                    type == "minf" || type == "stbl" || type == "edts") {
                    collect(p + header, p + sz, depth + 1)
                }
                p += sz
            }
        }
        collect(0, moov.size, 0)
        if (entries.isEmpty() || minOff == Long.MAX_VALUE) return 0L

        val shift = newMdatDataStart - minOff
        if (shift == 0L) return 0L // 幂等：已对齐，无需改动
        // 安全护栏：shift 必须非负且合理（不超过 256MB），否则放弃修改避免损坏
        if (shift < 0 || shift > 256L * 1024 * 1024) {
            DebugLog.v("CoverEmbed", "fixChunkOffsets SKIP unreasonable shift=$shift minOff=$minOff")
            return 0L
        }
        for (en in entries) {
            var cur = if (en.is64) {
                var x = 0L
                for (k in 0 until 8) x = (x shl 8) or (moov[en.pos + k].toLong() and 0xFF)
                x
            } else u32(moov, en.pos)
            cur += shift
            if (en.is64) {
                for (k in 0 until 8) moov[en.pos + k] = ((cur shr (56 - 8 * k)) and 0xFF).toByte()
            } else {
                val b = be32(cur.toInt())
                for (k in 0 until 4) moov[en.pos + k] = b[k]
            }
        }
        DebugLog.v("CoverEmbed", "fixChunkOffsets faststart entries=${entries.size} minOff=$minOff newStart=$newMdatDataStart shift=$shift")
        return shift
    }

    /**
     * 【V9.48】独立修复已被旧版写坏的 faststart M4A：只修正 stco/co64 偏移，不动封面、不动音频。
     * 判据：moov 在 mdat 前，且 min(stco) 未对齐到 mdat 数据起点 → 错位。
     * 幂等：已正常的文件 fixMp4ChunkOffsets 返回 0，直接 Healthy 不写盘。
     * 只对 m4a 调用；其它格式返回 Failure 让 UI 跳过。
     */
    fun repairM4aOffsets(context: Context, filePath: String): RepairResult {
        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return RepairResult.Failure("Cannot read")
        if (!canWriteAudioFile(file)) return RepairResult.Failure("No write permission")
        val raf = RandomAccessFile(file, "r")
        try {
            val total = raf.length()
            if (total < 16) return RepairResult.Failure("Too small")
            // 确认是 m4a（ftyp 魔数）
            val head16 = ByteArray(16)
            raf.seek(0); raf.readFully(head16, 0, minOf(16, total).toInt())
            val isM4a = head16.size >= 8 && head16[4] == 0x66.toByte() && head16[5] == 0x74.toByte() &&
                head16[6] == 0x79.toByte() && head16[7] == 0x70.toByte()
            if (!isM4a) return RepairResult.Failure("Not M4A")

            // 扫描顶层 atom 定位 moov / mdat
            var pos = 0L
            var moovStart = -1L; var moovEnd = -1L
            var mdatStart = -1L; var mdatHeader = 8
            val head = ByteArray(16)
            while (pos + 8 <= total) {
                raf.seek(pos); raf.readFully(head, 0, 8)
                var size = u32(head, 0); var headerSize = 8
                if (size == 1L) {
                    if (pos + 16 > total) break
                    raf.readFully(head, 8, 8)
                    var ext = 0L
                    for (k in 0 until 8) ext = (ext shl 8) or (head[8 + k].toLong() and 0xFF)
                    size = ext; headerSize = 16
                } else if (size == 0L) {
                    size = total - pos
                }
                if (size < headerSize || pos + size > total) break
                val type = String(head, 4, 4, StandardCharsets.US_ASCII)
                if (type == "moov" && size <= MAX_MOOV_BYTES) { moovStart = pos; moovEnd = pos + size }
                if (type == "mdat" && mdatStart < 0) { mdatStart = pos; mdatHeader = headerSize }
                pos += size
            }
            // moov 在末尾的布局不会因写封面错位，直接判健康
            if (moovStart < 0 || mdatStart < 0 || moovStart > mdatStart) return RepairResult.Healthy

            val moovBytes = ByteArray((moovEnd - moovStart).toInt())
            raf.seek(moovStart); raf.readFully(moovBytes)
            val mdatDataStart = mdatStart + mdatHeader
            val shift = fixMp4ChunkOffsets(moovBytes, mdatDataStart)
            if (shift == 0L) return RepairResult.Healthy

            // 流式写回：[0,moovStart) + 修正moov + [moovEnd,total)
            val temp = File(file.absolutePath + ".repair.tmp")
            try {
                FileOutputStream(temp).use { out ->
                    copyRange(raf, out, 0L, moovStart)
                    out.write(moovBytes)
                    copyRange(raf, out, moovEnd, total)
                }
            } catch (e: Exception) {
                temp.delete()
                return RepairResult.Failure("Write failed: ${e.message}")
            }
            if (!temp.renameTo(file)) { temp.delete(); return RepairResult.Failure("Replace failed") }
            DebugLog.v("CoverEmbed", "repairM4aOffsets FIXED ${file.name} shift=$shift")
            return RepairResult.Fixed
        } catch (e: OutOfMemoryError) {
            return RepairResult.Failure("Out of memory")
        } catch (e: Exception) {
            return RepairResult.Failure(e.message ?: "Unknown")
        } finally {
            try { raf.close() } catch (_: Exception) {}
        }
    }

    /**
     * 【V9.45 流式重写】只把 moov atom 读进内存（几 KB~几十 KB），音频数据在文件层面
     * 以 64KB 缓冲流式复制。内存占用与歌曲总大小无关，221MB 的歌也不会 OOM。
     * 临时文件 + 原子替换：任何异常都保留原文件。
     */
    private fun embedM4aStream(file: File, coverBytes: ByteArray): EmbedResult {
        val raf = RandomAccessFile(file, "r")
        try {
            val total = raf.length()
            if (total < 16) return EmbedResult.Failure("M4A too small")

            // 1) 只扫描顶层 atom 头（每次读 16 字节），定位 moov 和 mdat，不读音频数据
            var pos = 0L
            var moovStart = -1L
            var moovEnd = -1L
            var mdatStart = -1L
            var mdatHeader = 8
            val head = ByteArray(16)
            while (pos + 8 <= total) {
                raf.seek(pos)
                raf.readFully(head, 0, 8)
                var size = u32(head, 0)
                var headerSize = 8
                if (size == 1L) {
                    if (pos + 16 > total) break
                    raf.readFully(head, 8, 8)
                    var ext = 0L
                    for (k in 0 until 8) ext = (ext shl 8) or (head[8 + k].toLong() and 0xFF)
                    size = ext
                    headerSize = 16
                } else if (size == 0L) {
                    size = total - pos
                }
                if (size < headerSize || pos + size > total) break
                val type = String(head, 4, 4, StandardCharsets.US_ASCII)
                if (type == "moov" && size <= MAX_MOOV_BYTES) {
                    moovStart = pos
                    moovEnd = pos + size
                }
                if (type == "mdat" && mdatStart < 0) {
                    mdatStart = pos
                    mdatHeader = headerSize
                }
                pos += size
            }
            if (moovStart < 0) return EmbedResult.Failure("M4A: no usable moov atom")

            // 2) 只把 moov 读进内存并重建 atom 树
            raf.seek(moovStart)
            val moovBytes = ByteArray((moovEnd - moovStart).toInt())
            raf.readFully(moovBytes)
            val moovAtom = Mp4Atom("moov", 0, moovBytes.size, 8)
            val newMoov = replaceCovrInMoov(moovBytes, moovAtom, buildMp4CovrAtom(coverBytes))
                ?: return EmbedResult.Failure("M4A: malformed atom tree")

            // 【V9.47修复】faststart(moov 在 mdat 前)：moov 变大 delta 会把 mdat 整体后移 delta，
            // 必须同步 stco/co64；否则音频错位 → 无声/杂音(AAC 0x4006)。用统一公式还能修复
            // 已被旧版写坏的文件（min(stco) 对齐到写入后 mdat 数据起点）。moov 在末尾则不改。
            if (mdatStart >= 0 && moovStart < mdatStart) {
                val delta = newMoov.size - moovBytes.size
                val newMdatDataStart = mdatStart + mdatHeader + delta
                fixMp4ChunkOffsets(newMoov, newMdatDataStart)
            }

            // 3) 流式写临时文件：[0,moovStart) + 新moov + [moovEnd,total)
            //    用 64KB 缓冲分段复制音频，全程不把整首歌载入内存
            val temp = File(file.absolutePath + ".tmp")
            try {
                FileOutputStream(temp).use { out ->
                    copyRange(raf, out, 0L, moovStart)
                    out.write(newMoov)
                    copyRange(raf, out, moovEnd, total)
                }
            } catch (e: Exception) {
                temp.delete()
                return EmbedResult.Failure("Write M4A failed: ${e.message}")
            }
            if (!temp.renameTo(file)) {
                temp.delete()
                return EmbedResult.Failure("Failed to replace M4A file")
            }
            return EmbedResult.Success
        } catch (e: OutOfMemoryError) {
            return EmbedResult.Failure("M4A: out of memory (moov too large)")
        } catch (e: Exception) {
            return EmbedResult.Failure("M4A failed: ${e.message}")
        } finally {
            try { raf.close() } catch (_: Exception) {}
        }
    }

    /** 把 raf 的 [start,end) 区间以 64KB 缓冲流式写出，内存恒定。 */
    private fun copyRange(raf: RandomAccessFile, out: FileOutputStream, start: Long, end: Long) {
        if (start >= end) return
        raf.seek(start)
        val buf = ByteArray(65536)
        var left = end - start
        while (left > 0) {
            val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n <= 0) break
            out.write(buf, 0, n)
            left -= n
        }
    }
}

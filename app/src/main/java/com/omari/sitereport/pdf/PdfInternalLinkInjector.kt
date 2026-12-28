package com.omari.sitereport.pdf

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class PdfInternalLink(
    val sourcePageNumber: Int, // 1-based page index
    val rectLeft: Float,       // Android Canvas coordinates (origin top-left)
    val rectTop: Float,
    val rectRight: Float,
    val rectBottom: Float,
    val targetPageNumber: Int, // 1-based page index
    val targetTopY: Float      // Android Canvas top-down Y coordinate
)

/**
 * Pure-Kotlin PDF 1.4 incremental-update writer that appends internal clickable
 * `/Subtype /Link` `/Dest` annotations to a standard `PdfDocument` output file
 * without requiring any third-party PDF SDK.
 *
 * If the input file does not use a classic uncompressed xref table (or contains
 * unexpected structure), injection is skipped safely without altering the PDF.
 */
object PdfInternalLinkInjector {

    fun injectLinks(
        pdfFile: File,
        pageHeightPts: Float,
        links: List<PdfInternalLink>
    ): Boolean {
        if (links.isEmpty() || !pdfFile.exists() || pdfFile.length() <= 0L) return false
        return runCatching {
            val rawBytes = pdfFile.readBytes()
            val updated = buildIncrementalUpdate(rawBytes, pageHeightPts, links) ?: return false
            FileOutputStream(pdfFile, true).use { out ->
                out.write(updated)
            }
            true
        }.getOrDefault(false)
    }

    internal fun buildIncrementalUpdate(
        pdfBytes: ByteArray,
        pageHeightPts: Float,
        links: List<PdfInternalLink>
    ): ByteArray? {
        if (links.isEmpty() || pdfBytes.isEmpty()) return null
        val text = String(pdfBytes, Charsets.ISO_8859_1)

        // 1. Locate final startxref offset
        val startXrefMatch = Regex("""startxref\s+(\d+)\s+%%EOF""").findAll(text).lastOrNull()
            ?: return null
        val prevXrefOffset = startXrefMatch.groupValues[1].toIntOrNull() ?: return null
        if (prevXrefOffset <= 0 || prevXrefOffset >= pdfBytes.size) return null

        // 2. Parse trailer /Size and /Root from the tail section
        val tailSection = text.substring(prevXrefOffset)
        val trailerIdx = tailSection.indexOf("trailer")
        if (trailerIdx < 0) return null
        val trailerDict = extractDictionary(tailSection, trailerIdx) ?: return null
        val prevSize = Regex("""/Size\s+(\d+)""").find(trailerDict)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null
        val rootObjNum = Regex("""/Root\s+(\d+)\s+0\s+R""").find(trailerDict)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null

        // 3. Parse xref chain (supports existing incremental updates via /Prev)
        val objOffsets = mutableMapOf<Int, Int>()
        parseXrefChain(text, prevXrefOffset, objOffsets, mutableSetOf())
        if (objOffsets.isEmpty()) return null

        // 4. Resolve /Root -> /Pages -> ordered leaf /Page object numbers
        val rootDict = readObjectDictionary(text, objOffsets, rootObjNum) ?: return null
        val pagesRootObjNum = Regex("""/Pages\s+(\d+)\s+0\s+R""").find(rootDict)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null

        val pageObjNums = mutableListOf<Int>()
        collectPageObjects(text, objOffsets, pagesRootObjNum, pageObjNums, mutableSetOf())
        if (pageObjNums.isEmpty()) return null

        // 5. Filter valid links & allocate new annotation object numbers
        val validLinks = links.filter { link ->
            link.sourcePageNumber in 1..pageObjNums.size &&
                link.targetPageNumber in 1..pageObjNums.size &&
                link.rectRight > link.rectLeft &&
                link.rectBottom > link.rectTop
        }
        if (validLinks.isEmpty()) return null

        var nextObjNum = maxOf(prevSize, (objOffsets.keys.maxOrNull() ?: 0) + 1)
        val newObjects = linkedMapOf<Int, String>()
        val annotsByPageObj = linkedMapOf<Int, MutableList<Int>>()

        validLinks.forEach { link ->
            val sourcePageObj = pageObjNums[link.sourcePageNumber - 1]
            val targetPageObj = pageObjNums[link.targetPageNumber - 1]

            val llx = link.rectLeft.coerceIn(0f, 10_000f)
            val urx = link.rectRight.coerceIn(llx + 1f, 10_000f)
            val lly = (pageHeightPts - link.rectBottom).coerceIn(0f, pageHeightPts)
            val ury = (pageHeightPts - link.rectTop).coerceIn(lly + 1f, pageHeightPts)
            val destY = (pageHeightPts - link.targetTopY).coerceIn(0f, pageHeightPts)

            val annotObjNum = nextObjNum++
            val annotDict = String.format(
                Locale.US,
                "<< /Type /Annot /Subtype /Link /Rect [%.2f %.2f %.2f %.2f] /Border [0 0 0] /Dest [%d 0 R /XYZ 0 %.2f null] >>",
                llx, lly, urx, ury, targetPageObj, destY
            )
            newObjects[annotObjNum] = annotDict
            annotsByPageObj.getOrPut(sourcePageObj) { mutableListOf() }.add(annotObjNum)
        }

        // 6. Rewrite modified /Page dictionaries with updated /Annots arrays
        annotsByPageObj.forEach { (pageObjNum, annotObjNums) ->
            val origDict = readObjectDictionary(text, objOffsets, pageObjNum) ?: return null
            val annotRefs = annotObjNums.joinToString(" ") { "$it 0 R" }
            val updatedDict = injectAnnotsIntoPageDict(origDict, annotRefs) ?: return null
            newObjects[pageObjNum] = updatedDict
        }

        // 7. Serialize incremental update bytes with exact byte offsets
        val out = ByteArrayOutputStream()
        fun writeAscii(s: String) {
            out.write(s.toByteArray(Charsets.ISO_8859_1))
        }

        val baseOffset = pdfBytes.size
        writeAscii("\n")

        val updatedOffsets = sortedMapOf<Int, Int>()
        newObjects.entries.sortedBy { it.key }.forEach { (objNum, dictContent) ->
            val offset = baseOffset + out.size()
            updatedOffsets[objNum] = offset
            writeAscii("$objNum 0 obj\n$dictContent\nendobj\n")
        }

        val newXrefOffset = baseOffset + out.size()
        writeAscii("xref\n")
        updatedOffsets.forEach { (objNum, offset) ->
            writeAscii("$objNum 1\n")
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offset))
        }

        val newSize = maxOf(prevSize, nextObjNum)
        writeAscii("trailer\n")
        writeAscii("<< /Size $newSize /Root $rootObjNum 0 R /Prev $prevXrefOffset >>\n")
        writeAscii("startxref\n")
        writeAscii("$newXrefOffset\n")
        writeAscii("%%EOF\n")

        return out.toByteArray()
    }

    private fun parseXrefChain(
        text: String,
        xrefOffset: Int,
        outOffsets: MutableMap<Int, Int>,
        visited: MutableSet<Int>
    ) {
        if (xrefOffset <= 0 || xrefOffset >= text.length || !visited.add(xrefOffset)) return
        val section = text.substring(xrefOffset)
        if (!section.startsWith("xref")) return

        val trailerIdx = section.indexOf("trailer")
        if (trailerIdx < 0) return

        val xrefBody = section.substring(4, trailerIdx)
        val lines = xrefBody.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var idx = 0
        while (idx < lines.size) {
            val headerParts = lines[idx].split(Regex("\\s+"))
            if (headerParts.size == 2) {
                val startNum = headerParts[0].toIntOrNull()
                val count = headerParts[1].toIntOrNull()
                if (startNum != null && count != null && count >= 0) {
                    idx++
                    for (i in 0 until count) {
                        if (idx >= lines.size) break
                        val entryParts = lines[idx].split(Regex("\\s+"))
                        if (entryParts.size >= 3 && entryParts[2] == "n") {
                            val objNum = startNum + i
                            val offset = entryParts[0].toIntOrNull()
                            if (offset != null && objNum !in outOffsets) {
                                outOffsets[objNum] = offset
                            }
                        }
                        idx++
                    }
                    continue
                }
            }
            idx++
        }

        val trailerDict = extractDictionary(section, trailerIdx)
        val prev = trailerDict?.let { Regex("""/Prev\s+(\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
        if (prev != null && prev > 0) {
            parseXrefChain(text, prev, outOffsets, visited)
        }
    }

    private fun readObjectDictionary(
        text: String,
        objOffsets: Map<Int, Int>,
        objNum: Int
    ): String? {
        val offset = objOffsets[objNum] ?: return null
        if (offset < 0 || offset >= text.length) return null
        val endObjIdx = text.indexOf("endobj", offset)
        if (endObjIdx < 0) return null
        val slice = text.substring(offset, endObjIdx)
        val streamIdx = slice.indexOf("stream")
        val headerPart = if (streamIdx >= 0) slice.substring(0, streamIdx) else slice
        return extractDictionary(headerPart, 0)
    }

    private fun extractDictionary(source: String, startFrom: Int): String? {
        val start = source.indexOf("<<", startFrom)
        if (start < 0) return null
        var depth = 0
        var i = start
        while (i < source.length - 1) {
            val c1 = source[i]
            val c2 = source[i + 1]
            if (c1 == '<' && c2 == '<') {
                depth++
                i += 2
                continue
            }
            if (c1 == '>' && c2 == '>') {
                depth--
                i += 2
                if (depth == 0) {
                    return source.substring(start, i)
                }
                continue
            }
            i++
        }
        return null
    }

    private fun collectPageObjects(
        text: String,
        objOffsets: Map<Int, Int>,
        nodeObjNum: Int,
        outPages: MutableList<Int>,
        visited: MutableSet<Int>
    ) {
        if (!visited.add(nodeObjNum)) return
        val dict = readObjectDictionary(text, objOffsets, nodeObjNum) ?: return
        val isPagesNode = Regex("""/Type\s*/Pages\b""").containsMatchIn(dict)
        if (isPagesNode) {
            val kidsMatch = Regex("""/Kids\s*\[([^\]]*)]""").find(dict) ?: return
            val refs = Regex("""(\d+)\s+0\s+R""").findAll(kidsMatch.groupValues[1])
            refs.forEach { m ->
                val childNum = m.groupValues[1].toIntOrNull() ?: return@forEach
                collectPageObjects(text, objOffsets, childNum, outPages, visited)
            }
        } else if (Regex("""/Type\s*/Page\b""").containsMatchIn(dict)) {
            outPages.add(nodeObjNum)
        }
    }

    private fun injectAnnotsIntoPageDict(pageDict: String, newAnnotRefs: String): String? {
        val annotsRegex = Regex("""/Annots\s*\[([^\]]*)]""")
        val existingMatch = annotsRegex.find(pageDict)
        if (existingMatch != null) {
            val existingInside = existingMatch.groupValues[1].trim()
            val merged = if (existingInside.isEmpty()) newAnnotRefs else "$existingInside $newAnnotRefs"
            return pageDict.replaceRange(existingMatch.range, "/Annots [$merged]")
        }
        val closeIdx = pageDict.lastIndexOf(">>")
        if (closeIdx < 0) return null
        return pageDict.substring(0, closeIdx) + " /Annots [$newAnnotRefs] >>"
    }
}

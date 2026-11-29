package com.phantomvault.gallery

import android.util.Xml
import com.phantomvault.vault.VaultException
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Previews decrypted straight from the encrypted stream - no plaintext temp file is needed. */
object DocPreview {
    fun readText(ins: InputStream, maxBytes: Int = 1_500_000): String {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        var truncated = false
        while (true) {
            val r = ins.read(buf)
            if (r < 0) break
            val take = minOf(r, maxBytes - total)
            bos.write(buf, 0, take)
            total += take
            if (total >= maxBytes) { truncated = true; break }
        }
        return bos.toString("UTF-8") + if (truncated) "\n\n… (preview truncated)" else ""
    }

    fun docxText(ins: InputStream, maxChars: Int = 400_000): String {
        ZipInputStream(ins).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") return parseDocument(zip, maxChars)
                entry = zip.nextEntry
            }
        }
        throw VaultException("This DOCX file has no readable document body.")
    }

    private fun parseDocument(ins: InputStream, maxChars: Int): String {
        val p = Xml.newPullParser()
        p.setInput(ins, null)
        val sb = StringBuilder()
        var inText = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT && sb.length < maxChars) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name.substringAfter(':')) {
                    "t" -> inText = true
                    "tab" -> sb.append('\t')
                    "br" -> sb.append('\n')
                }
                XmlPullParser.END_TAG -> when (p.name.substringAfter(':')) {
                    "t" -> inText = false
                    "p" -> sb.append('\n')
                }
                XmlPullParser.TEXT -> if (inText) sb.append(p.text)
            }
            ev = p.next()
        }
        return sb.toString().trim()
    }
}

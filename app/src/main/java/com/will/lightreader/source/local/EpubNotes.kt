package com.will.lightreader.source.local

import com.will.lightreader.domain.Block
import com.will.lightreader.domain.NoteSpan
import org.jsoup.nodes.Element
import java.net.URLDecoder

/** Resolve against the original document even when the TOC splits it into several chapters. */
internal class EpubNotes(
    private val body: Element,
    private val document: (String) -> Element?,
) {
    private val prefix = "\uE000" + java.util.UUID.randomUUID() + ":"
    private val token = Regex("$prefix([0-9]+)\uE001")

    fun paragraph(element: Element): Block.Paragraph? {
        if (element.selectFirst("a[href]") == null) return null
        // Placeholders survive Jsoup whitespace normalization, ruby removal and identical labels.
        val copy = element.clone()
        val markers = mutableListOf<Pair<String, String>>()
        for (link in copy.select("a[href]")) {
            val note = resolve(link) ?: continue
            val label = HtmlBlocks.plainText(link).ifBlank {
                link.selectFirst("img[alt]")?.attr("alt")?.trim().orEmpty().ifBlank { "〔注〕" }
            }
            link.text("$prefix${markers.size}\uE001")
            markers += label to note
        }
        if (markers.isEmpty()) return null
        val source = HtmlBlocks.plainText(copy)
        val text = StringBuilder()
        val spans = mutableListOf<NoteSpan>()
        var cursor = 0
        for (match in token.findAll(source)) {
            text.append(source, cursor, match.range.first)
            val (label, note) = markers[match.groupValues[1].toInt()]
            val start = text.length
            text.append(label)
            spans += NoteSpan(start, text.length, note)
            cursor = match.range.last + 1
        }
        text.append(source, cursor, source.length)
        return Block.Paragraph(text.toString(), notes = spans)
    }

    private fun resolve(link: Element): String? {
        val href = link.attr("href").trim()
        val path = href.substringBefore('#')
        val fragment = href.substringAfter('#', "")
        if (fragment.isBlank() || path.startsWith("//") || ':' in path) return null
        val id = runCatching { URLDecoder.decode(fragment.replace("+", "%2B"), "UTF-8") }.getOrNull() ?: return null
        val root = if (path.isEmpty()) body else document(path) ?: return null
        val target = root.getElementById(id) ?: root.getElementsByAttributeValue("name", id).firstOrNull() ?: return null
        val container = generateSequence(target) { it.parent() }
            .takeWhile { it != root }.firstOrNull { it.hasType(NOTE_TYPES) }
        val explicit = link.hasType(REF_TYPES) || link.parent()?.hasType(REF_TYPES) == true
        val raised = link.parent()?.normalName() == "sup" || link.selectFirst("sup") != null
        if (container == null && !explicit && !(NOTE_ID.matches(id) && (raised || MARKER.matches(link.text())))) return null
        val block = container ?: when (target.normalName()) {
            "a", "span", "sup" -> target.closest("p,li,aside,dd") ?: target
            else -> target
        }
        val copy = block.clone()
        copy.select("a").filter { it.hasType(BACK_TYPES) || it.text().trim() in BACK_LABELS ||
            (link.id().isNotEmpty() && it.attr("href").substringAfter('#', "") == link.id())
        }.forEach { it.remove() }
        return HtmlBlocks.plainText(copy).takeIf { it.isNotBlank() }
    }

    private fun Element.hasType(types: Set<String>): Boolean =
        listOf(attr("epub:type"), attr("role"), className()).any { value ->
            value.lowercase().split(WHITESPACE).any { it in types }
        }

    private companion object {
        val WHITESPACE = Regex("\\s+")
        val NOTE_ID = Regex("""(?i)(?:_?(?:fn|ftn|en|note|footnote|endnote)|注)[-_.:]?\d+.*""")
        val MARKER = Regex("""[\[【〔(（]?(?:注)?[0-9①-⑳]+[]】〕)）]?""")
        val NOTE_TYPES = setOf("footnote", "endnote", "doc-footnote", "doc-endnote", "duokan-footnote")
        val REF_TYPES = setOf("noteref", "doc-noteref", "footnote-ref", "footnoteref", "duokan-footnote")
        val BACK_TYPES = setOf("backlink", "doc-backlink", "footnote-backref")
        val BACK_LABELS = setOf("↩", "↩︎", "↵", "↑", "返回", "返回正文")
    }
}

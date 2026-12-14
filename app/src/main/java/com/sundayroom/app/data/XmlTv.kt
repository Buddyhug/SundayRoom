package com.sundayroom.app.data

import org.w3c.dom.Element
import java.io.StringReader
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

data class XmlTvProgram(
    val channelId: String,
    val title: String,
    val start: String,
    val end: String
)

data class XmlTvGuide(
    val channelNames: Map<String, String>,
    val programs: List<XmlTvProgram>
) {
    fun programsFor(channel: PlaylistChannel, mappedChannelId: String? = null): List<XmlTvProgram> = programs
        .filter {
            it.channelId == mappedChannelId ||
                it.channelId == channel.id ||
                it.channelId == channel.name
        }
        .sortedBy { startMillis(it.start) ?: Long.MAX_VALUE }

    fun currentProgramFor(
        channel: PlaylistChannel,
        nowMillis: Long = System.currentTimeMillis(),
        mappedChannelId: String? = null
    ): XmlTvProgram? = programsFor(channel, mappedChannelId).firstOrNull { program ->
            val start = startMillis(program.start) ?: return@firstOrNull false
            val end = startMillis(program.end) ?: return@firstOrNull false
            nowMillis in start until end
        }

    fun nextProgramFor(
        channel: PlaylistChannel,
        nowMillis: Long = System.currentTimeMillis(),
        mappedChannelId: String? = null
    ): XmlTvProgram? = programsFor(channel, mappedChannelId).firstOrNull { program ->
            (startMillis(program.start) ?: Long.MAX_VALUE) > nowMillis
        }

    private fun startMillis(value: String): Long? = parseXmlTvTime(value)?.time

    private fun parseXmlTvTime(value: String): Date? {
        val formatter = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply { isLenient = false }
        val position = ParsePosition(0)
        val parsed = formatter.parse(value.trim(), position)
        return parsed?.takeIf { position.index == value.trim().length }
    }
}

object XmlTvParser {
    fun parse(text: String): XmlTvGuide {
        val factory = DocumentBuilderFactory.newInstance().apply {
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            isExpandEntityReferences = false
        }
        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(text)))
        val channelNames = buildMap {
            val channelNodes = document.getElementsByTagName("channel")
            for (index in 0 until channelNodes.length) {
                val channel = channelNodes.item(index) as? Element ?: continue
                val id = channel.getAttribute("id")
                val displayName = channel.getElementsByTagName("display-name")
                    .item(0)
                    ?.textContent
                    ?.trim()
                    .orEmpty()
                if (id.isNotBlank() && displayName.isNotBlank()) put(id, displayName)
            }
        }

        val programs = buildList {
            val programNodes = document.getElementsByTagName("programme")
            for (index in 0 until programNodes.length) {
                val programme = programNodes.item(index) as? Element ?: continue
                val channelId = programme.getAttribute("channel")
                val title = programme.getElementsByTagName("title")
                    .item(0)
                    ?.textContent
                    ?.trim()
                    .orEmpty()
                if (channelId.isNotBlank() && title.isNotBlank()) {
                    add(
                        XmlTvProgram(
                            channelId = channelId,
                            title = title,
                            start = programme.getAttribute("start"),
                            end = programme.getAttribute("stop")
                        )
                    )
                }
            }
        }

        return XmlTvGuide(channelNames = channelNames, programs = programs)
    }
}

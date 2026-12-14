package com.sundayroom.app.data

object GuideMatchCodec {
    fun encode(matches: Map<String, String>): String = matches
        .filter { it.key.isNotBlank() && it.value.isNotBlank() }
        .toSortedMap()
        .entries
        .joinToString("\n") { (channelUrl, guideId) ->
            "${clean(channelUrl)}\t${clean(guideId)}"
        }

    fun decode(text: String): Map<String, String> = text.lineSequence()
        .map { it.split('\t', limit = 2) }
        .filter { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() }
        .associate { it[0] to it[1] }

    private fun clean(value: String): String = value.replace("\t", " ").replace("\n", " ")
}

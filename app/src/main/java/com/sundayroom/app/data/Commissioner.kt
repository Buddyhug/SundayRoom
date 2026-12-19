package com.sundayroom.app.data

import org.json.JSONObject

data class CommissionerPage(val title: String, val lines: List<String>)

object Commissioner {
    const val LIMIT = 128 * 1024

    fun parse(raw: String): List<CommissionerPage> {
        require(raw.length <= LIMIT)
        val pages = JSONObject(raw).getJSONArray("pages")
        require(pages.length() in 1..64)
        return (0 until pages.length()).map { index ->
            val page = pages.getJSONObject(index)
            val title = page.getString("title")
            val rows = page.getJSONArray("lines")
            require(title.isNotBlank() && title.length <= 120 && rows.length() in 1..80)
            CommissionerPage(title, (0 until rows.length()).map {
                rows.getString(it).also { line -> require(line.length <= 300) }
            })
        }
    }
}

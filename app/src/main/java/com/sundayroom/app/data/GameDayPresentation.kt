package com.sundayroom.app.data

/** A score-share graphic, not a projection of winning probability. */
object GameDayPresentation {
    fun scoreShare(mine: Double, opponent: Double): Float? {
        if (!mine.isFinite() || !opponent.isFinite() || mine < 0 || opponent < 0) return null
        val total = mine + opponent
        if (!total.isFinite() || total <= 0) return null
        return (mine / total).toFloat()
    }
}

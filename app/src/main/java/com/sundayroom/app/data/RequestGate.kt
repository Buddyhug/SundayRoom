package com.sundayroom.app.data

import java.util.concurrent.atomic.AtomicLong

class RequestGate {
    private val generation = AtomicLong()

    fun begin(): Long = generation.incrementAndGet()

    fun isCurrent(token: Long): Boolean = generation.get() == token
}

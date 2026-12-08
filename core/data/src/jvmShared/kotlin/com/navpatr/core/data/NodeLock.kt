package com.navpatr.core.data

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

private class JvmNodeLock : NodeLock {
    private val lock = ReentrantLock()

    override fun <T> use(block: () -> T): T = lock.withLock(block)
}

internal actual fun createNodeLock(): NodeLock = JvmNodeLock()

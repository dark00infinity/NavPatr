package com.navpatr.core.data

internal interface NodeLock {
    fun <T> use(block: () -> T): T
}

internal expect fun createNodeLock(): NodeLock

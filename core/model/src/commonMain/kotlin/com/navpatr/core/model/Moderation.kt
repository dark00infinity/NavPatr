package com.navpatr.core.model

import kotlinx.coroutines.flow.StateFlow

/** Why something was reported. Child safety is listed first so it is always two taps away. */
enum class ReportReason { ChildSafety, Abuse, Spam, Other }

/** A report as kept on this phone. Sending it to a server comes with the server work package. */
data class Report(
    val itemId: String,
    val sender: String,
    val kind: String,
    val text: String,
    val reason: ReportReason,
    val atMs: Long,
)

/** Report and block for anything another person posted (Build Spec §9.2). */
interface Moderation {
    val reports: StateFlow<List<Report>>

    /** Records the report and hides the item. */
    fun report(
        itemId: String,
        reason: ReportReason,
    )

    /** Hides everything from whoever posted the item, and stops passing it on. */
    fun block(itemId: String)

    val blockedCount: Int

    fun unblockAll()
}

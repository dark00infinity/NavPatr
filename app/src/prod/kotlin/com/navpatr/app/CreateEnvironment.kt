package com.navpatr.app

import android.content.Context
import com.navpatr.core.model.InMemoryDropRepository
import com.navpatr.core.model.InMemoryPatrRepository

/** Real environment. Until sign-in exists it is empty and cannot post. No sample data. */
@Suppress("UNUSED_PARAMETER") // The peer flavor needs the context.
fun createEnvironment(
    context: Context,
    now: () -> Long = System::currentTimeMillis,
): Environment = Environment(
    drops = InMemoryDropRepository(emptyList(), canPost = false, now = now),
    patrs = InMemoryPatrRepository(emptyList(), canPost = false, now = now),
    contacts = emptyList(),
    areaName = null,
    userName = null,
    isPreview = false,
)

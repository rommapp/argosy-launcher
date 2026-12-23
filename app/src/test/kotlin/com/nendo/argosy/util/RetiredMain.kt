package com.nendo.argosy.util

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.setMain
import kotlin.coroutines.CoroutineContext

private object RetiredMain : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
}

/**
 * Ends a test's hold on the main dispatcher and drops whatever still resumes there afterwards. For a
 * test whose subject loads on [Dispatchers.IO], in place of `resetMain`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun retireMain() = Dispatchers.setMain(RetiredMain)

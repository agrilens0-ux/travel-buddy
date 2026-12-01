package com.travelmate.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Pure helper: how long until the date changes (at least one second, so a timer never spins). */
object TodayLogic {
    fun msUntilNextDay(now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Long {
        val next = now.toLocalDate().plusDays(1).atStartOfDay()
        val ms = java.time.Duration.between(now, next).toMillis()
        return maxOf(1_000L, ms + 1_000L)
    }
}

/**
 * Today's date that does not go stale: it updates when the app returns to the screen and when midnight passes while it stays open,
 * so day-based lines ("today", "tomorrow", days left) are right the morning after.
 */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { val n = LocalDate.now(); if (n != today) today = n } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(today) {
        kotlinx.coroutines.delay(TodayLogic.msUntilNextDay(LocalDateTime.now()))
        today = LocalDate.now()
    }
    return today
}

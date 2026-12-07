package com.hfad.atomgit.notification

import com.hfad.atomgit.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 系统通知点开后，等导航图出现再进入对应详情。 */
@Singleton
class NotificationOpener @Inject constructor() {
    private val _pending = MutableStateFlow<Route?>(null)
    val pending: StateFlow<Route?> = _pending.asStateFlow()

    fun open(route: Route) {
        _pending.value = route
    }

    fun consume() {
        _pending.value = null
    }
}

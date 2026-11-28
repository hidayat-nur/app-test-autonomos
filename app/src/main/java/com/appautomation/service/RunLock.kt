package com.appautomation.service

import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One automation owner at a time: the Test/Rating batches ([AutomationManager]) and the
 * daily pipeline ([com.appautomation.service.daily.DailyRunManager]) must never overlap,
 * because both drive the same accessibility service.
 */
@Singleton
class RunLock @Inject constructor() {
    private val owner = AtomicReference<String?>(null)

    fun tryAcquire(who: String): Boolean = owner.compareAndSet(null, who) || owner.get() == who
    fun release(who: String) { owner.compareAndSet(who, null) }
    fun holder(): String? = owner.get()
    val isHeld: Boolean get() = owner.get() != null
}

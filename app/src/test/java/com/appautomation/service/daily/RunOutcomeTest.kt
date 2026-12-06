package com.appautomation.service.daily

import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.TaskProgress
import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec Fase 1 §2.2: what the run does with each step result. */
class RunOutcomeTest {

    @Test fun `phone or account problem pauses the run once, the task stays pending`() =
        assertEquals(RunOutcome.Pause("Verifikasi usia"), RunOutcome.of(StepResult.Blocked("Verifikasi usia")))

    @Test fun `failures keep their kind`() {
        assertEquals(RunOutcome.Record(TaskProgress(RunStatus.FAILED, permanent = true), "tidak kompatibel"),
            RunOutcome.of(StepResult.Failed("install", "tidak kompatibel", permanent = true)))
        assertEquals(RunOutcome.Record(TaskProgress(RunStatus.FAILED), "macet"), RunOutcome.of(StepResult.Failed("install", "macet")))
        assertEquals(RunOutcome.Record(TaskProgress(RunStatus.FAILED, afterInstall = true), "crash"), RunOutcome.of(StepResult.Failed("register", "crash")))
    }

    @Test fun `done keeps its note and manual its login state`() {
        assertEquals(RunOutcome.Record(TaskProgress(RunStatus.DONE, LoginState.NEEDS_ACCOUNT), "butuh akun"),
            RunOutcome.of(StepResult.Done(LoginState.NEEDS_ACCOUNT, note = "butuh akun")))
        assertEquals(RunOutcome.Record(TaskProgress(RunStatus.NEEDS_MANUAL, LoginState.FAILED), "cek kredensial"),
            RunOutcome.of(StepResult.NeedsManual("login", "cek kredensial", LoginState.FAILED)))
    }
}

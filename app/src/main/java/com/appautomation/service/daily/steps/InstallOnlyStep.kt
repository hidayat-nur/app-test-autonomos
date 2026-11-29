package com.appautomation.service.daily.steps

import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult

/** "Pasang semua" (Test tab): opt-in + Play install, nothing else. Already installed = done. */
class InstallOnlyStep : PipelineStep {
    override suspend fun run(ctx: StepContext): StepResult = ensureInstalled(ctx) ?: StepResult.Done()
}

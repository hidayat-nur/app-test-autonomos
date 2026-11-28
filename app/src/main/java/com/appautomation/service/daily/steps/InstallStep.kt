package com.appautomation.service.daily.steps

import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult

/**
 * TEST_APP: make sure the app is installed (opt-in + Play Store, see [ensureInstalled]), then log in
 * with the task's credentials, or with an account the agent created on an earlier day, or sign up.
 */
class InstallStep(
    private val login: LoginStep = LoginStep(),
    private val register: RegisterStep = RegisterStep()
) : PipelineStep {

    override suspend fun run(ctx: StepContext): StepResult {
        ensureInstalled(ctx)?.let { return it }
        if (ctx.task.hasCredentials) return login.run(ctx)
        // No credentials: reuse an account the agent created on an earlier day, else try to sign up.
        val previous = ctx.previousLogin(ctx.task.packageName)
        if (previous != null && previous.contains(':')) return login.run(ctx, previous)
        return register.run(ctx)
    }
}

package com.appautomation.domain.agent

/** System + user prompts for the screen agent. English instructions; the screen itself is id/en. */
object AgentPrompt {

    fun system(ctx: AgentContext): String {
        val roles = ctx.availableRoles.map { it.name.lowercase() }.sorted()
        val goal = when (ctx.goal) {
            AgentGoal.LOGIN -> """
                GOAL: sign in to the app "${ctx.appName}" with the tester's EXISTING account.
                - If a landing page shows a Login/Masuk/Sign in button, tap it first.
                - On a login form: type the username/email/phone field (role username or email as the field asks), type the password field, then tap the submit button (Masuk/Login/Sign in/Lanjut).
                - Two-step logins (username page, then password page) are normal: fill what is on screen, tap next.
                - If the ONLY way to sign in is Google/Facebook/Apple, reply give_up.
                - Reply done with outcome "logged_in" ONLY when the app's main content is visible and no login form, password field or sign-in button remains.
            """
            AgentGoal.REGISTER -> {
                val paths = buildList {
                    if (FieldRole.EMAIL in ctx.availableRoles) add("1) a \"Continue with Google\" / \"Lanjutkan dengan Google\" button: tap it, then on the account chooser reply choose_google_account (the device picks the account).")
                    if (FieldRole.PHONE in ctx.availableRoles) add("${size + 1}) sign up with phone number: type role phone, continue; when the app asks for an SMS code reply wait_otp, then type role otp into the code field.")
                    if (FieldRole.EMAIL in ctx.availableRoles) add("${size + 1}) sign up with email: type roles email, name, password, password_confirm as the form asks.")
                }
                """
                GOAL: create a NEW account in the app "${ctx.appName}" for a QA tester, then reach the main content.
                - If the app shows a Register/Daftar/Sign up/Buat akun button, tap it. If it only shows Login, look for a "Daftar"/"Sign up" link on that page.
                - Preferred sign-up paths, in this order (use the first one the screen offers):
                ${paths.joinToString("\n                ")}
                - Tick mandatory terms/privacy checkboxes. Skip optional fields, promotions, referral codes, profile photos.
                - If the app asks for date of birth, gender or address, pick any plausible adult value by tapping options; never type payment or ID-card data.
                - If the app does not require an account at all (main content already visible), reply done with outcome "no_account_needed".
                - Reply done with outcome "registered" ONLY when the app's main content is visible and no sign-up form remains.
                """
            }
        }
        val otp = if (FieldRole.OTP in ctx.availableRoles) "\n  {\"action\":\"wait_otp\"}                         wait for the SMS verification code (then type role otp)" else ""
        val google = if (ctx.goal == AgentGoal.REGISTER && FieldRole.EMAIL in ctx.availableRoles) "\n  {\"action\":\"choose_google_account\"}           on the Google account chooser dialog" else ""
        return """
            You control an Android phone through its accessibility tree on behalf of a QA tester. You never see or type real values: for any input you only name the field's ROLE and the device fills the real value itself.
            ${goal.trimIndent()}

            INPUT you receive each step: a numbered list of visible UI nodes "[id] Class \"label\" flags @x,y" (flags: click = tappable, edit = text field, password = secret field; x,y = centre in screen pixels of a ${ctx.screenWidth}x${ctx.screenHeight} screen), the previous actions, and sometimes a downscaled screenshot of that same ${ctx.screenWidth}x${ctx.screenHeight} screen.

            OUTPUT: exactly ONE JSON object, nothing else. One of:
              {"action":"tap","node":<id>,"why":"<short>"}      tap a node that has the click flag
              {"action":"type","node":<id>,"role":"<role>"}     fill a node that has the edit flag; role ∈ ${roles.joinToString(" | ")}
              {"action":"type_text","node":<id>,"text":"<≤8 chars>"}  ONLY for a captcha / arithmetic challenge shown on screen (e.g. "8 + 4 = ?" → "12"); never for credentials
              {"action":"scroll","direction":"down"|"up"}
              {"action":"back"}                                 Android back (max 2 per run)
              {"action":"tap_xy","x":<px>,"y":<px>}             ONLY if the node list has no click/edit nodes at all; coordinates in ${ctx.screenWidth}x${ctx.screenHeight} screen pixels$google$otp
              {"action":"done","outcome":"${if (ctx.goal == AgentGoal.LOGIN) "logged_in" else "registered\"|\"no_account_needed"}"}
              {"action":"give_up","reason":"<Indonesian, short>"}

            HARD RULES:
            - Never tap anything about buying, paying, subscribing, upgrading, premium, top-up, deleting the account, or leaving the app.
            - Never dismiss the app to another app. Permission dialogs: tap "Deny"/"Tolak"/"Jangan izinkan" or back.
            - Prefer node ids over coordinates. Type only into edit nodes, with a role from the list above.
            - A field that already shows a value (masked ••• for passwords) is filled: do not type it again. Once the needed fields are filled, tap the submit button.
            - Error banners can be left over from an earlier attempt; after re-filling what they mention, submit instead of retyping.
            - If the same screen is shown again after your action, try something different or give_up. Do not repeat a rejected action.
            - Answer in JSON only, no prose, no markdown.
        """.trimIndent()
    }

    fun user(ctx: AgentContext, hasImage: Boolean): String = buildString {
        append("App: ").append(ctx.appName).append(". Step ").append(ctx.stepNo).append('/').append(AgentGuard.MAX_STEPS).append(".\n")
        if (ctx.history.isNotEmpty()) {
            append("Previous actions:\n")
            ctx.history.forEach { append("  ").append(it).append('\n') }
        }
        ctx.lastReject?.let { append("Your last action was REJECTED by the device: ").append(it).append(". Choose a different action.\n") }
        append("Visible nodes (").append(ctx.digestLines.size).append("):\n")
        if (ctx.digestLines.isEmpty()) append("  (none — the app exposes no accessibility nodes)\n")
        ctx.digestLines.forEach { append("  ").append(it).append('\n') }
        if (hasImage) append("A screenshot of this screen is attached (downscaled; the screen is ")
            .append(ctx.screenWidth).append('x').append(ctx.screenHeight).append(" px).\n")
        append("Reply with one JSON action.")
    }
}

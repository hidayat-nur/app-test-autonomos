package com.appautomation.domain.agent

/**
 * When typed text has to be confirmed with the keyboard's Enter. Game engines (Unity, some Flutter
 * builds) show a temporary EditText over a pixel-only screen and drop the text unless the IME action
 * fires. Real forms expose their own submit button, so there the keyboard is left alone.
 */
object InputCommit {
    fun commitWithEnter(digest: ScreenDigest, fieldId: Int): Boolean =
        digest.interactive.all { it.id == fieldId }
}

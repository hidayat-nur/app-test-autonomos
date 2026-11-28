package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputCommitTest {

    private fun edit(id: Int) = NodeSnapshot(id = id, parentId = 0, className = "android.widget.EditText", isEditable = true, isClickable = true, bounds = Bounds(0, 0, 2183, 126))
    private fun button(id: Int, text: String) = NodeSnapshot(id = id, parentId = 0, text = text, isClickable = true, bounds = Bounds(0, 500, 500, 600))

    /** OREBITRA (Unity-style): the only node is a temporary EditText over a pixel-only game screen. */
    @Test
    fun `lone input overlay is committed with the keyboard's enter key`() =
        assertTrue(InputCommit.commitWithEnter(ScreenDigest.of(listOf(edit(6))), fieldId = 6))

    @Test
    fun `a normal form keeps its keyboard open - the agent taps the submit button itself`() =
        assertFalse(InputCommit.commitWithEnter(ScreenDigest.of(listOf(edit(1), edit(2), button(3, "Masuk"))), fieldId = 1))
}

package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Test

class WebAppFilterTest {

    @Test fun `only installed apps that are on the web list are shown`() {
        val installed = listOf("com.bca", "com.jago", "com.whatsapp", "com.loketpro.app", "id.co.santamaria.wasiat")
        val web = setOf("com.loketpro.app", "id.co.santamaria.wasiat", "com.not.installed")
        assertEquals(listOf("com.loketpro.app", "id.co.santamaria.wasiat"), WebAppFilter.onlyWebApps(installed, { it }, web))
    }

    @Test fun `saved selections outside the web list are dropped`() {
        val selected = mapOf("com.bca" to 1, "com.loketpro.app" to 2)
        assertEquals(mapOf("com.loketpro.app" to 2), WebAppFilter.prune(selected, setOf("com.loketpro.app")))
    }
}

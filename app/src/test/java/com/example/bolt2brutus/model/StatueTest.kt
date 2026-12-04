package com.example.bolt2brutus.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StatueTest {
    @Test
    fun toRef_preservesStatueIdAndName() {
        val statue = Statue(id = "ohio-union", name = "Woody Hayes Brutus")

        val ref = statue.toRef()

        assertEquals("ohio-union", ref.statueId)
        assertEquals("Woody Hayes Brutus", ref.name)
    }

    @Test
    fun toRef_preservesCoordinatesForRaceEndpoints() {
        val statue = Statue(latitude = 39.99836, longitude = -83.00776)

        val ref = statue.toRef()

        assertEquals(39.99836, ref.latitude, 0.0)
        assertEquals(-83.00776, ref.longitude, 0.0)
    }

    @Test
    fun toRef_keepsRaceEndpointUnchangedWhenStatueIsEdited() {
        val statue = Statue(
            id = "ohio-union",
            name = "Woody Hayes Brutus",
            latitude = 39.99836,
            longitude = -83.00776,
        )
        val ref = statue.toRef()

        statue.id = "schottenstein-center"
        statue.name = "Basketball Brutus"
        statue.latitude = 40.00751
        statue.longitude = -83.02510

        assertEquals("ohio-union", ref.statueId)
        assertEquals("Woody Hayes Brutus", ref.name)
        assertEquals(39.99836, ref.latitude, 0.0)
        assertEquals(-83.00776, ref.longitude, 0.0)
    }
}

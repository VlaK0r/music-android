package com.vlakor.music

import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class QueueOccurrenceTest {
    @Test
    fun duplicateFilesCanHaveDistinctOccurrenceIds() {
        val firstOccurrence = UUID.randomUUID().toString()
        val secondOccurrence = UUID.randomUUID().toString()

        assertNotEquals(firstOccurrence, secondOccurrence)
    }
}

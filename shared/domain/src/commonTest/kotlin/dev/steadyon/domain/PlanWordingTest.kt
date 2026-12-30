package dev.steadyon.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class PlanWordingTest {
    @Test
    fun plansThatOnlySayWhatNotToDoAreNoticed() {
        val negative = listOf(
            "not smoke", "Not smoke.", "  Don't smoke", "Don\u2019t vape", "do not light up", "never buy a pack", "No smoking",
            "I will not smoke", "I won't smoke", "I'll not have one", "Stop smoking", "quit vaping",
        )
        assertEquals(emptyList(), negative.filterNot(::saysOnlyWhatNotToDo))
    }

    @Test
    fun plansThatNameAnActionAreLeftAlone() {
        val fine = listOf(
            "", "Take a short walk", "Drink a glass of water", "Breathe slowly for a minute", "Text a friend",
            "Don't smoke, take a walk", "Not smoke but chew gum", "Stop and breathe", "Stop by the park", "Note how it feels",
            "Notice it and wait", "Go outside, not to smoke", "Walk instead of smoking", "Knock on Sam's door", "I will call Sam",
        )
        assertEquals(emptyList(), fine.filter(::saysOnlyWhatNotToDo))
    }
}

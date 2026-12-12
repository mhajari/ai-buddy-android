package com.aibuddy.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseReplyTest {
    @Test fun readsMoodTag() {
        val r = AssistantBrain.parseReply("[happy] Your alarm is set.")
        assertEquals(Mood.HAPPY, r.mood)
        assertEquals("Your alarm is set.", r.text)
    }

    @Test fun unknownTagIsNeutralAndStripped() {
        val r = AssistantBrain.parseReply("[grumpy] Okay.")
        assertEquals(Mood.NEUTRAL, r.mood)
        assertEquals("Okay.", r.text)
    }

    @Test fun noTagKeepsText() {
        val r = AssistantBrain.parseReply("Sure, **done**.")
        assertEquals(Mood.NEUTRAL, r.mood)
        assertEquals("Sure, done.", r.text)
    }
}

package com.aibuddy.assistant.brain

import com.anthropic.models.messages.OutputConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class QualityTest {
    @Test fun mapsSettingToEffort() {
        assertEquals(OutputConfig.Effort.LOW, Quality.from("quick").effort)
        assertEquals(OutputConfig.Effort.MEDIUM, Quality.from("balanced").effort)
        assertEquals(OutputConfig.Effort.HIGH, Quality.from("best").effort)
    }

    @Test fun defaultsToBest() {
        assertEquals(Quality.BEST, Quality.from(null))
        assertEquals(Quality.BEST, Quality.from("nonsense"))
        assertEquals(Quality.BEST, Quality.from(" Best "))
    }
}

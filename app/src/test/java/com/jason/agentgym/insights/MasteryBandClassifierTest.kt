package com.jason.agentgym.insights

import com.jason.agentgym.domain.model.MasteryBand
import com.jason.agentgym.domain.model.MasteryBandClassifier
import org.junit.Assert.assertEquals
import org.junit.Test

class MasteryBandClassifierTest {
    @Test fun boundaries() {
        listOf(
            0 to MasteryBand.NOT_STARTED,
            1 to MasteryBand.FOUNDATION,
            39 to MasteryBand.FOUNDATION,
            40 to MasteryBand.DEVELOPING,
            69 to MasteryBand.DEVELOPING,
            70 to MasteryBand.CONSOLIDATING,
            89 to MasteryBand.CONSOLIDATING,
            90 to MasteryBand.HIGH,
            100 to MasteryBand.HIGH,
        ).forEach { (score, expected) -> assertEquals(expected, MasteryBandClassifier.classify(score)) }
    }
}

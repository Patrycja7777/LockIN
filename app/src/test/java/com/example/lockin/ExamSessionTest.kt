package com.example.lockin

import com.example.lockin.data.ExamSession
import org.junit.Assert.assertEquals
import org.junit.Test

class ExamSessionTest {
    @Test fun examUsesThirtyPercentRoundedUpWithAtLeastOneQuestionForANonEmptyPool() {
        val examples = mapOf(
            0 to 0, 1 to 1, 2 to 1, 3 to 1, 4 to 2,
            10 to 3, 35 to 11, 100 to 30, 101 to 31,
            200 to 60, 5000 to 1500, Int.MAX_VALUE to 644245095,
        )
        examples.forEach { (pool, expected) -> assertEquals("Pool size $pool", expected, ExamSession.questionCount(pool)) }
    }
}

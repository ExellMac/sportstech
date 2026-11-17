package com.sportstech.mvp

import org.junit.Assert.*
import org.junit.Test

class SquatEngineTest {
    private fun runCycle(c: SquatCounter, t0: Double = 0.0) {
        val sequence = listOf(170.0,170.0, 165.0,150.0,135.0,118.0,100.0,95.0,95.0,95.0,100.0,120.0,145.0,170.0,170.0,170.0)
        sequence.forEachIndexed { index, x -> c.update(x, t0 + index * 0.17) }
    }
    @Test fun angleIsRightAngle() {
        assertEquals(90.0, SquatMath.angle(JointPoint(0.0, 1.0), JointPoint(0.0,0.0), JointPoint(1.0,0.0))!!, 0.001)
    }
    @Test fun noRepetitionsFromPartialMovement() {
        val counter = SquatCounter()
        listOf(170.0, 170.0, 140.0, 130.0, 140.0, 170.0, 170.0).forEachIndexed { i, v -> counter.update(v, i*.2) }
        assertEquals(0, counter.count)
    }
    @Test fun countsCompleteRep() {
        val counter = SquatCounter()
        runCycle(counter)
        assertEquals(1, counter.count)
        assertTrue(counter.repetitions[0].romDeg > 37)
    }
    @Test fun noCrossingGap() {
        val counter = SquatCounter()
        counter.update(170.0, 0.0); counter.update(170.0, 0.2)
        counter.update(90.0, 0.4); counter.update(90.0, 0.6)
        counter.update(null, 2.1)
        counter.update(170.0, 2.3); counter.update(170.0, 2.5)
        assertEquals(0, counter.count)
    }
    @Test fun noAdviceWithInsufficientFrames() {
        val s = Summary(6, 1, 70.0, 100.0, null, 40.0, 7.0, emptyList())
        assertEquals("Datos insuficientes", SessionAnalysis.advise(s,null).title)
    }
    @Test fun twoGoodSessionsAllowGradualAdvice() {
        val s = Summary(2, 3, 65.0, 96.0, 95.0, 88.0, 8.0, emptyList())
        assertEquals("Progresión gradual (orientativa)", SessionAnalysis.advise(s,s).title)
    }
    @Test fun selectVisibleSide() {
        val points = MutableList(33) { JointPoint(0.5, 0.5, 0.2) }
        for (i in listOf(11,23,25,27)) points[i] = JointPoint(0.5, 0.5, 0.8)
        points[23] = JointPoint(0.4, 0.4, 0.8)
        points[25] = JointPoint(0.4, 0.5, 0.8)
        points[27] = JointPoint(0.5, 0.5, 0.8)
        assertEquals("Izquierdo", SquatMath.measure(points, "Auto")!!.side)
    }
}

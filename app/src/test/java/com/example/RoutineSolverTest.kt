package com.example

import com.example.data.DefaultRoutineData
import com.example.model.AssignmentInfo
import com.example.model.CombinedBlock
import com.example.model.ParallelBlock
import com.example.model.RoutineAppState
import com.example.solver.RoutineSolverEngine
import com.example.solver.SwapSafety
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.*
import org.junit.Test

class RoutineSolverTest {

    @Test
    fun solverPlacesClassTeacherFirstAndRespectsNoClashes() {
        val base = DefaultRoutineData.createDefaultState()
        val assignments = listOf(
            AssignmentInfo(id = "a1", classId = "eb4", subjectId = "eb4_s1", teacherId = "t1", daysPerWeek = 5),
            AssignmentInfo(id = "a2", classId = "eb4", subjectId = "eb4_s2", teacherId = "t2", daysPerWeek = 5),
            AssignmentInfo(id = "a3", classId = "eb4", subjectId = "eb4_s3", teacherId = "t3", daysPerWeek = 5, doublePeriod = true),
            AssignmentInfo(id = "a4", classId = "eb5", subjectId = "eb5_s1", teacherId = "t2", daysPerWeek = 5),
            AssignmentInfo(id = "a5", classId = "eb5", subjectId = "eb5_s2", teacherId = "t1", daysPerWeek = 5)
        )
        val state = base.copy(
            classTeachers = mapOf("eb4" to "t1", "eb5" to "t2"),
            assignments = assignments
        )

        val routineDiff = RoutineSolverEngine.generateRoutine(state, "different")
        assertEquals(100, routineDiff.scorecard.placePct)
        assertTrue(routineDiff.report.unplaced.isEmpty())

        // Verify class teachers placed in period 0 on all 5 days
        for (d in 0 until 5) {
            assertEquals(listOf("a1"), routineDiff.grid["eb4"]!![d][0])
            assertEquals(listOf("a4"), routineDiff.grid["eb5"]!![d][0])
        }

        // Verify no teacher has two classes at the same day & period
        for (d in 0 until 5) {
            for (p in 0 until 8) {
                val teachersAtSlot = mutableListOf<String>()
                state.classes.forEach { cls ->
                    routineDiff.grid[cls.id]?.get(d)?.get(p)?.forEach { aid ->
                        val a = assignments.find { it.id == aid }!!
                        teachersAtSlot.add(a.teacherId)
                    }
                }
                assertEquals("Clash at day $d period $p", teachersAtSlot.size, teachersAtSlot.distinct().size)
            }
        }

        // Test same-period mode
        val routineSame = RoutineSolverEngine.generateRoutine(state, "same")
        assertEquals(100, routineSame.scorecard.placePct)
    }

    @Test
    fun parallelAndCombinedBlocksWorkWithoutFalseClashes() {
        val base = DefaultRoutineData.createDefaultState()
        val assignments = listOf(
            AssignmentInfo(id = "p1", classId = "dk9", subjectId = "dk9_s11", teacherId = "t15", daysPerWeek = 3),
            AssignmentInfo(id = "p2", classId = "dk9", subjectId = "dk9_s13", teacherId = "t27", daysPerWeek = 3),
            AssignmentInfo(id = "c1", classId = "fz1", subjectId = "fz1_s1", teacherId = "t3", daysPerWeek = 4),
            AssignmentInfo(id = "c2", classId = "fz2", subjectId = "fz2_s1", teacherId = "t3", daysPerWeek = 4)
        )
        val state = base.copy(
            assignments = assignments,
            parallelBlocks = listOf(ParallelBlock(id = "pb1", classId = "dk9", groupA = listOf("p1"), groupB = listOf("p2"))),
            combinedBlocks = listOf(CombinedBlock(id = "cb1", assignIds = listOf("c1", "c2")))
        )
        val routine = RoutineSolverEngine.generateRoutine(state, "different")
        assertEquals(100, routine.scorecard.placePct)
        assertTrue(routine.report.unplaced.isEmpty())

        // Verify c1 and c2 are always at the exact same day & period
        var jointCount = 0
        for (d in 0 until 5) {
            for (p in 0 until 8) {
                val hasC1 = routine.grid["fz1"]!![d][p]?.contains("c1") == true
                val hasC2 = routine.grid["fz2"]!![d][p]?.contains("c2") == true
                assertEquals(hasC1, hasC2)
                if (hasC1) jointCount++
            }
        }
        assertEquals(4, jointCount)
    }

    @Test
    fun moshiSerializationRoundtripPreservesState() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(RoutineAppState::class.java)
        val original = DefaultRoutineData.createDefaultState()
        val json = adapter.toJson(original)
        val decoded = adapter.fromJson(json)
        assertNotNull(decoded)
        assertEquals(original.classes.size, decoded!!.classes.size)
        assertEquals(original.teachers.size, decoded.teachers.size)
        assertEquals(original.settings.instName, decoded.settings.instName)
    }
}

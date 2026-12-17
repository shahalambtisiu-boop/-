package com.example.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PeriodConfig(
    val idx: Int,
    val label: String,
    val short: String,
    val time: String
)

@JsonClass(generateAdapter = true)
data class ScheduleProfile(
    val name: String,
    val breakAfter: Int = 4,
    val breakLabel: String = "বিরতি ১১:১৫–১১:৩০ (১৫ মি.)",
    val periods: List<PeriodConfig> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AppSettings(
    val instName: String = "শাহ আলম মাদ্রাসা",
    val instSub: String = "ক্লাস রুটিন (রবিবার–বৃহস্পতিবার)",
    val printNotice: String = "বি.দ্র.: প্রতি বৃহস্পতিবার ৫ম ঘণ্টার পর সাপ্তাহিক দোয়া ও জলসা অনুষ্ঠিত হবে।",
    val sigLeft: String = "আহ্বায়ক, রুটিন কমিটি",
    val sigRight: String = "অধ্যক্ষ, শাহ আলম মাদ্রাসা",
    val activeProfile: String = "normal",
    val profiles: Map<String, ScheduleProfile> = emptyMap(),
    val useDayMaxOverride: Boolean = false,
    val dayMaxPeriods: List<Int> = listOf(8, 8, 8, 8, 5),
    val lastBackupAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class SolverRules(
    val use2ndEmptyRule: Boolean = true,
    val use8thEmptyRule: Boolean = true,
    val noThreeConsecutive: Boolean = true,
    val breakResetsConsecutive: Boolean = false,
    val minimizeIdleGaps: Boolean = true,
    val balanceDailyTeacherLoad: Boolean = true,
    val avoidLateHeavySubjects: Boolean = true,
    val enableLabLimits: Boolean = false,
    val labMaxParallel: Int = 1,
    val enableDeepSwap: Boolean = true,
    val useShortNamesInMaster: Boolean = true,
    val useShortNamesInClass: Boolean = false,
    val showMasterLegend: Boolean = true,
    val masterColorCoding: Boolean = true,
    val masterLayoutMode: String = "transposed",
    val masterPageSize: String = "A4",
    val masterFontSize: Float = 8f,
    val teacherPrintPerPage: Int = 2
)

@JsonClass(generateAdapter = true)
data class SubjectInfo(
    val id: String,
    val name: String,
    val shortName: String,
    val optional: Boolean = false,
    val heavy: Boolean = false,
    val isLab: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ClassInfo(
    val id: String,
    val name: String,
    val shortName: String,
    val maxPerDay: Int = 8,
    val weeklyQuota: Int = 40,
    val subjects: List<SubjectInfo> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TeacherInfo(
    val id: String,
    val name: String,
    val shortName: String,
    val desig: String
)

@JsonClass(generateAdapter = true)
data class AssignmentInfo(
    val id: String,
    val classId: String,
    val subjectId: String,
    val teacherId: String,
    val daysPerWeek: Int = 5,
    val preferMorning: Boolean = false,
    val doublePeriod: Boolean = false,
    val allowedPeriods: List<Int> = listOf(0, 1, 2, 3, 4, 5, 6, 7),
    val fixedSlots: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ParallelBlock(
    val id: String,
    val classId: String,
    val groupA: List<String> = emptyList(),
    val groupB: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CombinedBlock(
    val id: String,
    val assignIds: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TeacherRule(
    val blocked: Map<String, Boolean> = emptyMap(),
    val maxPerDay: Int? = null
)

@JsonClass(generateAdapter = true)
data class RoutineScorecard(
    val placePct: Int = 100,
    val p2Pct: Int = 100,
    val p8Pct: Int = 100,
    val avgGap: String = "0",
    val p2V: Int = 0,
    val p8V: Int = 0
)

@JsonClass(generateAdapter = true)
data class RoutineReport(
    val warnings: List<String> = emptyList(),
    val unplaced: List<String> = emptyList(),
    val p2Violations: Int = 0,
    val p8Violations: Int = 0
)

@JsonClass(generateAdapter = true)
data class GeneratedRoutine(
    val mode: String = "different",
    val grid: Map<String, List<List<List<String>?>>> = emptyMap(),
    val scorecard: RoutineScorecard = RoutineScorecard(),
    val report: RoutineReport = RoutineReport(),
    val suggestions: List<String> = emptyList(),
    val generatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class RoutineDraft(
    val id: String,
    val name: String,
    val savedAt: String,
    val routine: GeneratedRoutine
)

@JsonClass(generateAdapter = true)
data class RoutineAppState(
    val settings: AppSettings = AppSettings(),
    val rules: SolverRules = SolverRules(),
    val classes: List<ClassInfo> = emptyList(),
    val teachers: List<TeacherInfo> = emptyList(),
    val classTeachers: Map<String, String> = emptyMap(),
    val assignments: List<AssignmentInfo> = emptyList(),
    val parallelBlocks: List<ParallelBlock> = emptyList(),
    val combinedBlocks: List<CombinedBlock> = emptyList(),
    val teacherRules: Map<String, TeacherRule> = emptyMap(),
    val frozenClasses: Map<String, Boolean> = emptyMap(),
    val routine: GeneratedRoutine? = null,
    val drafts: List<RoutineDraft> = emptyList(),
    val selectedAssignClass: String = "eb4"
)

package com.example.util

import com.example.model.*
import java.util.UUID

object BengaliUtils {
    val DAYS = listOf("রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার")
    val DAYS_SHORT = listOf("রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ")
    private val BN_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun bn(value: Number): String = bn(value.toString())

    fun bn(str: String): String {
        val sb = StringBuilder(str.length)
        for (ch in str) {
            if (ch in '0'..'9') sb.append(BN_DIGITS[ch - '0'])
            else sb.append(ch)
        }
        return sb.toString()
    }

    fun enNum(str: String): String {
        val sb = StringBuilder(str.length)
        for (ch in str) {
            val idx = BN_DIGITS.indexOf(ch)
            if (idx >= 0) sb.append(('0' + idx))
            else sb.append(ch)
        }
        return sb.toString()
    }

    fun uid(): String = "id_${UUID.randomUUID().toString().replace("-", "").take(10)}"
}

enum class SubjectCategory { KITAB, SCIENCE, GENERAL }

data class ClassQuotaInfo(val used: Int, val quota: Int)

fun RoutineAppState.getActiveProfile(): ScheduleProfile {
    return settings.profiles[settings.activeProfile]
        ?: settings.profiles["normal"]
        ?: ScheduleProfile(name = "সাধারণ সময়সূচি")
}

fun RoutineAppState.getActivePeriods(): List<PeriodConfig> = getActiveProfile().periods

fun RoutineAppState.getClass(cid: String): ClassInfo? = classes.find { it.id == cid }

fun RoutineAppState.getTeacher(tid: String): TeacherInfo? = teachers.find { it.id == tid }

fun RoutineAppState.getSubject(cid: String, sid: String): SubjectInfo? =
    getClass(cid)?.subjects?.find { it.id == sid }

fun RoutineAppState.getClassDayMax(cls: ClassInfo?, dayIdx: Int): Int {
    if (cls == null) return 8
    return if (settings.useDayMaxOverride) {
        minOf(cls.maxPerDay, settings.dayMaxPeriods.getOrElse(dayIdx) { 8 })
    } else {
        cls.maxPerDay
    }
}

fun RoutineAppState.getEffectiveClassQuota(cls: ClassInfo?): Int {
    if (cls == null) return 40
    return if (settings.useDayMaxOverride) {
        (0 until 5).sumOf { d -> getClassDayMax(cls, d) }
    } else {
        cls.weeklyQuota
    }
}

fun RoutineAppState.getTeacherLoadMap(
    assignmentsOverride: List<AssignmentInfo> = assignments
): Map<String, Int> {
    val map = teachers.associate { it.id to 0 }.toMutableMap()
    val inCombined = mutableSetOf<String>()
    val combinedExtras = mutableListOf<Pair<String, Int>>()

    combinedBlocks.forEach { cb ->
        val valid = cb.assignIds.mapNotNull { id -> assignmentsOverride.find { it.id == id } }
        if (valid.isNotEmpty()) {
            valid.forEach { inCombined.add(it.id) }
            val tid = valid[0].teacherId
            val maxD = valid.maxOf { it.daysPerWeek }
            combinedExtras.add(tid to maxD)
        }
    }

    assignmentsOverride.forEach { a ->
        if (a.id !in inCombined) {
            map[a.teacherId] = (map[a.teacherId] ?: 0) + a.daysPerWeek
        }
    }
    combinedExtras.forEach { (tid, days) ->
        map[tid] = (map[tid] ?: 0) + days
    }
    return map
}

fun RoutineAppState.getClassQuotaInfo(
    cid: String,
    assignmentsOverride: List<AssignmentInfo> = assignments,
    blocksOverride: List<ParallelBlock> = parallelBlocks
): ClassQuotaInfo {
    val cls = getClass(cid) ?: return ClassQuotaInfo(0, 40)
    val list = assignmentsOverride.filter { it.classId == cid }
    val clsBlocks = blocksOverride.filter { it.classId == cid }
    val inBlockIds = mutableSetOf<String>()
    var used = 0

    clsBlocks.forEach { b ->
        val sumA = b.groupA.sumOf { id ->
            inBlockIds.add(id)
            list.find { it.id == id }?.daysPerWeek ?: 0
        }
        val sumB = b.groupB.sumOf { id ->
            inBlockIds.add(id)
            list.find { it.id == id }?.daysPerWeek ?: 0
        }
        used += maxOf(sumA, sumB)
    }
    list.forEach { a ->
        if (a.id !in inBlockIds) used += a.daysPerWeek
    }
    return ClassQuotaInfo(used = used, quota = getEffectiveClassQuota(cls))
}

fun RoutineAppState.dispSub(clsId: String, subId: String, useShort: Boolean): String {
    val s = getSubject(clsId, subId) ?: return ""
    return if (useShort && s.shortName.isNotBlank()) s.shortName else s.name
}

fun RoutineAppState.dispTea(tid: String, useShort: Boolean): String {
    val t = getTeacher(tid) ?: return ""
    return if (useShort && t.shortName.isNotBlank()) t.shortName else t.name
}

fun RoutineAppState.dispCls(cid: String, useShort: Boolean): String {
    val c = getClass(cid) ?: return ""
    return if (useShort && c.shortName.isNotBlank()) c.shortName else c.name
}

private val KITAB_REGEX = Regex("কুরআন|হাদিস|আকাইদ|ফিকহ|তাফসীর|আরবি|তাসাওউফ|বালাগাত|দাওয়াহ|আকীদা|বুখারী|মুসলিম|দাউদ|তিরমিযী|মাজাহ|তাহাবী|নাসায়ী")
private val SCI_REGEX = Regex("বিজ্ঞান|পদার্থ|রসায়ন|জীববিজ্ঞান|উচ্চতর গণিত|তথ্য ও যোগাযোগ|গণিত")

fun getSubjectCategory(subName: String?): SubjectCategory {
    if (subName.isNullOrBlank()) return SubjectCategory.GENERAL
    return when {
        KITAB_REGEX.containsMatchIn(subName) -> SubjectCategory.KITAB
        SCI_REGEX.containsMatchIn(subName) -> SubjectCategory.SCIENCE
        else -> SubjectCategory.GENERAL
    }
}

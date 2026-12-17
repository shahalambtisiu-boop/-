package com.example.solver

import com.example.model.*
import com.example.util.*
import com.example.util.BengaliUtils.DAYS
import com.example.util.BengaliUtils.DAYS_SHORT
import com.example.util.BengaliUtils.bn
import com.example.util.BengaliUtils.enNum
import com.example.util.BengaliUtils.uid
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

data class PreCheckResult(
    val isReady: Boolean,
    val totalUsed: Int,
    val totalQuota: Int,
    val issues: List<String>
)

enum class SwapSafety { SAFE, WARN, CLASH }

data class FreeTeacherInfo(
    val teacher: TeacherInfo,
    val isBlocked: Boolean,
    val causesThreeConsecutive: Boolean
)

data class LiveStatusInfo(
    val isHoliday: Boolean,
    val holidayName: String = "",
    val dayName: String = "",
    val currentPeriod: PeriodConfig? = null,
    val profileName: String = "",
    val freeTeachers: List<String> = emptyList()
)

data class SlotUnitTarget(
    val classId: String,
    val assignId: String,
    val subId: String
)

data class SlotUnit(
    val id: String,
    val targets: List<SlotUnitTarget>,
    val assignIds: List<String>,
    val teachers: List<String>,
    val daysPerWeek: Int,
    val len: Int,
    val preferMorning: Boolean,
    val allowedPeriods: List<Int>,
    val fixedSlots: List<String>,
    val isFrozen: Boolean,
    val heavy: Boolean,
    val isLab: Boolean
)

data class SolverAttemptResult(
    val grid: Map<String, List<List<List<String>?>>>,
    val tBusy: Map<String, Array<BooleanArray>>,
    val attemptWarnings: List<String>,
    val stillUnplaced: List<SlotUnit>,
    val p2V: Int,
    val p8V: Int,
    val totalCtDays: Int,
    val totalIdleGaps: Int,
    val teacherDayCount: Int,
    val samePeriodBreaks: Int,
    val violatingTeachers: Set<String>,
    val totalPenalty: Long
)

object RoutineSolverEngine {

    fun runPreCheck(state: RoutineAppState): PreCheckResult {
        val issues = mutableListOf<String>()
        var totalUsed = 0
        var totalQuota = 0

        state.classes.forEach { c ->
            val q = state.getClassQuotaInfo(c.id)
            totalUsed += q.used
            totalQuota += q.quota
            if (q.used != q.quota) {
                issues.add("${c.name}: পিরিয়ড কোটা ${bn(q.used)}/${bn(q.quota)}")
            }
            val ctId = state.classTeachers[c.id]
            if (ctId.isNullOrBlank()) {
                issues.add("${c.name}: শ্রেণি শিক্ষক নির্ধারিত হয়নি।")
            } else {
                val ctDays = state.assignments
                    .filter { it.classId == c.id && it.teacherId == ctId }
                    .sumOf { it.daysPerWeek }
                if (ctDays < 5) {
                    val tName = state.getTeacher(ctId)?.name ?: "অজানা"
                    issues.add("${c.name}: শ্রেণি শিক্ষক \"$tName\"-এর ক্লাস ${bn(ctDays)}/৫ দিন আছে।")
                }
            }
        }

        val ctMap = mutableMapOf<String, String>()
        state.classTeachers.forEach { (cid, tid) ->
            if (tid.isBlank()) return@forEach
            if (ctMap.containsKey(tid)) {
                val tName = state.getTeacher(tid)?.name ?: "অজানা"
                issues.add("সংঘর্ষ: \"$tName\" একাধিক শ্রেণির শ্রেণি শিক্ষক।")
            } else {
                ctMap[tid] = cid
            }
        }

        val loadMap = state.getTeacherLoadMap()
        state.teachers.forEach { t ->
            val blockedCnt = state.teacherRules[t.id]?.blocked?.size ?: 0
            val maxCap = maxOf(0, 40 - blockedCnt)
            val load = loadMap[t.id] ?: 0
            if (load > maxCap) {
                issues.add("অসম্ভব চাপ: \"${t.name}\"-কে ${bn(load)}টি ক্লাস দেওয়া হয়েছে (উপলব্ধ স্লট ${bn(maxCap)}টি)।")
            }
        }

        return PreCheckResult(
            isReady = issues.isEmpty(),
            totalUsed = totalUsed,
            totalQuota = totalQuota,
            issues = issues
        )
    }

    fun createsThreeConsecutive(
        tDayArr: BooleanArray,
        period: Int,
        breakResets: Boolean,
        breakAfter: Int,
        noThreeConsecutive: Boolean
    ): Boolean {
        if (!noThreeConsecutive) return false
        val arr = tDayArr.copyOf()
        arr[period] = true
        if (breakResets && breakAfter in 0..6) {
            var run = 0
            for (p in 0..breakAfter) {
                run = if (arr[p]) run + 1 else 0
                if (run > 2) return true
            }
            run = 0
            for (p in (breakAfter + 1) until 8) {
                run = if (arr[p]) run + 1 else 0
                if (run > 2) return true
            }
            return false
        } else {
            var run = 0
            for (p in 0 until 8) {
                run = if (arr[p]) run + 1 else 0
                if (run > 2) return true
            }
            return false
        }
    }

    fun generateRoutine(state: RoutineAppState, mode: String): GeneratedRoutine {
        val best = solveRoutineEngine(
            state = state,
            simAssignments = state.assignments,
            mode = mode,
            restarts = 50
        )

        val unplaced = best.stillUnplaced.map { u ->
            val subs = u.targets.joinToString(" / ") { trg ->
                "${state.getClass(trg.classId)?.shortName ?: ""}: ${state.getSubject(trg.classId, trg.subId)?.name ?: ""}"
            }
            val teas = u.teachers.joinToString(", ") { tid -> state.getTeacher(tid)?.name ?: "" }
            "$subs ($teas)"
        }

        val totalSlotsNeeded = state.assignments.sumOf { it.daysPerWeek }
        val placedSlots = maxOf(0, totalSlotsNeeded - unplaced.size)
        val placePct = if (totalSlotsNeeded > 0) ((placedSlots * 100.0) / totalSlotsNeeded).toInt() else 100
        val p2Pct = if (best.totalCtDays > 0) (((best.totalCtDays - best.p2V) * 100.0) / best.totalCtDays).toInt() else 100
        val p8Pct = if (best.totalCtDays > 0) (((best.totalCtDays - best.p8V) * 100.0) / best.totalCtDays).toInt() else 100
        val avgGapVal = if (best.teacherDayCount > 0) {
            String.format(Locale.US, "%.1f", best.totalIdleGaps.toDouble() / best.teacherDayCount)
        } else {
            "0"
        }

        val warnings = best.attemptWarnings.distinct().toMutableList()
        if (mode == "same" && best.samePeriodBreaks > 0) {
            warnings.add("“একই ঘণ্টায়” মোডে ${bn(best.samePeriodBreaks)}টি ক্ষেত্রে শিক্ষকের/ক্লাসের সীমাবদ্ধতার কারণে সব দিন একই ঘণ্টায় রাখা যায়নি।")
        }

        val nowStr = SimpleDateFormat("dd/MM/yyyy, hh:mm a", Locale.getDefault()).format(Date())

        return GeneratedRoutine(
            mode = mode,
            grid = best.grid,
            scorecard = RoutineScorecard(
                placePct = placePct,
                p2Pct = p2Pct,
                p8Pct = p8Pct,
                avgGap = avgGapVal,
                p2V = best.p2V,
                p8V = best.p8V
            ),
            report = RoutineReport(
                warnings = warnings,
                unplaced = unplaced,
                p2Violations = best.p2V,
                p8Violations = best.p8V
            ),
            suggestions = buildSmartSuggestions(state, best),
            generatedAt = bn(nowStr)
        )
    }

    fun solveRoutineEngine(
        state: RoutineAppState,
        simAssignments: List<AssignmentInfo>,
        mode: String = "different",
        restarts: Int = 45
    ): SolverAttemptResult {
        val rules = state.rules
        val breakAfter = state.getActiveProfile().breakAfter
        val breakResets = rules.breakResetsConsecutive
        val units = mutableListOf<SlotUnit>()
        val inCombined = mutableSetOf<String>()

        // 1. Combined blocks
        state.combinedBlocks.forEach { cb ->
            val items = cb.assignIds.mapNotNull { id -> simAssignments.find { it.id == id } }
            if (items.size < 2) return@forEach
            items.forEach { inCombined.add(it.id) }
            val allFrozen = items.all { state.frozenClasses[it.classId] == true }
            var allowed = (0..7).toList()
            items.forEach { it ->
                val cls = state.getClass(it.classId) ?: return@forEach
                allowed = allowed.filter { p ->
                    p < cls.maxPerDay && (it.allowedPeriods.isEmpty() || p in it.allowedPeriods)
                }
            }
            units.add(
                SlotUnit(
                    id = cb.id,
                    targets = items.map { SlotUnitTarget(it.classId, it.id, it.subjectId) },
                    assignIds = items.map { it.id },
                    teachers = items.map { it.teacherId }.distinct(),
                    daysPerWeek = items[0].daysPerWeek,
                    len = 1,
                    preferMorning = items.any { it.preferMorning },
                    allowedPeriods = allowed,
                    fixedSlots = items.flatMap { it.fixedSlots }.distinct(),
                    isFrozen = allFrozen,
                    heavy = items.any { state.getSubject(it.classId, it.subjectId)?.heavy == true },
                    isLab = items.any { state.getSubject(it.classId, it.subjectId)?.isLab == true }
                )
            )
        }

        // 2. Per-class assignments & Parallel blocks
        state.classes.forEach { cls ->
            val isFrozen = (state.frozenClasses[cls.id] == true) && (state.routine?.grid?.get(cls.id) != null)
            val clsAssigns = simAssignments.filter { it.classId == cls.id && it.id !in inCombined }
            val clsBlocks = state.parallelBlocks.filter { it.classId == cls.id }
            val inBlockIds = mutableSetOf<String>()

            clsBlocks.forEach { blk ->
                fun expand(ids: List<String>): MutableList<AssignmentInfo> {
                    val arr = mutableListOf<AssignmentInfo>()
                    ids.forEach { id ->
                        inBlockIds.add(id)
                        val a = clsAssigns.find { it.id == id }
                        if (a != null) {
                            repeat(a.daysPerWeek) { arr.add(a) }
                        }
                    }
                    return arr
                }
                val arrA = expand(blk.groupA)
                val arrB = expand(blk.groupB)
                val maxLen = maxOf(arrA.size, arrB.size)
                for (i in 0 until maxLen) {
                    if (i < arrA.size && i < arrB.size && arrA[i].teacherId == arrB[i].teacherId) {
                        for (j in (i + 1) until arrB.size) {
                            val cand = arrB[j]
                            if (cand.teacherId != arrA[i].teacherId && (j >= arrA.size || arrA[j].teacherId != arrB[i].teacherId)) {
                                arrB[j] = arrB[i]
                                arrB[i] = cand
                                break
                            }
                        }
                    }
                }
                val pairMap = linkedMapOf<String, Pair<List<AssignmentInfo>, Int>>()
                for (i in 0 until maxLen) {
                    val items = mutableListOf<AssignmentInfo>()
                    if (i < arrA.size) items.add(arrA[i])
                    if (i < arrB.size) items.add(arrB[i])
                    if (items.isEmpty()) continue
                    val key = items.map { it.id }.sorted().joinToString("+")
                    val cur = pairMap[key]
                    if (cur == null) pairMap[key] = items to 1
                    else pairMap[key] = cur.first to (cur.second + 1)
                }
                pairMap.values.forEach { (items, count) ->
                    var allowed = (0 until cls.maxPerDay).toList()
                    items.forEach { it ->
                        if (it.allowedPeriods.isNotEmpty()) {
                            allowed = allowed.filter { p -> p in it.allowedPeriods }
                        }
                    }
                    units.add(
                        SlotUnit(
                            id = uid(),
                            targets = items.map { SlotUnitTarget(cls.id, it.id, it.subjectId) },
                            assignIds = items.map { it.id },
                            teachers = items.map { it.teacherId }.distinct(),
                            daysPerWeek = count,
                            len = 1,
                            preferMorning = items.any { it.preferMorning },
                            allowedPeriods = allowed,
                            fixedSlots = items.flatMap { it.fixedSlots }.distinct(),
                            isFrozen = isFrozen,
                            heavy = items.any { state.getSubject(cls.id, it.subjectId)?.heavy == true },
                            isLab = items.any { state.getSubject(cls.id, it.subjectId)?.isLab == true }
                        )
                    )
                }
            }

            clsAssigns.filter { it.id !in inBlockIds }.forEach { a ->
                val allowed = if (a.allowedPeriods.isNotEmpty()) {
                    a.allowedPeriods.filter { it < cls.maxPerDay }
                } else {
                    (0 until cls.maxPerDay).toList()
                }
                val sub = state.getSubject(cls.id, a.subjectId)
                val dWeek = a.daysPerWeek
                if (a.doublePeriod && dWeek >= 2) {
                    units.add(
                        SlotUnit(
                            id = "${a.id}_dbl",
                            targets = listOf(SlotUnitTarget(cls.id, a.id, a.subjectId)),
                            assignIds = listOf(a.id),
                            teachers = listOf(a.teacherId),
                            daysPerWeek = 1,
                            len = 2,
                            preferMorning = a.preferMorning,
                            allowedPeriods = allowed,
                            fixedSlots = emptyList(),
                            isFrozen = isFrozen,
                            heavy = sub?.heavy == true,
                            isLab = sub?.isLab == true
                        )
                    )
                    if (dWeek > 2) {
                        units.add(
                            SlotUnit(
                                id = a.id,
                                targets = listOf(SlotUnitTarget(cls.id, a.id, a.subjectId)),
                                assignIds = listOf(a.id),
                                teachers = listOf(a.teacherId),
                                daysPerWeek = dWeek - 2,
                                len = 1,
                                preferMorning = a.preferMorning,
                                allowedPeriods = allowed,
                                fixedSlots = a.fixedSlots,
                                isFrozen = isFrozen,
                                heavy = sub?.heavy == true,
                                isLab = sub?.isLab == true
                            )
                        )
                    }
                } else {
                    units.add(
                        SlotUnit(
                            id = a.id,
                            targets = listOf(SlotUnitTarget(cls.id, a.id, a.subjectId)),
                            assignIds = listOf(a.id),
                            teachers = listOf(a.teacherId),
                            daysPerWeek = dWeek,
                            len = 1,
                            preferMorning = a.preferMorning,
                            allowedPeriods = allowed,
                            fixedSlots = a.fixedSlots,
                            isFrozen = isFrozen,
                            heavy = sub?.heavy == true,
                            isLab = sub?.isLab == true
                        )
                    )
                }
            }
        }

        fun runAttempt(randomize: Boolean): SolverAttemptResult {
            val grid = mutableMapOf<String, Array<Array<List<String>?>>>()
            val tBusy = mutableMapOf<String, Array<BooleanArray>>()
            val classDaySubs = mutableMapOf<String, Array<MutableSet<String>>>()
            val labCount = Array(5) { IntArray(8) }

            state.classes.forEach { c ->
                grid[c.id] = Array(5) { arrayOfNulls<List<String>>(8) }
                classDaySubs[c.id] = Array(5) { mutableSetOf() }
            }
            state.teachers.forEach { t ->
                tBusy[t.id] = Array(5) { BooleanArray(8) }
            }

            val placedCount = units.associate { it.id to 0 }.toMutableMap()
            val attemptWarnings = mutableListOf<String>()

            // Pre-populate frozen classes
            state.classes.forEach { cls ->
                if (state.frozenClasses[cls.id] == true) {
                    val savedGrid = state.routine?.grid?.get(cls.id) ?: return@forEach
                    for (d in 0 until 5) {
                        for (p in 0 until 8) {
                            val cell = savedGrid.getOrNull(d)?.getOrNull(p) ?: continue
                            val validIds = cell.filter { id -> simAssignments.any { it.id == id } }
                            if (validIds.isNotEmpty()) {
                                grid[cls.id]!![d][p] = validIds
                                validIds.forEach { id ->
                                    val a = simAssignments.find { it.id == id }
                                    if (a != null) {
                                        classDaySubs[cls.id]!![d].add(a.subjectId)
                                        tBusy[a.teacherId]?.get(d)?.set(p, true)
                                        if (state.getSubject(cls.id, a.subjectId)?.isLab == true) {
                                            labCount[d][p]++
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            units.filter { it.isFrozen }.forEach { placedCount[it.id] = it.daysPerWeek }

            fun canPlaceSingle(unit: SlotUnit, d: Int, p: Int, ignoreConsec: Boolean, ignoreSameDaySub: Boolean): Boolean {
                for (trg in unit.targets) {
                    val cls = state.getClass(trg.classId) ?: return false
                    if (p >= state.getClassDayMax(cls, d)) return false
                    if (grid[trg.classId]?.get(d)?.get(p) != null) return false
                    if (!ignoreSameDaySub && classDaySubs[trg.classId]?.get(d)?.contains(trg.subId) == true) return false
                }
                if (p !in unit.allowedPeriods) return false
                if (rules.enableLabLimits && unit.isLab && labCount[d][p] >= rules.labMaxParallel) return false

                for (tid in unit.teachers) {
                    val tb = tBusy[tid] ?: continue
                    if (tb[d][p]) return false
                    val tRule = state.teacherRules[tid]
                    if (tRule?.blocked?.get("$d-$p") == true) return false
                    if (tRule?.maxPerDay != null && tb[d].count { it } >= tRule.maxPerDay) return false
                    if (!ignoreConsec && createsThreeConsecutive(tb[d], p, breakResets, breakAfter, rules.noThreeConsecutive)) return false
                }
                return true
            }

            fun canPlace(unit: SlotUnit, d: Int, p: Int, ignoreConsec: Boolean = false): Boolean {
                if (unit.len == 2) {
                    if (p == breakAfter || p >= 7) return false
                    if (!canPlaceSingle(unit, d, p, ignoreConsec, false)) return false
                    unit.teachers.forEach { tid -> tBusy[tid]?.get(d)?.set(p, true) }
                    val ok2 = canPlaceSingle(unit, d, p + 1, ignoreConsec, true)
                    unit.teachers.forEach { tid -> tBusy[tid]?.get(d)?.set(p, false) }
                    return ok2
                }
                return canPlaceSingle(unit, d, p, ignoreConsec, false)
            }

            fun placeUnit(unit: SlotUnit, d: Int, p: Int) {
                fun doSingle(per: Int) {
                    val byClass = mutableMapOf<String, MutableList<String>>()
                    unit.targets.forEach { trg ->
                        byClass.getOrPut(trg.classId) { mutableListOf() }.add(trg.assignId)
                        classDaySubs[trg.classId]?.get(d)?.add(trg.subId)
                    }
                    byClass.forEach { (cid, ids) ->
                        grid[cid]?.get(d)?.set(per, ids)
                    }
                    unit.teachers.forEach { tid -> tBusy[tid]?.get(d)?.set(per, true) }
                    if (unit.isLab) labCount[d][per]++
                }
                doSingle(p)
                if (unit.len == 2) doSingle(p + 1)
                placedCount[unit.id] = (placedCount[unit.id] ?: 0) + 1
            }

            // 1. Fixed / Pinned slots
            units.filter { !it.isFrozen }.forEach { u ->
                u.fixedSlots.forEach { key ->
                    if ((placedCount[u.id] ?: 0) >= u.daysPerWeek) return@forEach
                    val parts = key.split("-")
                    if (parts.size != 2) return@forEach
                    val d = parts[0].toIntOrNull() ?: return@forEach
                    val p = parts[1].toIntOrNull() ?: return@forEach
                    when {
                        canPlace(u, d, p, false) -> placeUnit(u, d, p)
                        canPlace(u, d, p, true) -> {
                            placeUnit(u, d, p)
                            attemptWarnings.add("লক স্লট (${DAYS_SHORT[d]} ${bn(p + 1)}ম) টানা নিয়ম ছাড়িয়ে বসেছে।")
                        }
                        else -> {
                            val cName = state.getClass(u.targets[0].classId)?.name ?: ""
                            attemptWarnings.add("লক স্লট সংঘর্ষ: $cName (${DAYS_SHORT[d]} ${bn(p + 1)}ম)")
                        }
                    }
                }
            }

            // 2. Class Teachers in Period 0
            state.classes.forEach { cls ->
                if (state.frozenClasses[cls.id] == true) return@forEach
                val ctId = state.classTeachers[cls.id] ?: return@forEach
                if (ctId.isBlank()) return@forEach
                val ctUnits = units.filter { u ->
                    !u.isFrozen && u.len == 1 &&
                        u.targets.any { it.classId == cls.id } &&
                        ctId in u.teachers
                }.sortedByDescending { it.daysPerWeek }

                for (d in 0 until 5) {
                    if (grid[cls.id]?.get(d)?.get(0) != null) continue
                    var placed = false
                    for (u in ctUnits) {
                        if ((placedCount[u.id] ?: 0) >= u.daysPerWeek) continue
                        if (canPlace(u, d, 0, false)) {
                            placeUnit(u, d, 0)
                            placed = true
                            break
                        }
                    }
                    if (!placed) {
                        val tShort = state.getTeacher(ctId)?.shortName ?: ""
                        attemptWarnings.add("${cls.shortName} (${DAYS_SHORT[d]} ১ম): শ্রেণি শিক্ষক \"$tShort\"-এর ক্লাস বসেনি।")
                    }
                }
            }

            fun scoreSlot(unit: SlotUnit, d: Int, p: Int): Double {
                var pen = 0.0
                for (tid in unit.teachers) {
                    val tb = tBusy[tid] ?: continue
                    val arr = tb[d]
                    if (arr[0]) {
                        if (rules.use2ndEmptyRule && p == 1) pen += 50000.0
                        if (rules.use8thEmptyRule && p == 7) pen += 5000.0
                    }
                    val dayLoad = arr.count { it }
                    if (rules.balanceDailyTeacherLoad) {
                        pen += dayLoad * 24.0 + (if (dayLoad >= 4) 40.0 else 0.0)
                    }
                    if (rules.minimizeIdleGaps && dayLoad > 0) {
                        var minP = 8
                        var maxP = -1
                        for (i in 0 until 8) {
                            if (arr[i]) {
                                if (i < minP) minP = i
                                if (i > maxP) maxP = i
                            }
                        }
                        val oldSpan = maxP - minP
                        val newSpan = maxOf(maxP, p) - minOf(minP, p)
                        pen += maxOf(0, newSpan - oldSpan) * 20.0
                    }
                    if (p > 0 && arr[p - 1]) pen += 10.0
                    if (p < 7 && arr[p + 1]) pen += 10.0
                }
                if (unit.preferMorning && p > maxOf(0, breakAfter)) pen += 90.0
                if (rules.avoidLateHeavySubjects && unit.heavy) {
                    if (p >= 5) pen += 120.0
                    if (p >= 6) pen += 180.0
                }
                pen += Random.nextDouble() * 4.0
                return pen
            }

            val deferred = mutableListOf<SlotUnit>()
            val remUnits = units.filter { !it.isFrozen && (placedCount[it.id] ?: 0) < it.daysPerWeek }
                .sortedWith { a, b ->
                    val sA = (a.len * 150) + (a.targets.size * 100) + (8 - a.allowedPeriods.size) * 25 + (a.daysPerWeek - (placedCount[a.id] ?: 0)) * 5
                    val sB = (b.len * 150) + (b.targets.size * 100) + (8 - b.allowedPeriods.size) * 25 + (b.daysPerWeek - (placedCount[b.id] ?: 0)) * 5
                    if (sB != sA) sB.compareTo(sA)
                    else if (randomize) Random.nextInt(-1, 2) else 0
                }

            if (mode == "same") {
                for (unit in remUnits) {
                    var needed = unit.daysPerWeek - (placedCount[unit.id] ?: 0)
                    while (needed > 0) {
                        var bestP = -1
                        var bestDays = emptyList<Int>()
                        var bestClusterScore = Double.NEGATIVE_INFINITY
                        for (p in unit.allowedPeriods) {
                            val validDays = mutableListOf<Pair<Int, Double>>()
                            for (d in 0 until 5) {
                                if (canPlace(unit, d, p, false)) {
                                    validDays.add(d to scoreSlot(unit, d, p))
                                }
                            }
                            if (validDays.isEmpty()) continue
                            validDays.sortBy { it.second }
                            val take = validDays.take(needed)
                            val avgScore = take.sumOf { it.second } / take.size
                            val clusterScore = (take.size * 100000.0) - avgScore
                            if (clusterScore > bestClusterScore) {
                                bestClusterScore = clusterScore
                                bestP = p
                                bestDays = take.map { it.first }
                            }
                        }
                        if (bestP == -1) {
                            repeat(needed) { deferred.add(unit) }
                            break
                        }
                        bestDays.forEach { d -> placeUnit(unit, d, bestP) }
                        needed -= bestDays.size
                    }
                }
            } else {
                val occurrences = mutableListOf<SlotUnit>()
                remUnits.forEach { u ->
                    val rem = u.daysPerWeek - (placedCount[u.id] ?: 0)
                    repeat(rem) { occurrences.add(u) }
                }
                occurrences.sortWith { a, b ->
                    val sA = (a.len * 150) + (a.targets.size * 100) + (8 - a.allowedPeriods.size) * 25 + a.daysPerWeek * 2
                    val sB = (b.len * 150) + (b.targets.size * 100) + (8 - b.allowedPeriods.size) * 25 + b.daysPerWeek * 2
                    if (sB != sA) sB.compareTo(sA)
                    else if (randomize) Random.nextInt(-1, 2) else 0
                }
                val unitUsedPeriods = mutableMapOf<String, MutableSet<Int>>()
                for (unit in occurrences) {
                    if ((placedCount[unit.id] ?: 0) >= unit.daysPerWeek) continue
                    val usedP = unitUsedPeriods.getOrPut(unit.id) { mutableSetOf() }
                    var bestD = -1
                    var bestP = -1
                    var bestScore = Double.POSITIVE_INFINITY
                    for (d in 0 until 5) {
                        for (p in 0 until 8) {
                            if (canPlace(unit, d, p, false)) {
                                var sc = scoreSlot(unit, d, p)
                                if (p in usedP) sc += 35.0
                                if (sc < bestScore) {
                                    bestScore = sc
                                    bestD = d
                                    bestP = p
                                }
                            }
                        }
                    }
                    if (bestD != -1) {
                        placeUnit(unit, bestD, bestP)
                        usedP.add(bestP)
                    } else {
                        deferred.add(unit)
                    }
                }
            }

            // 4. Repair Deferred Units
            val stillUnplaced = mutableListOf<SlotUnit>()
            for (unit in deferred) {
                if ((placedCount[unit.id] ?: 0) >= unit.daysPerWeek) continue
                if (unit.len == 2 || unit.targets.size > 1) {
                    stillUnplaced.add(unit)
                    continue
                }
                val cid = unit.targets[0].classId
                val clsObj = state.getClass(cid) ?: continue
                var repaired = false

                // 1-step repair
                outer1@ for (d1 in 0 until 5) {
                    if (classDaySubs[cid]?.get(d1)?.contains(unit.targets[0].subId) == true) continue
                    for (p1 in 1 until state.getClassDayMax(clsObj, d1)) {
                        if (p1 !in unit.allowedPeriods) continue
                        val existingIds = grid[cid]?.get(d1)?.get(p1) ?: continue
                        val uOk = unit.teachers.all { tid ->
                            val tb = tBusy[tid]!!
                            !tb[d1][p1] &&
                                state.teacherRules[tid]?.blocked?.get("$d1-$p1") != true &&
                                !createsThreeConsecutive(tb[d1], p1, breakResets, breakAfter, rules.noThreeConsecutive)
                        }
                        if (!uOk) continue

                        val occUnit = units.find { u ->
                            !u.isFrozen && u.len == 1 && u.targets.size == 1 &&
                                u.targets[0].classId == cid &&
                                u.assignIds.joinToString("+") == existingIds.joinToString("+")
                        } ?: continue
                        if ("$d1-$p1" in occUnit.fixedSlots) continue

                        for (d2 in 0 until 5) {
                            for (p2 in 0 until state.getClassDayMax(clsObj, d2)) {
                                if (grid[cid]?.get(d2)?.get(p2) != null) continue
                                if (d2 != d1 && classDaySubs[cid]?.get(d2)?.contains(occUnit.targets[0].subId) == true) continue
                                if (p2 !in occUnit.allowedPeriods) continue

                                occUnit.teachers.forEach { tid -> tBusy[tid]?.get(d1)?.set(p1, false) }
                                val canMove = occUnit.teachers.all { tid ->
                                    val tb = tBusy[tid]!!
                                    val tr = state.teacherRules[tid]
                                    !tb[d2][p2] &&
                                        tr?.blocked?.get("$d2-$p2") != true &&
                                        !createsThreeConsecutive(tb[d2], p2, breakResets, breakAfter, rules.noThreeConsecutive) &&
                                        (d2 == d1 || tr?.maxPerDay == null || tb[d2].count { it } < tr.maxPerDay)
                                }
                                if (canMove) {
                                    grid[cid]!![d1][p1] = null
                                    classDaySubs[cid]!![d1].remove(occUnit.targets[0].subId)
                                    grid[cid]!![d2][p2] = occUnit.assignIds
                                    classDaySubs[cid]!![d2].add(occUnit.targets[0].subId)
                                    occUnit.teachers.forEach { tid -> tBusy[tid]?.get(d2)?.set(p2, true) }
                                    placeUnit(unit, d1, p1)
                                    repaired = true
                                    break@outer1
                                } else {
                                    occUnit.teachers.forEach { tid -> tBusy[tid]?.get(d1)?.set(p1, true) }
                                }
                            }
                        }
                    }
                }

                // 2-step repair
                if (!repaired && rules.enableDeepSwap) {
                    var checks = 0
                    outer2@ for (d1 in 0 until 5) {
                        if (classDaySubs[cid]?.get(d1)?.contains(unit.targets[0].subId) == true) continue
                        for (p1 in 1 until state.getClassDayMax(clsObj, d1)) {
                            if (p1 !in unit.allowedPeriods) continue
                            val existingIds1 = grid[cid]?.get(d1)?.get(p1) ?: continue
                            val uOk = unit.teachers.all { tid ->
                                val tb = tBusy[tid]!!
                                !tb[d1][p1] &&
                                    state.teacherRules[tid]?.blocked?.get("$d1-$p1") != true &&
                                    !createsThreeConsecutive(tb[d1], p1, breakResets, breakAfter, rules.noThreeConsecutive)
                            }
                            if (!uOk) continue
                            val occ1 = units.find { u ->
                                !u.isFrozen && u.len == 1 && u.targets.size == 1 &&
                                    u.targets[0].classId == cid &&
                                    u.assignIds.joinToString("+") == existingIds1.joinToString("+")
                            } ?: continue
                            if ("$d1-$p1" in occ1.fixedSlots) continue

                            for (d2 in 0 until 5) {
                                for (p2 in 1 until state.getClassDayMax(clsObj, d2)) {
                                    val existingIds2 = grid[cid]?.get(d2)?.get(p2) ?: continue
                                    if (d2 == d1 && p2 == p1) continue
                                    if (++checks > 350) break@outer2
                                    val occ2 = units.find { u ->
                                        !u.isFrozen && u.len == 1 && u.targets.size == 1 &&
                                            u.targets[0].classId == cid &&
                                            u.assignIds.joinToString("+") == existingIds2.joinToString("+")
                                    } ?: continue
                                    if ("$d2-$p2" in occ2.fixedSlots) continue
                                    if (d2 != d1 && classDaySubs[cid]?.get(d2)?.contains(occ1.targets[0].subId) == true) continue
                                    if (p2 !in occ1.allowedPeriods) continue

                                    occ1.teachers.forEach { tid -> tBusy[tid]?.get(d1)?.set(p1, false) }
                                    occ2.teachers.forEach { tid -> tBusy[tid]?.get(d2)?.set(p2, false) }

                                    val occ1Ok = occ1.teachers.all { tid ->
                                        val tb = tBusy[tid]!!
                                        !tb[d2][p2] &&
                                            state.teacherRules[tid]?.blocked?.get("$d2-$p2") != true &&
                                            !createsThreeConsecutive(tb[d2], p2, breakResets, breakAfter, rules.noThreeConsecutive)
                                    }
                                    if (occ1Ok) {
                                        for (d3 in 0 until 5) {
                                            for (p3 in 0 until state.getClassDayMax(clsObj, d3)) {
                                                if (grid[cid]?.get(d3)?.get(p3) != null) continue
                                                if (d3 != d2 && classDaySubs[cid]?.get(d3)?.contains(occ2.targets[0].subId) == true) continue
                                                if (p3 !in occ2.allowedPeriods) continue
                                                val occ2Ok = occ2.teachers.all { tid ->
                                                    val tb = tBusy[tid]!!
                                                    !tb[d3][p3] &&
                                                        state.teacherRules[tid]?.blocked?.get("$d3-$p3") != true &&
                                                        !createsThreeConsecutive(tb[d3], p3, breakResets, breakAfter, rules.noThreeConsecutive)
                                                }
                                                if (occ2Ok) {
                                                    grid[cid]!![d1][p1] = null
                                                    classDaySubs[cid]!![d1].remove(occ1.targets[0].subId)
                                                    grid[cid]!![d2][p2] = occ1.assignIds
                                                    classDaySubs[cid]!![d2].add(occ1.targets[0].subId)
                                                    occ1.teachers.forEach { tid -> tBusy[tid]?.get(d2)?.set(p2, true) }
                                                    classDaySubs[cid]!![d2].remove(occ2.targets[0].subId)
                                                    grid[cid]!![d3][p3] = occ2.assignIds
                                                    classDaySubs[cid]!![d3].add(occ2.targets[0].subId)
                                                    occ2.teachers.forEach { tid -> tBusy[tid]?.get(d3)?.set(p3, true) }
                                                    placeUnit(unit, d1, p1)
                                                    repaired = true
                                                    break@outer2
                                                }
                                            }
                                        }
                                    }
                                    occ1.teachers.forEach { tid -> tBusy[tid]?.get(d1)?.set(p1, true) }
                                    occ2.teachers.forEach { tid -> tBusy[tid]?.get(d2)?.set(p2, true) }
                                }
                            }
                        }
                    }
                }
                if (!repaired) stillUnplaced.add(unit)
            }

            // Metrics & Penalty
            var p2V = 0
            var p8V = 0
            var totalCtDays = 0
            var totalIdleGaps = 0
            var teacherDayCount = 0
            val violatingTeachers = mutableSetOf<String>()

            state.teachers.forEach { t ->
                val tb = tBusy[t.id] ?: return@forEach
                for (d in 0 until 5) {
                    val arr = tb[d]
                    if (arr[0]) {
                        totalCtDays++
                        if (arr[1]) { p2V++; violatingTeachers.add(t.id) }
                        if (arr[7]) { p8V++; violatingTeachers.add(t.id) }
                    }
                    val cnt = arr.count { it }
                    if (cnt > 0) {
                        teacherDayCount++
                        var minP = 8
                        var maxP = -1
                        for (i in 0 until 8) {
                            if (arr[i]) {
                                if (i < minP) minP = i
                                if (i > maxP) maxP = i
                            }
                        }
                        totalIdleGaps += (maxP - minP + 1) - cnt
                    }
                }
            }

            var samePeriodBreaks = 0
            if (mode == "same") {
                simAssignments.forEach { a ->
                    if (a.daysPerWeek <= 1) return@forEach
                    val pSet = mutableSetOf<Int>()
                    for (d in 0 until 5) {
                        for (p in 0 until 8) {
                            if (grid[a.classId]?.get(d)?.get(p)?.contains(a.id) == true) {
                                pSet.add(p)
                            }
                        }
                    }
                    if (pSet.size > 1) samePeriodBreaks += (pSet.size - 1)
                }
            }

            val totalPenalty: Long =
                (stillUnplaced.size * 1_000_000L) +
                    (samePeriodBreaks * 50_000L) +
                    ((if (rules.use2ndEmptyRule) p2V else 0) * 10_000L) +
                    ((if (rules.use8thEmptyRule) p8V else 0) * 600L) +
                    (if (rules.minimizeIdleGaps) totalIdleGaps * 15L else 0L)

            val immutableGrid = grid.mapValues { (_, dayArr) ->
                dayArr.map { perArr -> perArr.toList() }
            }

            return SolverAttemptResult(
                grid = immutableGrid,
                tBusy = tBusy,
                attemptWarnings = attemptWarnings,
                stillUnplaced = stillUnplaced,
                p2V = p2V,
                p8V = p8V,
                totalCtDays = totalCtDays,
                totalIdleGaps = totalIdleGaps,
                teacherDayCount = teacherDayCount,
                samePeriodBreaks = samePeriodBreaks,
                violatingTeachers = violatingTeachers,
                totalPenalty = totalPenalty
            )
        }

        var best: SolverAttemptResult? = null
        val tries = if (rules.enableDeepSwap) restarts else minOf(25, restarts)
        for (i in 0 until tries) {
            val res = runAttempt(i > 0)
            if (best == null || res.totalPenalty < best.totalPenalty) {
                best = res
                if (best.totalPenalty == 0L) break
            }
        }
        return best!!
    }

    private fun buildSmartSuggestions(state: RoutineAppState, bestResult: SolverAttemptResult): List<String> {
        val suggestions = mutableListOf<String>()
        val loadMap = state.getTeacherLoadMap()
        val ctIds = state.classTeachers.values.filter { it.isNotBlank() }.toSet()

        state.classes.forEach { cls ->
            val q = state.getClassQuotaInfo(cls.id)
            if (q.used in 1 until q.quota) {
                val diff = q.quota - q.used
                suggestions.add("\"${cls.name}\"-এ ${bn(diff)}টি ঘণ্টা এখনো খালি আছে (বণ্টন: ${bn(q.used)}/${bn(q.quota)})।")
            }
        }

        if (bestResult.stillUnplaced.isNotEmpty() || (state.rules.use2ndEmptyRule && bestResult.p2V > 0)) {
            val targetIds = (bestResult.violatingTeachers + bestResult.stillUnplaced.flatMap { it.teachers }).toSet()
            val lightTeachers = state.teachers
                .filter { it.id !in ctIds && it.id !in targetIds }
                .sortedBy { loadMap[it.id] ?: 0 }
            val inBlock = (state.parallelBlocks.flatMap { it.groupA + it.groupB } +
                state.combinedBlocks.flatMap { it.assignIds }).toSet()
            val cands = state.assignments.filter {
                it.teacherId in targetIds && it.id !in inBlock && it.daysPerWeek in 2..4
            }

            var probes = 0
            for (c in cands) {
                if (probes >= 6 || suggestions.size >= 5) break
                probes++
                val cls = state.getClass(c.classId)
                val sub = state.getSubject(c.classId, c.subjectId)
                val tea = state.getTeacher(c.teacherId)
                val cloned = state.assignments.map {
                    if (it.id == c.id) it.copy(daysPerWeek = it.daysPerWeek - 1) else it
                }
                val res = solveRoutineEngine(state, cloned, "different", 8)
                if (res.totalPenalty < bestResult.totalPenalty) {
                    val altT = lightTeachers.firstOrNull()
                    val extra = if (altT != null) " (কোটা ঠিক রাখতে ওই ১ দিন হালকা শিক্ষক \"${altT.name}\"-এর বিষয়ে দিতে পারেন)" else ""
                    suggestions.add("${cls?.name ?: ""} — ${sub?.name ?: ""}: এটি ${bn(c.daysPerWeek)} দিনের বদলে ${bn(c.daysPerWeek - 1)} দিন দিলে রুটিন সহজ হবে$extra।")
                } else if (lightTeachers.isNotEmpty()) {
                    val altT = lightTeachers.first()
                    val clonedB = state.assignments.map {
                        if (it.id == c.id) it.copy(teacherId = altT.id) else it
                    }
                    val resB = solveRoutineEngine(state, clonedB, "different", 8)
                    if (resB.totalPenalty < bestResult.totalPenalty) {
                        suggestions.add("শিক্ষক পরিবর্তন (${cls?.name ?: ""} — ${sub?.name ?: ""}): \"${tea?.name ?: ""}\"-এর বদলে \"${altT.name}\"-কে দিলে জট ও ২য় ঘণ্টার চাপ কমবে।")
                    }
                }
            }
        }
        return suggestions
    }

    fun evaluateSwapSafety(state: RoutineAppState, cid: String, d1: Int, p1: Int, d2: Int, p2: Int): SwapSafety {
        val cGrid = state.routine?.grid?.get(cid) ?: return SwapSafety.SAFE
        val cellA = cGrid.getOrNull(d1)?.getOrNull(p1)
        val cellB = cGrid.getOrNull(d2)?.getOrNull(p2)
        var hasClash = false
        var hasWarn = false
        val breakAfter = state.getActiveProfile().breakAfter

        fun checkMove(assignIds: List<String>?, targetD: Int, targetP: Int) {
            if (assignIds.isNullOrEmpty()) return
            assignIds.forEach { aid ->
                val a = state.assignments.find { it.id == aid } ?: return@forEach
                if (state.teacherRules[a.teacherId]?.blocked?.get("$targetD-$targetP") == true) {
                    hasClash = true
                }
                val tDayBusy = BooleanArray(8)
                state.classes.forEach { oc ->
                    for (pp in 0 until 8) {
                        if (oc.id == cid && ((targetD == d1 && pp == p1) || (targetD == d2 && pp == p2))) continue
                        val cell = state.routine?.grid?.get(oc.id)?.getOrNull(targetD)?.getOrNull(pp)
                        if (cell != null && cell.any { id -> state.assignments.find { it.id == id }?.teacherId == a.teacherId }) {
                            tDayBusy[pp] = true
                            if (pp == targetP) hasClash = true
                        }
                    }
                }
                if (createsThreeConsecutive(tDayBusy, targetP, state.rules.breakResetsConsecutive, breakAfter, state.rules.noThreeConsecutive)) {
                    hasWarn = true
                }
                if (tDayBusy[0] && (targetP == 1 || targetP == 7)) {
                    hasWarn = true
                }
            }
        }

        checkMove(cellA, d2, p2)
        checkMove(cellB, d1, p1)
        return when {
            hasClash -> SwapSafety.CLASH
            hasWarn -> SwapSafety.WARN
            else -> SwapSafety.SAFE
        }
    }

    fun getFreeTeachersForSlot(state: RoutineAppState, d: Int, p: Int): List<FreeTeacherInfo> {
        val routine = state.routine ?: return emptyList()
        val br = state.getActiveProfile().breakAfter
        val breakResets = state.rules.breakResetsConsecutive
        val busyDay = state.teachers.associate { it.id to BooleanArray(8) }

        state.classes.forEach { cls ->
            for (per in 0 until 8) {
                val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(per) ?: continue
                cell.forEach { aid ->
                    val a = state.assignments.find { it.id == aid }
                    if (a != null) busyDay[a.teacherId]?.set(per, true)
                }
            }
        }

        return state.teachers.filter { t ->
            busyDay[t.id]?.get(p) == false
        }.map { t ->
            val isB = state.teacherRules[t.id]?.blocked?.get("$d-$p") == true
            val b3 = createsThreeConsecutive(busyDay[t.id]!!, p, breakResets, br, state.rules.noThreeConsecutive)
            FreeTeacherInfo(teacher = t, isBlocked = isB, causesThreeConsecutive = b3)
        }
    }

    fun getCurrentLiveStatus(state: RoutineAppState): LiveStatusInfo? {
        val routine = state.routine ?: return null
        val cal = Calendar.getInstance()
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        // Calendar.SUNDAY == 1 .. THURSDAY == 5, FRIDAY == 6, SATURDAY == 7
        if (dayOfWeek == Calendar.FRIDAY || dayOfWeek == Calendar.SATURDAY) {
            return LiveStatusInfo(
                isHoliday = true,
                holidayName = if (dayOfWeek == Calendar.FRIDAY) "শুক্রবার" else "শনিবার"
            )
        }
        val jsDay = dayOfWeek - Calendar.SUNDAY // 0..4
        val curMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val periods = state.getActivePeriods()
        var curP = -1

        periods.forEachIndexed { idx, p ->
            val parts = enNum(p.time).split(Regex("[-–—]"))
            if (parts.size == 2) {
                fun parseM(s: String): Int {
                    val hm = s.trim().split(":")
                    val h = hm.getOrNull(0)?.toIntOrNull() ?: return -1
                    val m = hm.getOrNull(1)?.toIntOrNull() ?: 0
                    val h24 = if (h < 7) h + 12 else h
                    return h24 * 60 + m
                }
                val st = parseM(parts[0])
                val en = parseM(parts[1])
                if (st >= 0 && en >= 0 && curMin in st..en) curP = idx
            }
        }

        if (curP == -1) {
            return LiveStatusInfo(
                isHoliday = false,
                dayName = DAYS.getOrElse(jsDay) { "" },
                currentPeriod = null,
                profileName = state.getActiveProfile().name
            )
        }

        val busyNow = mutableSetOf<String>()
        state.classes.forEach { cls ->
            val cell = routine.grid[cls.id]?.getOrNull(jsDay)?.getOrNull(curP) ?: return@forEach
            cell.forEach { aid ->
                state.assignments.find { it.id == aid }?.let { busyNow.add(it.teacherId) }
            }
        }
        val freeNow = state.teachers.filter { it.id !in busyNow }.map { it.shortName }

        return LiveStatusInfo(
            isHoliday = false,
            dayName = DAYS.getOrElse(jsDay) { "" },
            currentPeriod = periods[curP],
            profileName = state.getActiveProfile().name,
            freeTeachers = freeNow
        )
    }
}

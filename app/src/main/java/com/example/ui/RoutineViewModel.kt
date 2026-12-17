package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DefaultRoutineData
import com.example.data.local.RoutineDatabase
import com.example.data.local.RoutineRepository
import com.example.model.*
import com.example.solver.PreCheckResult
import com.example.solver.RoutineSolverEngine
import com.example.solver.SwapSafety
import com.example.util.BengaliUtils.bn
import com.example.util.BengaliUtils.uid
import com.example.util.getActiveProfile
import com.example.util.getClass
import com.example.util.getClassQuotaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab(val label: String) {
    ASSIGN("বণ্টন"),
    TEACHERS("শিক্ষক"),
    RULES("শর্তাবলি"),
    ROUTINE("রুটিন"),
    SETTINGS("সেটিংস")
}

data class SwapCellCoord(val classId: String, val day: Int, val period: Int)

class RoutineViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: RoutineRepository

    val appState: StateFlow<RoutineAppState>
    val drafts: StateFlow<List<RoutineDraft>>

    private val _selectedTab = MutableStateFlow(AppTab.ASSIGN)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _preCheckResult = MutableStateFlow<PreCheckResult?>(null)
    val preCheckResult: StateFlow<PreCheckResult?> = _preCheckResult.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _swapMode = MutableStateFlow(false)
    val swapMode: StateFlow<Boolean> = _swapMode.asStateFlow()

    private val _swapFirstCell = MutableStateFlow<SwapCellCoord?>(null)
    val swapFirstCell: StateFlow<SwapCellCoord?> = _swapFirstCell.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    init {
        val db = RoutineDatabase.getInstance(application)
        repository = RoutineRepository(db.routineDao())

        appState = repository.stateFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DefaultRoutineData.createDefaultState()
        )
        drafts = repository.draftsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    private fun updateState(transform: (RoutineAppState) -> RoutineAppState) {
        val updated = transform(appState.value)
        viewModelScope.launch {
            repository.saveState(updated)
        }
    }

    fun notify(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    // ==================== TAB 1: ASSIGNMENTS ====================
    fun selectAssignClass(classId: String) {
        updateState { it.copy(selectedAssignClass = classId) }
    }

    fun saveClassTeacher(teacherId: String?) {
        updateState { st ->
            val map = st.classTeachers.toMutableMap()
            if (teacherId.isNullOrBlank()) map.remove(st.selectedAssignClass)
            else map[st.selectedAssignClass] = teacherId
            st.copy(classTeachers = map)
        }
    }

    fun saveAssignment(
        editId: String?,
        subjectId: String,
        teacherId: String,
        daysPerWeek: Int,
        preferMorning: Boolean,
        doublePeriod: Boolean,
        allowedPeriods: List<Int>,
        fixedSlots: List<String>
    ): Boolean {
        if (subjectId.isBlank()) {
            notify("কোনো অবশিষ্ট বিষয় নির্বাচিত নেই।")
            return false
        }
        if (teacherId.isBlank()) {
            notify("অনুগ্রহ করে একজন শিক্ষক নির্বাচন করুন।")
            return false
        }
        if (doublePeriod && daysPerWeek < 2) {
            notify("যুগ্ম ঘণ্টার জন্য অন্তত ২ দিন থাকতে হবে।")
            return false
        }
        if (allowedPeriods.isEmpty()) {
            notify("অন্তত একটি ঘণ্টা চালু রাখুন।")
            return false
        }
        if (fixedSlots.size > daysPerWeek) {
            notify("সাপ্তাহিক দিন ${bn(daysPerWeek)}টি, কিন্তু স্লট লক করেছেন ${bn(fixedSlots.size)}টি!")
            return false
        }

        val cid = appState.value.selectedAssignClass
        val item = AssignmentInfo(
            id = editId ?: uid(),
            classId = cid,
            subjectId = subjectId,
            teacherId = teacherId,
            daysPerWeek = daysPerWeek,
            preferMorning = preferMorning,
            doublePeriod = doublePeriod,
            allowedPeriods = allowedPeriods,
            fixedSlots = fixedSlots
        )
        updateState { st ->
            val list = st.assignments.toMutableList()
            if (editId != null) {
                val idx = list.indexOfFirst { it.id == editId }
                if (idx != -1) list[idx] = item else list.add(item)
            } else {
                list.add(item)
            }
            st.copy(assignments = list)
        }
        notify(if (editId != null) "বণ্টন আপডেট করা হয়েছে।" else "নতুন বণ্টন যুক্ত করা হয়েছে।")
        return true
    }

    fun deleteAssignment(id: String) {
        updateState { st ->
            val newAssigns = st.assignments.filterNot { it.id == id }
            val newParallel = st.parallelBlocks.map { b ->
                b.copy(
                    groupA = b.groupA.filterNot { it == id },
                    groupB = b.groupB.filterNot { it == id }
                )
            }.filter { it.groupA.isNotEmpty() && it.groupB.isNotEmpty() }
            val newCombined = st.combinedBlocks.map { c ->
                c.copy(assignIds = c.assignIds.filterNot { it == id })
            }.filter { it.assignIds.size >= 2 }

            st.copy(
                assignments = newAssigns,
                parallelBlocks = newParallel,
                combinedBlocks = newCombined
            )
        }
        notify("বণ্টন মুছে ফেলা হয়েছে।")
    }

    fun createParallelBlock(groupA: List<String>, groupB: List<String>) {
        if (groupA.isEmpty() || groupB.isEmpty()) {
            notify("দুই পাশেই অন্তত একটি বিষয় নির্বাচন করুন।")
            return
        }
        updateState { st ->
            val cid = st.selectedAssignClass
            st.copy(
                parallelBlocks = st.parallelBlocks + ParallelBlock(
                    id = uid(),
                    classId = cid,
                    groupA = groupA,
                    groupB = groupB
                )
            )
        }
        notify("গ্রুপ প্যারালাল যুক্ত হয়েছে।")
    }

    fun removeParallelBlock(bid: String) {
        updateState { st ->
            st.copy(parallelBlocks = st.parallelBlocks.filterNot { it.id == bid })
        }
    }

    fun createCombinedBlock(id1: String, id2: String) {
        if (id1.isBlank() || id2.isBlank() || id1 == id2) {
            notify("ভিন্ন দুটি শ্রেণির বণ্টন নির্বাচন করুন।")
            return
        }
        val st = appState.value
        val a1 = st.assignments.find { it.id == id1 } ?: return
        val a2 = st.assignments.find { it.id == id2 } ?: return
        if (a1.classId == a2.classId) {
            notify("যৌথ ক্লাস ভিন্ন দুটি শ্রেণির মধ্যে হতে হবে।")
            return
        }
        if (a1.teacherId != a2.teacherId) {
            notify("যৌথ ক্লাসের জন্য উভয় বিষয়ের শিক্ষক একই হতে হবে!")
            return
        }
        if (a1.daysPerWeek != a2.daysPerWeek) {
            notify("উভয়ের সাপ্তাহিক দিন সমান হতে হবে।")
            return
        }
        updateState { cur ->
            cur.copy(combinedBlocks = cur.combinedBlocks + CombinedBlock(id = uid(), assignIds = listOf(id1, id2)))
        }
        notify("যৌথ ক্লাস যুক্ত হয়েছে।")
    }

    fun removeCombinedBlock(cid: String) {
        updateState { st ->
            st.copy(combinedBlocks = st.combinedBlocks.filterNot { it.id == cid })
        }
    }

    // ==================== TAB 2: TEACHERS & BLOCKS ====================
    fun toggleTeacherBlock(tid: String, d: Int, p: Int) {
        updateState { st ->
            val rulesMap = st.teacherRules.toMutableMap()
            val cur = rulesMap[tid] ?: TeacherRule()
            val blocked = cur.blocked.toMutableMap()
            val key = "$d-$p"
            if (blocked[key] == true) blocked.remove(key) else blocked[key] = true
            rulesMap[tid] = cur.copy(blocked = blocked)
            st.copy(teacherRules = rulesMap)
        }
    }

    fun toggleTeacherRowBlock(tid: String, d: Int) {
        updateState { st ->
            val rulesMap = st.teacherRules.toMutableMap()
            val cur = rulesMap[tid] ?: TeacherRule()
            val blocked = cur.blocked.toMutableMap()
            val allBlocked = (0 until 8).all { p -> blocked["$d-$p"] == true }
            for (p in 0 until 8) {
                if (allBlocked) blocked.remove("$d-$p") else blocked["$d-$p"] = true
            }
            rulesMap[tid] = cur.copy(blocked = blocked)
            st.copy(teacherRules = rulesMap)
        }
    }

    fun toggleTeacherColBlock(tid: String, p: Int) {
        updateState { st ->
            val rulesMap = st.teacherRules.toMutableMap()
            val cur = rulesMap[tid] ?: TeacherRule()
            val blocked = cur.blocked.toMutableMap()
            val allBlocked = (0 until 5).all { d -> blocked["$d-$p"] == true }
            for (d in 0 until 5) {
                if (allBlocked) blocked.remove("$d-$p") else blocked["$d-$p"] = true
            }
            rulesMap[tid] = cur.copy(blocked = blocked)
            st.copy(teacherRules = rulesMap)
        }
    }

    fun applyTeacherPreset(tid: String, preset: String) {
        updateState { st ->
            val rulesMap = st.teacherRules.toMutableMap()
            val cur = rulesMap[tid] ?: TeacherRule()
            val blocked = cur.blocked.toMutableMap()
            val br = st.getActiveProfile().breakAfter
            when (preset) {
                "no1st" -> for (d in 0 until 5) blocked["$d-0"] = true
                "onlyMorning" -> for (d in 0 until 5) for (p in (br + 1) until 8) blocked["$d-$p"] = true
                "clear" -> blocked.clear()
            }
            rulesMap[tid] = cur.copy(blocked = blocked)
            st.copy(teacherRules = rulesMap)
        }
    }

    fun saveTeacherMaxPerDay(tid: String, maxPerDay: Int?) {
        updateState { st ->
            val rulesMap = st.teacherRules.toMutableMap()
            val cur = rulesMap[tid] ?: TeacherRule()
            rulesMap[tid] = cur.copy(maxPerDay = maxPerDay)
            st.copy(teacherRules = rulesMap)
        }
    }

    // ==================== TAB 3: RULES & SCHEDULE ====================
    fun updateRules(transform: (SolverRules) -> SolverRules) {
        updateState { it.copy(rules = transform(it.rules)) }
    }

    fun switchScheduleProfile(profileKey: String) {
        updateState { it.copy(settings = it.settings.copy(activeProfile = profileKey)) }
    }

    fun updateActiveProfile(transform: (ScheduleProfile) -> ScheduleProfile) {
        updateState { st ->
            val key = st.settings.activeProfile
            val curProf = st.getActiveProfile()
            val newProfiles = st.settings.profiles.toMutableMap()
            newProfiles[key] = transform(curProf)
            st.copy(settings = st.settings.copy(profiles = newProfiles))
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        updateState { it.copy(settings = transform(it.settings)) }
    }

    // ==================== TAB 4: ROUTINE, SOLVER, SWAP, DRAFTS ====================
    fun runPreCheck() {
        _preCheckResult.value = RoutineSolverEngine.runPreCheck(appState.value)
    }

    fun generateAutoRoutine(mode: String) {
        val st = appState.value
        if (st.assignments.isEmpty()) {
            notify("আগে \"বণ্টন\" ট্যাব থেকে বিষয় ও শিক্ষক বণ্টন করুন।")
            return
        }
        if (_isGenerating.value) return
        _isGenerating.value = true
        viewModelScope.launch {
            val generated = withContext(Dispatchers.Default) {
                RoutineSolverEngine.generateRoutine(st, mode)
            }
            updateState { it.copy(routine = generated) }
            _swapFirstCell.value = null
            _isGenerating.value = false
            notify("অটো রুটিন তৈরি সম্পন্ন (${bn(generated.scorecard.placePct)}% সফলতা)")
        }
    }

    fun toggleFreezeClass(cid: String) {
        updateState { st ->
            val map = st.frozenClasses.toMutableMap()
            if (map[cid] == true) map.remove(cid) else map[cid] = true
            st.copy(frozenClasses = map)
        }
    }

    fun toggleSwapMode() {
        if (appState.value.routine == null) {
            notify("প্রথমে অটো রুটিন তৈরি করুন।")
            return
        }
        _swapMode.value = !_swapMode.value
        _swapFirstCell.value = null
    }

    fun clearSwapSelection() {
        _swapFirstCell.value = null
    }

    fun handleSwapCellClick(cid: String, d: Int, p: Int, onClashConfirmRequired: (SwapCellCoord) -> Unit) {
        if (!_swapMode.value || p == 0) return
        val first = _swapFirstCell.value
        if (first == null) {
            _swapFirstCell.value = SwapCellCoord(cid, d, p)
            return
        }
        if (first.classId != cid) {
            notify("একই শ্রেণির দুটি ঘরের মধ্যে অদলবদল করুন।")
            _swapFirstCell.value = null
            return
        }
        if (first.day == d && first.period == p) {
            _swapFirstCell.value = null
            return
        }
        val safety = RoutineSolverEngine.evaluateSwapSafety(appState.value, cid, first.day, first.period, d, p)
        if (safety == SwapSafety.CLASH) {
            onClashConfirmRequired(SwapCellCoord(cid, d, p))
        } else {
            commitSwap(first, SwapCellCoord(cid, d, p))
        }
    }

    fun commitSwap(first: SwapCellCoord, second: SwapCellCoord) {
        updateState { st ->
            val routine = st.routine ?: return@updateState st
            val grid = routine.grid.toMutableMap()
            val cGrid = grid[first.classId]?.map { it.toMutableList() }?.toMutableList() ?: return@updateState st
            val tmp = cGrid[first.day][first.period]
            cGrid[first.day][first.period] = cGrid[second.day][second.period]
            cGrid[second.day][second.period] = tmp
            grid[first.classId] = cGrid.map { it.toList() }
            st.copy(routine = routine.copy(grid = grid))
        }
        _swapFirstCell.value = null
        notify("ক্লাস অদলবদল সম্পন্ন হয়েছে।")
    }

    fun saveCurrentDraft(name: String) {
        val routine = appState.value.routine ?: run {
            notify("আগে একটি রুটিন তৈরি করুন।")
            return
        }
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val savedAt = bn(SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()))
        val draft = RoutineDraft(id = uid(), name = trimmed, savedAt = savedAt, routine = routine)
        viewModelScope.launch {
            repository.saveDraft(draft, drafts.value.map { it.id })
            notify("খসড়া সেভ হয়েছে: $trimmed")
        }
    }

    fun loadDraft(draft: RoutineDraft) {
        updateState { it.copy(routine = draft.routine) }
        _swapFirstCell.value = null
        notify("খসড়া লোড করা হয়েছে: ${draft.name}")
    }

    fun deleteDraft(id: String) {
        viewModelScope.launch {
            repository.deleteDraft(id)
        }
    }

    // ==================== TAB 5: SETTINGS, BACKUP, MANAGE ====================
    fun buildBackupJson(): String = repository.exportBackupJson(appState.value, drafts.value)

    fun markBackupExported() {
        updateState { it.copy(settings = it.settings.copy(lastBackupAt = System.currentTimeMillis())) }
        notify("ব্যাকআপ সফলভাবে সেভ হয়েছে।")
    }

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val res = repository.importBackupJson(json)
            if (res.isSuccess) notify("ব্যাকআপ সফলভাবে লোড হয়েছে!")
            else notify("ত্রুটি: ${res.exceptionOrNull()?.message ?: "অকার্যকর ফাইল"}")
        }
    }

    fun clearAssignmentsOnly() {
        updateState {
            it.copy(
                assignments = emptyList(),
                parallelBlocks = emptyList(),
                combinedBlocks = emptyList(),
                classTeachers = emptyMap(),
                frozenClasses = emptyMap(),
                routine = null
            )
        }
        _preCheckResult.value = null
        notify("সকল বণ্টন ও রুটিন মুছে ফেলা হয়েছে।")
    }

    fun factoryReset() {
        viewModelScope.launch {
            repository.clearDrafts()
            repository.saveState(DefaultRoutineData.createDefaultState())
            _preCheckResult.value = null
            _swapMode.value = false
            _swapFirstCell.value = null
            notify("অ্যাপ প্রাথমিক অবস্থায় ফিরিয়ে আনা হয়েছে।")
        }
    }

    fun addNewClass(name: String, shortName: String, maxPerDay: Int) {
        if (name.isBlank()) { notify("শ্রেণির নাম লিখুন।"); return }
        val newCls = ClassInfo(
            id = uid(),
            name = name.trim(),
            shortName = shortName.trim().ifBlank { name.trim().take(8) },
            maxPerDay = maxPerDay.coerceIn(1, 8),
            weeklyQuota = maxPerDay.coerceIn(1, 8) * 5,
            subjects = emptyList()
        )
        updateState { it.copy(classes = it.classes + newCls) }
        notify("নতুন শ্রেণি যুক্ত হয়েছে: ${newCls.name}")
    }

    fun deleteClass(cid: String) {
        if (appState.value.classes.size <= 1) { notify("অন্তত একটি শ্রেণি থাকতে হবে।"); return }
        updateState { st ->
            val newClasses = st.classes.filterNot { it.id == cid }
            val newAssigns = st.assignments.filterNot { it.classId == cid }
            val newCT = st.classTeachers.toMutableMap().apply { remove(cid) }
            val sel = if (st.selectedAssignClass == cid) newClasses.first().id else st.selectedAssignClass
            st.copy(
                classes = newClasses,
                assignments = newAssigns,
                parallelBlocks = st.parallelBlocks.filterNot { it.classId == cid },
                classTeachers = newCT,
                selectedAssignClass = sel
            )
        }
    }

    fun copyClassStructure(fromId: String, toId: String, includeAssignments: Boolean) {
        if (fromId == toId) { notify("ভিন্ন দুটি শ্রেণি নির্বাচন করুন।"); return }
        val st = appState.value
        val src = st.getClass(fromId) ?: return
        val dst = st.getClass(toId) ?: return

        val subIdMap = mutableMapOf<String, String>()
        val copiedSubs = src.subjects.map { s ->
            val newId = "${dst.id}_${uid().takeLast(5)}"
            subIdMap[s.id] = newId
            s.copy(id = newId)
        }
        val newClasses = st.classes.map { c ->
            if (c.id == dst.id) c.copy(subjects = copiedSubs) else c
        }
        var newAssigns = st.assignments
        if (includeAssignments) {
            newAssigns = st.assignments.filterNot { it.classId == dst.id } +
                st.assignments.filter { it.classId == src.id }.mapNotNull { a ->
                    val newSubId = subIdMap[a.subjectId] ?: return@mapNotNull null
                    a.copy(id = uid(), classId = dst.id, subjectId = newSubId)
                }
        }
        updateState { it.copy(classes = newClasses, assignments = newAssigns) }
        notify("\"${src.name}\" থেকে \"${dst.name}\"-এ সফলভাবে কপি হয়েছে।")
    }

    fun addNewTeacher(name: String, shortName: String, desig: String) {
        if (name.isBlank()) { notify("শিক্ষকের নাম লিখুন।"); return }
        val t = TeacherInfo(
            id = uid(),
            name = name.trim(),
            shortName = shortName.trim().ifBlank { name.trim().take(10) },
            desig = desig.trim().ifBlank { "শিক্ষক" }
        )
        updateState { it.copy(teachers = it.teachers + t) }
        notify("শিক্ষক যুক্ত হয়েছেন: ${t.name}")
    }

    fun updateTeacherShortName(tid: String, shortName: String) {
        val trimmed = shortName.trim()
        if (trimmed.isBlank()) return
        updateState { st ->
            st.copy(teachers = st.teachers.map { if (it.id == tid) it.copy(shortName = trimmed) else it })
        }
    }

    fun deleteTeacher(tid: String) {
        if (appState.value.assignments.any { it.teacherId == tid }) {
            notify("এই শিক্ষকের নামে এখনো বিষয় বণ্টন আছে। আগে বণ্টন মুছুন।")
            return
        }
        updateState { st ->
            val newCT = st.classTeachers.filterValues { it != tid }
            val newRules = st.teacherRules.toMutableMap().apply { remove(tid) }
            st.copy(teachers = st.teachers.filterNot { it.id == tid }, classTeachers = newCT, teacherRules = newRules)
        }
    }

    fun addNewSubject(cid: String, name: String, shortName: String, optional: Boolean, heavy: Boolean, isLab: Boolean) {
        if (name.isBlank()) { notify("বিষয়ের নাম লিখুন।"); return }
        val sub = SubjectInfo(
            id = uid(),
            name = name.trim(),
            shortName = shortName.trim().ifBlank { name.trim().take(10) },
            optional = optional,
            heavy = heavy,
            isLab = isLab
        )
        updateState { st ->
            st.copy(classes = st.classes.map { if (it.id == cid) it.copy(subjects = it.subjects + sub) else it })
        }
        notify("নতুন বিষয় যুক্ত হয়েছে: ${sub.name}")
    }

    fun updateSubjectField(cid: String, sid: String, shortName: String? = null, heavy: Boolean? = null, isLab: Boolean? = null) {
        updateState { st ->
            st.copy(classes = st.classes.map { cls ->
                if (cls.id != cid) cls
                else cls.copy(subjects = cls.subjects.map { s ->
                    if (s.id != sid) s
                    else s.copy(
                        shortName = shortName?.trim()?.ifBlank { s.shortName } ?: s.shortName,
                        heavy = heavy ?: s.heavy,
                        isLab = isLab ?: s.isLab
                    )
                })
            })
        }
    }

    fun deleteSubject(cid: String, sid: String) {
        if (appState.value.assignments.any { it.classId == cid && it.subjectId == sid }) {
            notify("এই বিষয়টি ইতোমধ্যে বণ্টন করা আছে। আগে বণ্টন মুছুন।")
            return
        }
        updateState { st ->
            st.copy(classes = st.classes.map { cls ->
                if (cls.id != cid) cls else cls.copy(subjects = cls.subjects.filterNot { it.id == sid })
            })
        }
    }
}

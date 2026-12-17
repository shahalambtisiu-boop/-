package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AssignmentInfo
import com.example.model.RoutineAppState
import com.example.ui.RoutineViewModel
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.*
import com.example.util.BengaliUtils.DAYS
import com.example.util.BengaliUtils.DAYS_SHORT
import com.example.util.BengaliUtils.bn

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssignmentScreen(
    state: RoutineAppState,
    viewModel: RoutineViewModel,
    onOpenTeacherReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clsId = state.selectedAssignClass
    val cls = state.getClass(clsId) ?: return
    val periods = state.getActivePeriods()
    val maxP = cls.maxPerDay
    val loadMap = remember(state.assignments, state.combinedBlocks, state.teachers) {
        state.getTeacherLoadMap()
    }
    val ctSet = remember(state.classTeachers) { state.classTeachers.values.filter { it.isNotBlank() }.toSet() }
    val clsAssigns = remember(state.assignments, clsId) { state.assignments.filter { it.classId == clsId } }
    val clsBlocks = remember(state.parallelBlocks, clsId) { state.parallelBlocks.filter { it.classId == clsId } }

    val totalAssignedAll = state.classes.sumOf { state.getClassQuotaInfo(it.id).used }
    val totalNeededAll = state.classes.sumOf { state.getEffectiveClassQuota(it) }
    val quotaInfo = state.getClassQuotaInfo(clsId)
    val remQuota = quotaInfo.quota - quotaInfo.used

    // Form state
    var editAssignId by remember(clsId) { mutableStateOf<String?>(null) }
    var selectedSubjectId by remember(clsId) { mutableStateOf("") }
    var selectedTeacherId by remember(clsId) { mutableStateOf("") }
    var selectedDays by remember(clsId) { mutableIntStateOf(5) }
    var preferMorning by remember(clsId) { mutableStateOf(false) }
    var doublePeriod by remember(clsId) { mutableStateOf(false) }
    var showSpecialSection by remember(clsId) { mutableStateOf(false) }
    var allowedPeriods by remember(clsId, maxP) { mutableStateOf((0 until maxP).toSet()) }
    var fixedSlots by remember(clsId) { mutableStateOf<List<String>>(emptyList()) }
    var pinDay by remember(clsId) { mutableIntStateOf(0) }
    var pinPeriod by remember(clsId) { mutableIntStateOf(0) }

    val assignedSubIds = remember(clsAssigns, editAssignId) {
        clsAssigns.filter { it.id != editAssignId }.map { it.subjectId }.toSet()
    }
    val remainingSubs = remember(cls.subjects, assignedSubIds) {
        cls.subjects.filter { it.id !in assignedSubIds }
    }

    LaunchedEffect(remainingSubs, editAssignId) {
        if (editAssignId == null && remainingSubs.none { it.id == selectedSubjectId }) {
            selectedSubjectId = remainingSubs.firstOrNull()?.id ?: ""
        }
    }

    fun resetForm() {
        editAssignId = null
        selectedSubjectId = remainingSubs.firstOrNull()?.id ?: ""
        selectedTeacherId = ""
        selectedDays = 5
        preferMorning = false
        doublePeriod = false
        showSpecialSection = false
        allowedPeriods = (0 until maxP).toSet()
        fixedSlots = emptyList()
    }

    fun startEdit(a: AssignmentInfo) {
        editAssignId = a.id
        selectedSubjectId = a.subjectId
        selectedTeacherId = a.teacherId
        selectedDays = a.daysPerWeek
        preferMorning = a.preferMorning
        doublePeriod = a.doublePeriod
        allowedPeriods = a.allowedPeriods.ifEmpty { (0 until maxP).toList() }.toSet()
        fixedSlots = a.fixedSlots
        showSpecialSection = (allowedPeriods.size < maxP) || fixedSlots.isNotEmpty()
    }

    // Parallel block state
    var groupAIds by remember(clsId) { mutableStateOf<Set<String>>(emptySet()) }
    var groupBIds by remember(clsId) { mutableStateOf<Set<String>>(emptySet()) }
    val usedInBlocks = remember(clsBlocks) { clsBlocks.flatMap { it.groupA + it.groupB }.toSet() }
    val availableForParallel = remember(clsAssigns, usedInBlocks) { clsAssigns.filter { it.id !in usedInBlocks } }

    // Combined block state
    val usedInCombined = remember(state.combinedBlocks) { state.combinedBlocks.flatMap { it.assignIds }.toSet() }
    val usedInAnyParallel = remember(state.parallelBlocks) { state.parallelBlocks.flatMap { it.groupA + it.groupB }.toSet() }
    val availableForCombined = remember(state.assignments, usedInCombined, usedInAnyParallel) {
        state.assignments.filter { it.id !in usedInCombined && it.id !in usedInAnyParallel }
    }
    var combId1 by remember { mutableStateOf("") }
    var combId2 by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Class Selection & Quota Header Card
        item {
            SectionCard(
                title = "শ্রেণি নির্বাচন ও সাপ্তাহিক পিরিয়ড কোটা",
                trailing = {
                    StatusBadge(text = "মোট: ${bn(totalAssignedAll)} / ${bn(totalNeededAll)}")
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenTeacherReview,
                        modifier = Modifier.testTag("btn_teacher_assign_review")
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = "শিক্ষকভিত্তিক বণ্টন", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("শিক্ষকভিত্তিক বণ্টন দেখুন")
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Horizontal scrollable class pills
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(state.classes, key = { it.id }) { c ->
                        val q = state.getClassQuotaInfo(c.id)
                        val isSelected = c.id == clsId
                        val isFull = q.used == q.quota
                        val isFrozen = state.frozenClasses[c.id] == true
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectAssignClass(c.id) },
                            label = {
                                Text("${if (isFrozen) "🔒 " else ""}${c.name} (${bn(q.used)}/${bn(q.quota)})")
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            border = if (!isSelected && isFull) BorderStroke(1.5.dp, EmeraldPrimary) else null,
                            modifier = Modifier.testTag("cls_pill_${c.id}")
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Class & Class Teacher Dropdowns
                AppDropdownSelector(
                    label = "শ্রেণি নির্বাচন করুন:",
                    selectedLabel = "${cls.name} — [${bn(quotaInfo.used)}/${bn(quotaInfo.quota)}]",
                    options = state.classes.map { c ->
                        val q = state.getClassQuotaInfo(c.id)
                        DropdownOption(c.id, "${c.name} — [${bn(q.used)}/${bn(q.quota)}]")
                    },
                    onSelect = { viewModel.selectAssignClass(it) },
                    testTag = "assign_class_dropdown"
                )

                Spacer(Modifier.height(10.dp))

                val currentCT = state.classTeachers[clsId] ?: ""
                val ctTeacher = state.getTeacher(currentCT)
                AppDropdownSelector(
                    label = "এই শ্রেণির শ্রেণি শিক্ষক (প্রতিদিন ১ম ঘণ্টা):",
                    selectedLabel = ctTeacher?.let { "${it.name} (${it.desig})" } ?: "-- শ্রেণি শিক্ষক নির্বাচন করুন --",
                    options = listOf(DropdownOption("", "-- শ্রেণি শিক্ষক নির্বাচন করুন --")) +
                        state.teachers.mapIndexed { i, t ->
                            val otherCls = state.classTeachers.entries.find { it.value == t.id && it.key != clsId }
                            val note = otherCls?.let { " [ইতোমধ্যে: ${state.getClass(it.key)?.name}]" } ?: ""
                            DropdownOption(t.id, "${bn(i + 1)}. ${t.name} (${t.desig})$note")
                        },
                    onSelect = { viewModel.saveClassTeacher(it) },
                    testTag = "class_teacher_dropdown"
                )

                Spacer(Modifier.height(6.dp))
                if (currentCT.isBlank()) {
                    Text(
                        text = "১ম ঘণ্টা (${periods.firstOrNull()?.time ?: ""}) নেওয়ার জন্য শ্রেণি শিক্ষক নির্ধারণ করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarn
                    )
                } else {
                    val ctDays = clsAssigns.filter { it.teacherId == currentCT }.sumOf { it.daysPerWeek }
                    val dupCls = state.classTeachers.entries.find { it.value == currentCT && it.key != clsId }
                    Text(
                        text = if (ctDays < 5) {
                            "এই শ্রেণিতে শ্রেণি শিক্ষকের বণ্টন: ${bn(ctDays)} / ৫ দিন (আরও ${bn(5 - ctDays)} দিন বণ্টন করুন)"
                        } else {
                            "✓ এই শ্রেণিতে শ্রেণি শিক্ষকের ১ম ঘণ্টার ৫ দিন পূর্ণ (${bn(ctDays)} দিন)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ctDays < 5) AmberWarn else EmeraldPrimary
                    )
                    if (dupCls != null) {
                        Text(
                            text = "সতর্কতা: ইনি ইতোমধ্যে \"${state.getClass(dupCls.key)?.name}\"-এর শ্রেণি শিক্ষক!",
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonDanger
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Quota progress bar
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${cls.name} — কোটা: ${bn(quotaInfo.used)} / ${bn(quotaInfo.quota)}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            val (qTxt, qBg, qFg) = when {
                                remQuota > 0 -> Triple("অবশিষ্ট: ${bn(remQuota)} পিরিয়ড", AmberLight, AmberWarn)
                                remQuota == 0 -> Triple("✓ কোটা সম্পূর্ণ", EmeraldLight, EmeraldDark)
                                else -> Triple("অতিরিক্ত: ${bn(-remQuota)} বেশি!", CrimsonLight, CrimsonDanger)
                            }
                            StatusBadge(text = qTxt, containerColor = qBg, contentColor = qFg)
                        }
                        Spacer(Modifier.height(8.dp))
                        val progress = (quotaInfo.used.toFloat() / maxOf(1, quotaInfo.quota)).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(10.dp),
                            color = when {
                                remQuota < 0 -> CrimsonDanger
                                remQuota == 0 -> EmeraldPrimary
                                else -> RoyalAccent
                            }
                        )
                    }
                }
            }
        }

        // 2. Assignment Form Card
        item {
            SectionCard(
                title = if (editAssignId != null) "বণ্টন পরিবর্তন / সম্পাদনা" else "নতুন বিষয় ও শিক্ষক বণ্টন"
            ) {
                val curSub = remainingSubs.find { it.id == selectedSubjectId } ?: cls.subjects.find { it.id == selectedSubjectId }
                AppDropdownSelector(
                    label = "বিষয় (শুধু অবশিষ্ট বিষয়):",
                    selectedLabel = curSub?.let { "${it.name}${if (it.optional) " [ঐচ্ছিক]" else ""}${if (it.heavy) " ★" else ""}" }
                        ?: "-- সব বিষয় বণ্টন সম্পন্ন --",
                    options = remainingSubs.map { s ->
                        DropdownOption(s.id, "${s.name}${if (s.optional) " [ঐচ্ছিক]" else ""}${if (s.heavy) " ★" else ""}")
                    },
                    onSelect = { selectedSubjectId = it },
                    enabled = remainingSubs.isNotEmpty(),
                    testTag = "assign_subject_dropdown"
                )

                Spacer(Modifier.height(10.dp))

                val curTeacher = state.getTeacher(selectedTeacherId)
                AppDropdownSelector(
                    label = "শিক্ষক (বর্তমান লোডসহ):",
                    selectedLabel = curTeacher?.let { "${it.name} (${it.desig})" } ?: "-- শিক্ষক নির্বাচন --",
                    options = state.teachers.mapIndexed { i, t ->
                        val ld = loadMap[t.id] ?: 0
                        val tag = if (t.id in ctSet) "শ্রেণি শিক্ষক: ${bn(ld)}" else "সাধারণ: ${bn(ld)}"
                        DropdownOption(t.id, "${bn(i + 1)}. ${t.name} (${t.desig}) — [$tag]")
                    },
                    onSelect = { selectedTeacherId = it },
                    testTag = "assign_teacher_dropdown"
                )

                Spacer(Modifier.height(10.dp))

                Text("সাপ্তাহিক কয়দিন (সর্বোচ্চ ৫):", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (5 downTo 1).forEach { d ->
                        FilterChip(
                            selected = selectedDays == d,
                            onClick = { selectedDays = d },
                            label = { Text("${bn(d)} দিন") },
                            modifier = Modifier.testTag("days_chip_$d")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = preferMorning,
                        onClick = { preferMorning = !preferMorning },
                        leadingIcon = if (preferMorning) { { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) } } else null,
                        label = { Text("টিফিনের আগে অগ্রাধিকার") }
                    )
                    FilterChip(
                        selected = doublePeriod,
                        onClick = { doublePeriod = !doublePeriod },
                        leadingIcon = if (doublePeriod) { { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) } } else null,
                        label = { Text("যুগ্ম ঘণ্টা (২ ঘণ্টা টানা ১ বার)") }
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Expandable special period / pin slots
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showSpecialSection = !showSpecialSection },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "বিশেষ ঘণ্টা / বাধ্যতামূলক দিন-ঘণ্টা সেটিংস",
                                style = MaterialTheme.typography.titleSmall,
                                color = RoyalAccent,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showSpecialSection) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = "বিস্তারিত",
                                tint = RoyalAccent
                            )
                        }
                        AnimatedVisibility(visible = showSpecialSection) {
                            Column(modifier = Modifier.padding(top = 8.dp)) {
                                Text("কোন কোন ঘণ্টায় বসতে পারবে:", style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    periods.take(maxP).forEach { p ->
                                        val isChecked = p.idx in allowedPeriods
                                        FilterChip(
                                            selected = isChecked,
                                            onClick = {
                                                allowedPeriods = if (isChecked) allowedPeriods - p.idx else allowedPeriods + p.idx
                                            },
                                            label = { Text("${p.short} (${p.time})") }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("বাধ্যতামূলক নির্দিষ্ট দিন ও ঘণ্টা লক (ঐচ্ছিক):", style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppDropdownSelector(
                                        label = "",
                                        selectedLabel = DAYS[pinDay],
                                        options = DAYS.mapIndexed { i, d -> DropdownOption(i, d) },
                                        onSelect = { pinDay = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AppDropdownSelector(
                                        label = "",
                                        selectedLabel = periods.getOrNull(pinPeriod)?.short ?: "",
                                        options = periods.take(maxP).map { DropdownOption(it.idx, "${it.label} (${it.time})") },
                                        onSelect = { pinPeriod = it },
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val k = "$pinDay-$pinPeriod"
                                            if (k !in fixedSlots) fixedSlots = fixedSlots + k
                                        }
                                    ) {
                                        Text("+ লক")
                                    }
                                }
                                if (fixedSlots.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        fixedSlots.forEach { k ->
                                            val parts = k.split("-")
                                            val dIdx = parts[0].toIntOrNull() ?: 0
                                            val pIdx = parts[1].toIntOrNull() ?: 0
                                            InputChip(
                                                selected = true,
                                                onClick = { fixedSlots = fixedSlots - k },
                                                label = { Text("${DAYS_SHORT[dIdx]}-${periods.getOrNull(pIdx)?.short ?: ""}") },
                                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "সরান", modifier = Modifier.size(14.dp)) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val ok = viewModel.saveAssignment(
                                editId = editAssignId,
                                subjectId = selectedSubjectId,
                                teacherId = selectedTeacherId,
                                daysPerWeek = selectedDays,
                                preferMorning = preferMorning,
                                doublePeriod = doublePeriod,
                                allowedPeriods = allowedPeriods.sorted(),
                                fixedSlots = fixedSlots
                            )
                            if (ok) resetForm()
                        },
                        modifier = Modifier.testTag("btn_save_assignment")
                    ) {
                        Icon(if (editAssignId != null) Icons.Filled.Check else Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (editAssignId != null) "পরিবর্তন সেভ করুন" else "বণ্টন যুক্ত করুন")
                    }
                    if (editAssignId != null) {
                        OutlinedButton(onClick = { resetForm() }) {
                            Text("বাতিল")
                        }
                    }
                }
            }
        }

        // 3. Assigned Subjects List
        item {
            SectionCard(title = "এই শ্রেণির বণ্টনকৃত বিষয়সমূহ (${bn(clsAssigns.size)}টি)") {
                if (clsAssigns.isEmpty()) {
                    Text(
                        text = "এই শ্রেণিতে এখনো কোনো বিষয় বণ্টন করা হয়নি।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        clsAssigns.forEachIndexed { idx, a ->
                            val sub = state.getSubject(clsId, a.subjectId)
                            val tea = state.getTeacher(a.teacherId)
                            val blkIdx = clsBlocks.indexOfFirst { a.id in it.groupA || a.id in it.groupB }
                            val cmbIdx = state.combinedBlocks.indexOfFirst { a.id in it.assignIds }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${bn(idx + 1)}. ${sub?.name ?: "অজানা"}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${tea?.name ?: "অজানা"} (${tea?.desig ?: ""})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusBadge(text = "${bn(a.daysPerWeek)} দিন")
                                    }

                                    Spacer(Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (sub?.optional == true) StatusBadge(text = "ঐচ্ছিক")
                                        if (blkIdx != -1) {
                                            val side = if (a.id in clsBlocks[blkIdx].groupA) "ক" else "খ"
                                            StatusBadge("প্যারালাল-${bn(blkIdx + 1)} ($side)", RoyalLight, RoyalAccent)
                                        }
                                        if (cmbIdx != -1) StatusBadge("যৌথ-${bn(cmbIdx + 1)}", PurpleLight, PurpleSuggest)
                                        if (a.doublePeriod) StatusBadge("যুগ্ম ঘণ্টা", AmberLight, AmberWarn)
                                        if (a.preferMorning) StatusBadge("সকাল অগ্রাধিকার")
                                        if (a.allowedPeriods.isNotEmpty() && a.allowedPeriods.size < maxP) {
                                            StatusBadge("ঘণ্টা: ${a.allowedPeriods.mapNotNull { periods.getOrNull(it)?.short }.joinToString(",")}", AmberLight, AmberWarn)
                                        }
                                        if (a.fixedSlots.isNotEmpty()) {
                                            val txt = a.fixedSlots.joinToString(",") { k ->
                                                val p = k.split("-")
                                                "${DAYS_SHORT.getOrElse(p[0].toIntOrNull() ?: 0) { "" }}-${periods.getOrNull(p[1].toIntOrNull() ?: 0)?.short ?: ""}"
                                            }
                                            StatusBadge("লক: $txt", CrimsonLight, CrimsonDanger)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { startEdit(a) }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "সম্পাদনা", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("সম্পাদনা")
                                        }
                                        TextButton(
                                            onClick = { viewModel.deleteAssignment(a.id) },
                                            colors = ButtonDefaults.textButtonColors(contentColor = CrimsonDanger)
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "মুছুন", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("মুছুন")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Group Parallel Card
        item {
            val sumA = groupAIds.sumOf { id -> availableForParallel.find { it.id == id }?.daysPerWeek ?: 0 }
            val sumB = groupBIds.sumOf { id -> availableForParallel.find { it.id == id }?.daysPerWeek ?: 0 }

            SectionCard(
                title = "🔗 গ্রুপ প্যারালাল (একই শ্রেণির ২ শাখা একই ঘণ্টায়)",
                containerColor = RoyalLight.copy(alpha = 0.45f),
                trailing = {
                    StatusBadge(
                        text = "ক: ${bn(sumA)} | খ: ${bn(sumB)}",
                        containerColor = if (sumA > 0 && sumA == sumB) EmeraldLight else AmberLight,
                        contentColor = if (sumA > 0 && sumA == sumB) EmeraldDark else AmberWarn
                    )
                }
            ) {
                Text(
                    text = "একই শ্রেণির দুটি শাখার বিষয় একসাথে চালাতে দুপাশে টিক দিয়ে সমান দিন মিলিয়ে প্যারালাল গ্রুপ তৈরি করুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                if (availableForParallel.isEmpty()) {
                    Text("প্যারালাল করার মতো অবশিষ্ট বণ্টন নেই।", style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("গ্রুপ-ক:", style = MaterialTheme.typography.labelLarge, color = EmeraldDark)
                            availableForParallel.forEach { a ->
                                val s = state.getSubject(clsId, a.subjectId)
                                val t = state.getTeacher(a.teacherId)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            if (a.id in groupAIds) groupAIds = groupAIds - a.id
                                            else { groupAIds = groupAIds + a.id; groupBIds = groupBIds - a.id }
                                        }
                                ) {
                                    Checkbox(checked = a.id in groupAIds, onCheckedChange = null)
                                    Text("${s?.shortName ?: s?.name} (${t?.shortName}) [${bn(a.daysPerWeek)}]", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("গ্রুপ-খ:", style = MaterialTheme.typography.labelLarge, color = RoyalAccent)
                            availableForParallel.forEach { a ->
                                val s = state.getSubject(clsId, a.subjectId)
                                val t = state.getTeacher(a.teacherId)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            if (a.id in groupBIds) groupBIds = groupBIds - a.id
                                            else { groupBIds = groupBIds + a.id; groupAIds = groupAIds - a.id }
                                        }
                                ) {
                                    Checkbox(checked = a.id in groupBIds, onCheckedChange = null)
                                    Text("${s?.shortName ?: s?.name} (${t?.shortName}) [${bn(a.daysPerWeek)}]", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.createParallelBlock(groupAIds.toList(), groupBIds.toList())
                            groupAIds = emptySet()
                            groupBIds = emptySet()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalAccent)
                    ) {
                        Text("প্যারালাল গ্রুপ তৈরি করুন")
                    }
                }

                if (clsBlocks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        clsBlocks.forEachIndexed { idx, b ->
                            val nA = b.groupA.mapNotNull { id -> clsAssigns.find { it.id == id } }.joinToString("+") {
                                "${state.getSubject(clsId, it.subjectId)?.shortName}(${bn(it.daysPerWeek)})"
                            }
                            val nB = b.groupB.mapNotNull { id -> clsAssigns.find { it.id == id } }.joinToString("+") {
                                "${state.getSubject(clsId, it.subjectId)?.shortName}(${bn(it.daysPerWeek)})"
                            }
                            InputChip(
                                selected = true,
                                onClick = { viewModel.removeParallelBlock(b.id) },
                                label = { Text("প্যারালাল-${bn(idx + 1)}: [$nA] ↔ [$nB]") },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "মুছুন", modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }
        }

        // 5. Combined / Joint Class Card
        item {
            SectionCard(
                title = "🤝 যৌথ ক্লাস (একই শিক্ষক, ২টি ভিন্ন শ্রেণি একসাথে)",
                containerColor = PurpleLight.copy(alpha = 0.55f)
            ) {
                Text(
                    text = "ছাত্র কম থাকলে একই শিক্ষকের একই দিনসংখ্যার দুটি ভিন্ন শ্রেণির বণ্টনকে একসাথে লিংক করুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                val combOpts = listOf(DropdownOption("", "-- নির্বাচন করুন --")) +
                    availableForCombined.map { a ->
                        val c = state.getClass(a.classId)
                        val s = state.getSubject(a.classId, a.subjectId)
                        val t = state.getTeacher(a.teacherId)
                        DropdownOption(a.id, "${c?.shortName} | ${s?.shortName ?: s?.name} — ${t?.shortName} (${bn(a.daysPerWeek)} দিন)")
                    }

                AppDropdownSelector(
                    label = "বণ্টন-১:",
                    selectedLabel = combOpts.find { it.value == combId1 }?.label ?: "-- নির্বাচন করুন --",
                    options = combOpts,
                    onSelect = { combId1 = it }
                )
                Spacer(Modifier.height(8.dp))
                AppDropdownSelector(
                    label = "বণ্টন-২ (একই শিক্ষক হতে হবে):",
                    selectedLabel = combOpts.find { it.value == combId2 }?.label ?: "-- নির্বাচন করুন --",
                    options = combOpts,
                    onSelect = { combId2 = it }
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.createCombinedBlock(combId1, combId2)
                        combId1 = ""
                        combId2 = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PurpleSuggest)
                ) {
                    Text("যৌথ ক্লাস যুক্ত করুন")
                }

                if (state.combinedBlocks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.combinedBlocks.forEachIndexed { idx, cb ->
                            val txt = cb.assignIds.mapNotNull { id -> state.assignments.find { it.id == id } }
                                .joinToString(" + ") { a ->
                                    "${state.getClass(a.classId)?.shortName} (${state.getSubject(a.classId, a.subjectId)?.shortName})"
                                }
                            InputChip(
                                selected = true,
                                onClick = { viewModel.removeCombinedBlock(cb.id) },
                                label = { Text("যৌথ-${bn(idx + 1)}: $txt") },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "মুছুন", modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

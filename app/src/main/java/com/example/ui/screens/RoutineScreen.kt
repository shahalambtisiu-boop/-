package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ClassInfo
import com.example.model.RoutineAppState
import com.example.model.RoutineDraft
import com.example.model.TeacherInfo
import com.example.solver.PreCheckResult
import com.example.solver.RoutineSolverEngine
import com.example.solver.SwapSafety
import com.example.ui.RoutineViewModel
import com.example.ui.SwapCellCoord
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.*
import com.example.util.BengaliUtils.DAYS
import com.example.util.BengaliUtils.DAYS_SHORT
import com.example.util.BengaliUtils.bn

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineScreen(
    state: RoutineAppState,
    drafts: List<RoutineDraft>,
    preCheckResult: PreCheckResult?,
    isGenerating: Boolean,
    swapMode: Boolean,
    swapFirstCell: SwapCellCoord?,
    viewModel: RoutineViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var viewMode by remember { mutableStateOf("class") } // class, teacher, master, proxy
    var filterValue by remember { mutableStateOf("ALL") }
    var showFreeFinder by remember { mutableStateOf(false) }
    var freeDay by remember { mutableIntStateOf(0) }
    var freePeriod by remember { mutableIntStateOf(0) }

    var showDraftDialog by remember { mutableStateOf(false) }
    var draftNameInput by remember { mutableStateOf("") }
    var clashConfirmTarget by remember { mutableStateOf<SwapCellCoord?>(null) }

    val liveStatus = remember(state.routine, state.settings.activeProfile) {
        RoutineSolverEngine.getCurrentLiveStatus(state)
    }

    // Update valid filter when mode changes
    LaunchedEffect(viewMode, state.rules.masterLayoutMode) {
        filterValue = when (viewMode) {
            "master" -> if (state.rules.masterLayoutMode == "transposed") "FULL_WEEK" else "ALL"
            "proxy" -> "PROXY_WEEK"
            else -> "ALL"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Today Banner
        if (liveStatus != null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF065F46), Color(0xFF0F766E))))
                        .padding(12.dp)
                ) {
                    if (liveStatus.isHoliday) {
                        Text(
                            text = "📅 আজ ${liveStatus.holidayName} — সাপ্তাহিক ছুটি। আগামী রবিবার থেকে নিয়মিত ক্লাস চলবে।",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else if (liveStatus.currentPeriod == null) {
                        Text(
                            text = "📅 আজ ${liveStatus.dayName} | বর্তমানে ক্লাস সময়সূচির বাইরে (${liveStatus.profileName})",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Column {
                            Text(
                                text = "🟢 আজ ${liveStatus.dayName} — এখন ${liveStatus.currentPeriod.label} (${liveStatus.currentPeriod.time}) চলছে",
                                color = Color(0xFFFDE047),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            val freeTxt = liveStatus.freeTeachers.take(12).joinToString(", ") +
                                if (liveStatus.freeTeachers.size > 12) "..." else ""
                            Text(
                                text = "ফ্রি শিক্ষক (${bn(liveStatus.freeTeachers.size)} জন): $freeTxt",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // 2. Controls & Action Bar
        item {
            SectionCard(title = "প্রাক-যাচাই, অটো-রুটিন ও প্রিন্ট") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.runPreCheck() },
                        modifier = Modifier.testTag("btn_precheck")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("প্রাক-যাচাই")
                    }
                    Button(
                        onClick = { viewModel.generateAutoRoutine("different") },
                        enabled = !isGenerating,
                        modifier = Modifier.testTag("btn_generate_diff")
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isGenerating) "তৈরি হচ্ছে..." else "অটো রুটিন (ভিন্ন ঘণ্টায়)")
                    }
                    Button(
                        onClick = { viewModel.generateAutoRoutine("same") },
                        enabled = !isGenerating,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalAccent),
                        modifier = Modifier.testTag("btn_generate_same")
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("অটো রুটিন (একই ঘণ্টায়)")
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.routine == null) {
                                viewModel.notify("আগে একটি রুটিন তৈরি করুন।")
                            } else {
                                val m = if (state.routine.mode == "same") "একই ঘণ্টা" else "ভিন্ন ঘণ্টা"
                                draftNameInput = "$m খসড়া-${bn(drafts.size + 1)}"
                                showDraftDialog = true
                            }
                        },
                        modifier = Modifier.testTag("btn_save_draft")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("খসড়া সেভ")
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.routine == null) {
                                viewModel.notify("আগে রুটিন তৈরি করুন।")
                            } else {
                                val csv = RoutineExporter.exportRoutineToCsv(state)
                                RoutineExporter.shareCacheFile(
                                    context,
                                    "madrasa_routine.csv",
                                    "text/csv",
                                    csv.toByteArray(Charsets.UTF_8)
                                )
                            }
                        },
                        modifier = Modifier.testTag("btn_export_csv")
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Excel (CSV)")
                    }
                    Button(
                        onClick = {
                            if (state.routine == null) {
                                viewModel.notify("প্রিন্ট করার আগে রুটিন তৈরি করুন।")
                            } else if (activity != null) {
                                RoutineExporter.printViaAndroidPrintManager(activity, state, viewMode, filterValue)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarn),
                        modifier = Modifier.testTag("btn_print_pdf")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("প্রিন্ট / PDF")
                    }
                }

                // Saved Drafts bar
                if (drafts.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("সংরক্ষিত খসড়া (লোড করতে ট্যাপ করুন):", style = MaterialTheme.typography.labelMedium, color = MutedSlate)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        drafts.forEach { d ->
                            InputChip(
                                selected = false,
                                onClick = { viewModel.loadDraft(d) },
                                label = { Text("📂 ${d.name} (${bn(d.routine.scorecard.placePct)}%)") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { viewModel.deleteDraft(d.id) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "খসড়া মুছুন", modifier = Modifier.size(14.dp))
                                    }
                                }
                            )
                        }
                    }
                }

                // Precheck result
                if (preCheckResult != null) {
                    Spacer(Modifier.height(10.dp))
                    if (preCheckResult.isReady) {
                        AlertBanner(
                            text = "✓ প্রাক-যাচাই সফল! মোট ${bn(preCheckResult.totalUsed)}/${bn(preCheckResult.totalQuota)} পিরিয়ড ও শ্রেণি শিক্ষক ঠিক আছে।",
                            type = AlertType.SUCCESS
                        )
                    } else {
                        AlertBanner(
                            text = "🔍 প্রাক-যাচাই (${bn(preCheckResult.totalUsed)}/${bn(preCheckResult.totalQuota)} পিরিয়ড):\n• " +
                                preCheckResult.issues.joinToString("\n• "),
                            type = AlertType.WARN
                        )
                    }
                }

                // View mode & filter
                Spacer(Modifier.height(12.dp))
                val viewOpts = listOf(
                    DropdownOption("class", "শ্রেণিভিত্তিক রুটিন"),
                    DropdownOption("teacher", "শিক্ষকভিত্তিক রুটিন"),
                    DropdownOption("master", "সমন্বিত মাস্টার রুটিন (পুরো সপ্তাহ ১ পেইজে)"),
                    DropdownOption("proxy", "ফ্রি শিক্ষক / প্রক্সি মাস্টার চার্ট")
                )
                AppDropdownSelector(
                    label = "দেখার ধরন:",
                    selectedLabel = viewOpts.find { it.value == viewMode }?.label ?: "",
                    options = viewOpts,
                    onSelect = { viewMode = it },
                    testTag = "routine_view_mode_dropdown"
                )

                Spacer(Modifier.height(8.dp))

                val filterOpts: List<DropdownOption<String>> = when (viewMode) {
                    "class" -> listOf(DropdownOption("ALL", "সকল শ্রেণি (${bn(state.classes.size)}টি)")) +
                        state.classes.map { DropdownOption(it.id, it.name) }
                    "teacher" -> listOf(
                        DropdownOption("ALL", "সকল শিক্ষক (যাদের ক্লাস আছে)"),
                        DropdownOption("ALL_INC_EMPTY", "সকল শিক্ষক (${bn(state.teachers.size)} জন)")
                    ) + state.teachers.mapIndexed { i, t -> DropdownOption(t.id, "${bn(i + 1)}. ${t.name} (${t.desig})") }
                    "master" -> if (state.rules.masterLayoutMode == "transposed") {
                        listOf(DropdownOption("FULL_WEEK", "পুরো সপ্তাহ (রবি–বৃহঃ) ১ পেইজে"))
                    } else {
                        listOf(DropdownOption("ALL", "সপ্তাহের সকল দিন")) +
                            DAYS.mapIndexed { i, d -> DropdownOption(i.toString(), d) }
                    }
                    else -> listOf(DropdownOption("PROXY_WEEK", "সপ্তাহের সকল ফ্রি শিক্ষক"))
                }
                AppDropdownSelector(
                    label = "বাছাই করুন:",
                    selectedLabel = filterOpts.find { it.value == filterValue }?.label ?: filterOpts.first().label,
                    options = filterOpts,
                    onSelect = { filterValue = it },
                    enabled = viewMode == "class" || viewMode == "teacher" || (viewMode == "master" && state.rules.masterLayoutMode != "transposed"),
                    testTag = "routine_filter_dropdown"
                )

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            viewModel.toggleSwapMode()
                            if (!swapMode) viewMode = "class"
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (swapMode) AmberWarn else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (swapMode) Color.White else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.testTag("btn_toggle_swap")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (swapMode) "হাতে অদলবদল: চালু" else "হাতে অদলবদল: বন্ধ")
                    }
                }

                AnimatedVisibility(visible = swapMode) {
                    Text(
                        text = "হাতে অদলবদল চালু: একটি ঘরে (১ম ঘণ্টা ছাড়া) ট্যাপ করলে সম্ভাব্য ঘরগুলোতে রঙ দেখাবে — সবুজ = নিরাপদ, হলুদ = সতর্কতা, লাল = সংঘর্ষ।",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalAccent,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                // Quick Free Teachers Finder
                Spacer(Modifier.height(10.dp))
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
                                .clickable { showFreeFinder = !showFreeFinder },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🔎 তাৎক্ষণিক ফ্রি শিক্ষক খুঁজুন (নির্দিষ্ট দিন ও ঘণ্টা)",
                                style = MaterialTheme.typography.titleSmall,
                                color = RoyalAccent
                            )
                            Icon(
                                imageVector = if (showFreeFinder) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = "খুলুন",
                                tint = RoyalAccent
                            )
                        }
                        AnimatedVisibility(visible = showFreeFinder) {
                            Column(modifier = Modifier.padding(top = 8.dp)) {
                                val periods = state.getActivePeriods()
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AppDropdownSelector(
                                        label = "",
                                        selectedLabel = DAYS[freeDay],
                                        options = DAYS.mapIndexed { i, d -> DropdownOption(i, d) },
                                        onSelect = { freeDay = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AppDropdownSelector(
                                        label = "",
                                        selectedLabel = periods.getOrNull(freePeriod)?.label ?: "",
                                        options = periods.map { DropdownOption(it.idx, "${it.label} (${it.time})") },
                                        onSelect = { freePeriod = it },
                                        modifier = Modifier.weight(1.3f)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                if (state.routine == null) {
                                    Text("আগে রুটিন তৈরি করুন।", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                                } else {
                                    val freeList = RoutineSolverEngine.getFreeTeachersForSlot(state, freeDay, freePeriod)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        freeList.forEach { ft ->
                                            val (bg, fg) = when {
                                                ft.isBlocked -> CrimsonLight to CrimsonDanger
                                                ft.causesThreeConsecutive -> AmberLight to AmberWarn
                                                else -> EmeraldLight to EmeraldDark
                                            }
                                            val suffix = when {
                                                ft.isBlocked -> " (বন্ধ)"
                                                ft.causesThreeConsecutive -> " (টানা ৩)"
                                                else -> ""
                                            }
                                            StatusBadge("${ft.teacher.name}$suffix", bg, fg)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Scorecard & Report
        if (state.routine == null) {
            item {
                AlertBanner(
                    text = "এখনো কোনো রুটিন তৈরি করা হয়নি। প্রাক-যাচাই করে ⚡ অটো রুটিন (ভিন্ন ঘণ্টায়) অথবা ⚡ অটো রুটিন (একই ঘণ্টায়) বাটনে চাপ দিন।",
                    type = AlertType.INFO
                )
            }
        } else {
            val routine = state.routine
            val sc = routine.scorecard
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatMetricCard("${bn(sc.placePct)}%", "ক্লাস বসার সফলতা", Modifier.weight(1f))
                        StatMetricCard("${bn(sc.p2Pct)}%", "২য় ঘণ্টা খালি রক্ষা", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatMetricCard("${bn(sc.p8Pct)}%", "৮ম ঘণ্টা খালি রক্ষা", Modifier.weight(1f))
                        StatMetricCard("${bn(sc.avgGap)} ঘণ্টা", "গড় ফাঁকা গ্যাপ", Modifier.weight(1f))
                    }
                    val modeTxt = if (routine.mode == "same") "একই ঘণ্টায় মোড" else "ভিন্ন ঘণ্টায় মোড"
                    AlertBanner("✓ $modeTxt | তৈরি: ${routine.generatedAt}", AlertType.SUCCESS)
                    if (routine.report.unplaced.isNotEmpty()) {
                        AlertBanner(
                            "বসানো যায়নি (${bn(routine.report.unplaced.size)}টি):\n• " + routine.report.unplaced.joinToString("\n• "),
                            AlertType.DANGER
                        )
                    }
                    if (routine.report.warnings.isNotEmpty()) {
                        AlertBanner(
                            "সতর্কতা:\n• " + routine.report.warnings.joinToString("\n• "),
                            AlertType.WARN
                        )
                    }
                    if (routine.suggestions.isNotEmpty()) {
                        AlertBanner(
                            "💡 স্মার্ট সাজেশন:\n• " + routine.suggestions.joinToString("\n• "),
                            AlertType.SUGGEST
                        )
                    }
                }
            }

            // 4. Routine Output Tables
            when (viewMode) {
                "class" -> {
                    val targets = if (filterValue == "ALL") state.classes else state.classes.filter { it.id == filterValue }
                    items(targets, key = { it.id }) { cls ->
                        ClassRoutineCard(
                            state = state,
                            cls = cls,
                            swapMode = swapMode,
                            swapFirstCell = swapFirstCell,
                            onToggleFreeze = { viewModel.toggleFreezeClass(cls.id) },
                            onSwapClick = { d, p ->
                                viewModel.handleSwapCellClick(cls.id, d, p) { second ->
                                    clashConfirmTarget = second
                                }
                            },
                            onCopyText = {
                                val txt = RoutineExporter.formatRoutineAsText(state, "class", cls.id)
                                RoutineExporter.copyAndShareText(context, txt, "${cls.name} রুটিন")
                            },
                            onSharePng = {
                                RoutineExporter.shareRoutinePng(context, state, "class", cls.id)
                            }
                        )
                    }
                }
                "teacher" -> {
                    val lm = state.getTeacherLoadMap()
                    val targets = when (filterValue) {
                        "ALL" -> state.teachers.filter { (lm[it.id] ?: 0) > 0 }.ifEmpty { state.teachers }
                        "ALL_INC_EMPTY" -> state.teachers
                        else -> state.teachers.filter { it.id == filterValue }
                    }
                    items(targets, key = { it.id }) { teacher ->
                        TeacherRoutineCard(
                            state = state,
                            teacher = teacher,
                            onCopyText = {
                                val txt = RoutineExporter.formatRoutineAsText(state, "teacher", teacher.id)
                                RoutineExporter.copyAndShareText(context, txt, "${teacher.name} রুটিন")
                            },
                            onSharePng = {
                                RoutineExporter.shareRoutinePng(context, state, "teacher", teacher.id)
                            }
                        )
                    }
                }
                "master" -> {
                    if (state.rules.masterLayoutMode == "transposed") {
                        item { MasterFullWeekCard(state = state) }
                    } else {
                        val tDays = if (filterValue == "ALL") (0..4).toList() else listOf(filterValue.toIntOrNull() ?: 0)
                        items(tDays) { d ->
                            MasterDayCard(state = state, dayIdx = d)
                        }
                    }
                }
                "proxy" -> {
                    item { ProxyMasterChartCard(state = state) }
                }
            }
        }
    }

    // Save Draft Dialog
    if (showDraftDialog) {
        AlertDialog(
            onDismissRequest = { showDraftDialog = false },
            title = { Text("খসড়া সেভ করুন") },
            text = {
                OutlinedTextField(
                    value = draftNameInput,
                    onValueChange = { draftNameInput = it },
                    label = { Text("খসড়ার নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCurrentDraft(draftNameInput)
                    showDraftDialog = false
                }) { Text("সেভ করুন") }
            },
            dismissButton = {
                TextButton(onClick = { showDraftDialog = false }) { Text("বাতিল") }
            }
        )
    }

    // Swap Clash Confirmation Dialog
    val pendingSecond = clashConfirmTarget
    val firstCell = swapFirstCell
    if (pendingSecond != null && firstCell != null) {
        AlertDialog(
            onDismissRequest = {
                clashConfirmTarget = null
                viewModel.clearSwapSelection()
            },
            title = { Text("সংঘর্ষ সতর্কতা!") },
            text = { Text("এটি অদলবদল করলে শিক্ষকের সময় সংঘর্ষ বা বন্ধ স্লটে ক্লাস পড়বে। তবুও কি অদলবদল করবেন?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.commitSwap(firstCell, pendingSecond)
                        clashConfirmTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) { Text("হ্যাঁ, অদলবদল করুন") }
            },
            dismissButton = {
                TextButton(onClick = {
                    clashConfirmTarget = null
                    viewModel.clearSwapSelection()
                }) { Text("না") }
            }
        )
    }
}

@Composable
private fun ClassRoutineCard(
    state: RoutineAppState,
    cls: ClassInfo,
    swapMode: Boolean,
    swapFirstCell: SwapCellCoord?,
    onToggleFreeze: () -> Unit,
    onSwapClick: (Int, Int) -> Unit,
    onCopyText: () -> Unit,
    onSharePng: () -> Unit
) {
    val routine = state.routine ?: return
    val cGrid = routine.grid[cls.id]
    val ct = state.classTeachers[cls.id]?.let { state.getTeacher(it) }
    val periods = state.getActivePeriods()
    val br = state.getActiveProfile().breakAfter
    val useShort = state.rules.useShortNamesInClass
    val isFrozen = state.frozenClasses[cls.id] == true
    val maxP = (0 until 5).maxOf { state.getClassDayMax(cls, it) }

    SectionCard(
        title = "শ্রেণি: ${cls.name}",
        trailing = {
            if (ct != null) StatusBadge("শ্রেণি শিক্ষক: ${ct.shortName}", RoyalLight, RoyalAccent)
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = onToggleFreeze) {
                Icon(if (isFrozen) Icons.Filled.Lock else Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isFrozen) "লক করা" else "ফ্রিজ/লক")
            }
            OutlinedButton(onClick = onCopyText) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("টেক্সট")
            }
            OutlinedButton(onClick = onSharePng) {
                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("PNG")
            }
        }

        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            // Header
            Row {
                TableHeaderCell("দিন / ঘণ্টা", 78)
                for (p in 0 until maxP) {
                    TableHeaderCell("${periods[p].short}\n${periods[p].time}", 98)
                    if (p == br && maxP > br + 1) {
                        TableHeaderCell("বিরতি", 42, BreakYellowBg, BreakYellowText)
                    }
                }
            }
            // Day rows
            for (d in 0 until 5) {
                val dMax = state.getClassDayMax(cls, d)
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    TableDayCell(DAYS[d], 78)
                    for (p in 0 until maxP) {
                        if (p >= dMax) {
                            TableTextCell("ছুটি", 98, OffCellBg, MutedSlate)
                        } else {
                            val cell = cGrid?.getOrNull(d)?.getOrNull(p)
                            val isSwappable = swapMode && p > 0
                            val isSelected = swapFirstCell != null && swapFirstCell.classId == cls.id && swapFirstCell.day == d && swapFirstCell.period == p
                            val cellBg = when {
                                isSelected -> SwapSelectedBg
                                isSwappable && swapFirstCell != null && swapFirstCell.classId == cls.id -> {
                                    when (RoutineSolverEngine.evaluateSwapSafety(state, cls.id, swapFirstCell.day, swapFirstCell.period, d, p)) {
                                        SwapSafety.SAFE -> SwapSafeBg
                                        SwapSafety.WARN -> SwapWarnBg
                                        SwapSafety.CLASH -> SwapClashBg
                                    }
                                }
                                else -> Color.White
                            }
                            RoutineSlotCell(
                                state = state,
                                assignIds = cell,
                                useShort = useShort,
                                widthDp = 98,
                                bgColor = cellBg,
                                clickable = isSwappable,
                                onClick = { onSwapClick(d, p) }
                            )
                        }
                        if (p == br && maxP > br + 1) {
                            TableTextCell(if (d == 2) "বিরতি" else "", 42, BreakYellowBg, BreakYellowText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherRoutineCard(
    state: RoutineAppState,
    teacher: TeacherInfo,
    onCopyText: () -> Unit,
    onSharePng: () -> Unit
) {
    val routine = state.routine ?: return
    val periods = state.getActivePeriods()
    val br = state.getActiveProfile().breakAfter
    val useShort = state.rules.useShortNamesInClass

    var totalClasses = 0
    val matrix = Array(5) { d ->
        Array(8) { p ->
            val matches = mutableListOf<Pair<String, String>>()
            state.classes.forEach { cls ->
                val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p) ?: return@forEach
                cell.forEach { aid ->
                    val a = state.assignments.find { it.id == aid }
                    if (a != null && a.teacherId == teacher.id) {
                        matches.add(state.dispCls(cls.id, useShort) to state.dispSub(cls.id, a.subjectId, useShort))
                    }
                }
            }
            if (matches.isNotEmpty()) totalClasses++
            matches
        }
    }

    SectionCard(
        title = "${teacher.name} (${teacher.desig})",
        trailing = { StatusBadge("মোট: ${bn(totalClasses)}টি") }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onCopyText) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("টেক্সট শেয়ার")
            }
            OutlinedButton(onClick = onSharePng) {
                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("PNG ছবি")
            }
        }

        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                TableHeaderCell("দিন / ঘণ্টা", 78)
                for (p in 0 until 8) {
                    TableHeaderCell("${periods[p].short}\n${periods[p].time}", 96)
                    if (p == br) TableHeaderCell("বিরতি", 42, BreakYellowBg, BreakYellowText)
                }
            }
            for (d in 0 until 5) {
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    TableDayCell(DAYS[d], 78)
                    for (p in 0 until 8) {
                        val matches = matrix[d][p]
                        Box(
                            modifier = Modifier
                                .width(96.dp)
                                .fillMaxHeight()
                                .defaultMinSize(minHeight = 52.dp)
                                .background(Color.White)
                                .border(0.5.dp, BorderGray)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (matches.isEmpty()) {
                                Text("—", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    matches.forEachIndexed { idx, (cn, sn) ->
                                        if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                        Text(cn, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = SlateText, textAlign = TextAlign.Center)
                                        Text(sn, style = MaterialTheme.typography.labelSmall, color = MutedSlate, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        if (p == br) {
                            TableTextCell(if (d == 2) "বিরতি" else "", 42, BreakYellowBg, BreakYellowText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterFullWeekCard(state: RoutineAppState) {
    val routine = state.routine ?: return
    val periods = state.getActivePeriods()
    val br = state.getActiveProfile().breakAfter
    val useShort = state.rules.useShortNamesInMaster
    val usedSub = linkedMapOf<String, String>()
    val usedTea = linkedMapOf<String, String>()

    SectionCard(
        title = "সমন্বিত মাস্টার রুটিন (পুরো সপ্তাহ)",
        trailing = { StatusBadge("${if (useShort) "সংক্ষিপ্ত" else "পূর্ণ"} নাম") }
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                TableHeaderCell("দিন", 44)
                TableHeaderCell("ঘণ্টা", 74)
                state.classes.forEach { c ->
                    TableHeaderCell(state.dispCls(c.id, useShort), 92)
                }
            }
            for (d in 0 until 5) {
                val dayMaxAny = state.classes.maxOf { state.getClassDayMax(it, d) }
                val hasBr = br >= 0 && dayMaxAny > br + 1
                for (p in 0 until dayMaxAny) {
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        TableDayCell(if (p == 0) DAYS_SHORT[d] else "", 44)
                        TableTextCell("${periods[p].short}\n${periods[p].time}", 74, Color(0xFFF8FAFC), SlateText)
                        state.classes.forEach { cls ->
                            if (p >= state.getClassDayMax(cls, d)) {
                                TableTextCell("—", 92, OffCellBg, MutedSlate)
                            } else {
                                val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p)
                                var bg = Color.White
                                if (!cell.isNullOrEmpty() && state.rules.masterColorCoding) {
                                    val firstA = state.assignments.find { it.id == cell.first() }
                                    val sObj = firstA?.let { state.getSubject(it.classId, it.subjectId) }
                                    bg = when (getSubjectCategory(sObj?.name)) {
                                        SubjectCategory.KITAB -> KitabCellBg
                                        SubjectCategory.SCIENCE -> ScienceCellBg
                                        SubjectCategory.GENERAL -> GeneralCellBg
                                    }
                                }
                                cell?.forEach { aid ->
                                    val a = state.assignments.find { it.id == aid } ?: return@forEach
                                    val sObj = state.getSubject(a.classId, a.subjectId)
                                    val tObj = state.getTeacher(a.teacherId)
                                    val sL = state.dispSub(a.classId, a.subjectId, useShort)
                                    val tL = state.dispTea(a.teacherId, useShort)
                                    if (useShort && sObj != null && sL != sObj.name) usedSub[sL] = sObj.name
                                    if (useShort && tObj != null && tL != tObj.name) usedTea[tL] = tObj.name
                                }
                                RoutineSlotCell(
                                    state = state,
                                    assignIds = cell,
                                    useShort = useShort,
                                    widthDp = 92,
                                    bgColor = bg,
                                    clickable = false,
                                    onClick = {}
                                )
                            }
                        }
                    }
                    if (hasBr && p == br) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BreakYellowBg)
                                .border(0.5.dp, BorderGray)
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.getActiveProfile().breakLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BreakYellowText
                            )
                        }
                    }
                }
            }
        }
        if (useShort && state.rules.showMasterLegend && (usedSub.isNotEmpty() || usedTea.isNotEmpty())) {
            Spacer(Modifier.height(8.dp))
            val teaTxt = usedTea.entries.joinToString(" • ") { "${it.key}=${it.value}" }
            val subTxt = usedSub.entries.joinToString(" • ") { "${it.key}=${it.value}" }
            AlertBanner(
                text = (if (teaTxt.isNotBlank()) "শিক্ষক: $teaTxt\n" else "") +
                    (if (subTxt.isNotBlank()) "বিষয়: $subTxt" else ""),
                type = AlertType.INFO
            )
        }
    }
}

@Composable
private fun MasterDayCard(state: RoutineAppState, dayIdx: Int) {
    val routine = state.routine ?: return
    val periods = state.getActivePeriods()
    val br = state.getActiveProfile().breakAfter
    val useShort = state.rules.useShortNamesInMaster

    SectionCard(title = "মাস্টার রুটিন — ${DAYS[dayIdx]}") {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                TableHeaderCell("শ্রেণি", 86)
                for (p in 0 until 8) {
                    TableHeaderCell("${periods[p].short}\n${periods[p].time}", 92)
                    if (p == br) TableHeaderCell("বিরতি", 42, BreakYellowBg, BreakYellowText)
                }
            }
            state.classes.forEachIndexed { idx, cls ->
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    TableDayCell(state.dispCls(cls.id, useShort), 86)
                    for (p in 0 until 8) {
                        if (p >= state.getClassDayMax(cls, dayIdx)) {
                            TableTextCell("ছুটি", 92, OffCellBg, MutedSlate)
                        } else {
                            val cell = routine.grid[cls.id]?.getOrNull(dayIdx)?.getOrNull(p)
                            RoutineSlotCell(state, cell, useShort, 92, Color.White, false) {}
                        }
                        if (p == br) TableTextCell(if (idx == state.classes.size / 2) "বিরতি" else "", 42, BreakYellowBg, BreakYellowText)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProxyMasterChartCard(state: RoutineAppState) {
    val periods = state.getActivePeriods()
    val br = state.getActiveProfile().breakAfter

    SectionCard(
        title = "সাপ্তাহিক ফ্রি শিক্ষক / প্রক্সি চার্ট",
        trailing = { StatusBadge("টানা ক্লাস ছাড়া উপযুক্ত শিক্ষক") }
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                TableHeaderCell("দিন / ঘণ্টা", 78)
                for (p in 0 until 8) {
                    TableHeaderCell("${periods[p].short}\n${periods[p].time}", 120)
                    if (p == br) TableHeaderCell("বিরতি", 42, BreakYellowBg, BreakYellowText)
                }
            }
            for (d in 0 until 5) {
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    TableDayCell(DAYS[d], 78)
                    for (p in 0 until 8) {
                        val good = RoutineSolverEngine.getFreeTeachersForSlot(state, d, p)
                            .filter { !it.isBlocked && !it.causesThreeConsecutive }
                            .joinToString(", ") { it.teacher.shortName }
                        Box(
                            modifier = Modifier
                                .width(120.dp)
                                .fillMaxHeight()
                                .defaultMinSize(minHeight = 52.dp)
                                .background(Color.White)
                                .border(0.5.dp, BorderGray)
                                .padding(4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = good.ifBlank { "কেউ নেই" },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (good.isBlank()) MutedSlate else SlateText
                            )
                        }
                        if (p == br) TableTextCell(if (d == 2) "বিরতি" else "", 42, BreakYellowBg, BreakYellowText)
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(text: String, widthDp: Int, bg: Color = EmeraldLight, fg: Color = EmeraldDark) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .defaultMinSize(minHeight = 42.dp)
            .background(bg)
            .border(0.5.dp, BorderGray)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun TableDayCell(text: String, widthDp: Int) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .fillMaxHeight()
            .defaultMinSize(minHeight = 52.dp)
            .background(EmeraldLight.copy(alpha = 0.7f))
            .border(0.5.dp, BorderGray)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = EmeraldDark,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TableTextCell(text: String, widthDp: Int, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .fillMaxHeight()
            .defaultMinSize(minHeight = 52.dp)
            .background(bg)
            .border(0.5.dp, BorderGray)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun RoutineSlotCell(
    state: RoutineAppState,
    assignIds: List<String>?,
    useShort: Boolean,
    widthDp: Int,
    bgColor: Color,
    clickable: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .fillMaxHeight()
            .defaultMinSize(minHeight = 52.dp)
            .background(bgColor)
            .border(0.5.dp, BorderGray)
            .then(if (clickable) Modifier.clickable { onClick() } else Modifier)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (assignIds.isNullOrEmpty()) {
            Text("—", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                assignIds.forEachIndexed { idx, aid ->
                    val a = state.assignments.find { it.id == aid }
                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    if (a != null) {
                        Text(
                            text = state.dispSub(a.classId, a.subjectId, useShort),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 13.sp
                        )
                        Text(
                            text = state.dispTea(a.teacherId, useShort),
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 12.sp
                        )
                    }
                }
            }
        }
    }
}

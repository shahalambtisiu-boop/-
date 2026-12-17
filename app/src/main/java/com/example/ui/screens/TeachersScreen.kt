package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.RoutineAppState
import com.example.ui.RoutineViewModel
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.BengaliUtils.DAYS
import com.example.util.BengaliUtils.DAYS_SHORT
import com.example.util.BengaliUtils.bn
import com.example.util.getActivePeriods
import com.example.util.getClass
import com.example.util.getTeacher
import com.example.util.getTeacherLoadMap
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeachersScreen(
    state: RoutineAppState,
    viewModel: RoutineViewModel,
    modifier: Modifier = Modifier
) {
    val loadMap = remember(state.assignments, state.combinedBlocks, state.teachers) {
        state.getTeacherLoadMap()
    }
    val ctIds = remember(state.classTeachers) { state.classTeachers.values.filter { it.isNotBlank() }.toSet() }
    val ctList = state.teachers.filter { it.id in ctIds }
    val nonCtList = state.teachers.filter { it.id !in ctIds }
    val avgCT = if (ctList.isNotEmpty()) String.format(Locale.US, "%.1f", ctList.sumOf { loadMap[it.id] ?: 0 }.toDouble() / ctList.size) else "0"
    val avgNonCT = if (nonCtList.isNotEmpty()) String.format(Locale.US, "%.1f", nonCtList.sumOf { loadMap[it.id] ?: 0 }.toDouble() / nonCtList.size) else "0"
    val overloadedCT = ctList.filter { (loadMap[it.id] ?: 0) > 21 }

    var selectedTeacherId by remember(state.teachers) {
        mutableStateOf(state.teachers.firstOrNull()?.id ?: "")
    }
    if (state.getTeacher(selectedTeacherId) == null && state.teachers.isNotEmpty()) {
        selectedTeacherId = state.teachers.first().id
    }
    val selectedTeacher = state.getTeacher(selectedTeacherId)
    val tRule = state.teacherRules[selectedTeacherId]
    var maxDayText by remember(selectedTeacherId, tRule?.maxPerDay) {
        mutableStateOf(tRule?.maxPerDay?.toString() ?: "")
    }
    val periods = state.getActivePeriods()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Load Balance Dashboard
        item {
            SectionCard(
                title = "শিক্ষক লোড ব্যালান্স ড্যাশবোর্ড",
                trailing = { StatusBadge("মোট শিক্ষক: ${bn(state.teachers.size)} জন", RoyalLight, RoyalAccent) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        value = "${bn(ctList.size)}/${bn(state.classes.size)}",
                        label = "শ্রেণি শিক্ষক",
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        value = "${bn(nonCtList.size)} জন",
                        label = "১ম ঘণ্টায় ফ্রি",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        value = bn(avgCT),
                        label = "শ্রেণি শিক্ষকের গড়",
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        value = bn(avgNonCT),
                        label = "অন্যদের গড়",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                if (overloadedCT.isNotEmpty()) {
                    val names = overloadedCT.joinToString(", ") { "${it.name} (${bn(loadMap[it.id] ?: 0)}টি)" }
                    AlertBanner(
                        text = "লোড পরামর্শ: $names — শ্রেণি শিক্ষকদের ২১টির বেশি ক্লাস থাকায় ২য়/৮ম ঘণ্টা খালি রাখতে চাপ হতে পারে।",
                        type = AlertType.WARN
                    )
                } else {
                    AlertBanner(
                        text = "✓ শ্রেণি শিক্ষকদের কাজের চাপ ভারসাম্যপূর্ণ অবস্থায় আছে।",
                        type = AlertType.SUCCESS
                    )
                }
            }
        }

        // 2. Teacher Blocked Slots & Daily Limit
        item {
            SectionCard(title = "শিক্ষকভিত্তিক খালি / বন্ধ পিরিয়ড ও দৈনিক সীমা") {
                AppDropdownSelector(
                    label = "শিক্ষক নির্বাচন করুন:",
                    selectedLabel = selectedTeacher?.let { "${it.name} (${it.desig})" } ?: "",
                    options = state.teachers.mapIndexed { i, t ->
                        DropdownOption(t.id, "${bn(i + 1)}. ${t.name} (${t.desig})")
                    },
                    onSelect = { selectedTeacherId = it },
                    testTag = "teacher_config_dropdown"
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = maxDayText,
                        onValueChange = { v ->
                            val filtered = v.filter { it.isDigit() }
                            maxDayText = filtered
                            viewModel.saveTeacherMaxPerDay(selectedTeacherId, filtered.toIntOrNull()?.coerceIn(1, 8))
                        },
                        label = { Text("দিনে সর্বোচ্চ ক্লাস (১–৮)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { viewModel.applyTeacherPreset(selectedTeacherId, "no1st") }) {
                        Text("১ম ঘণ্টা বন্ধ")
                    }
                    OutlinedButton(onClick = { viewModel.applyTeacherPreset(selectedTeacherId, "onlyMorning") }) {
                        Text("টিফিনের পর বন্ধ")
                    }
                    OutlinedButton(onClick = { viewModel.applyTeacherPreset(selectedTeacherId, "clear") }) {
                        Text("সব খুলে দিন")
                    }
                }

                Spacer(Modifier.height(8.dp))
                val ctClasses = state.classTeachers.entries.filter { it.value == selectedTeacherId }.mapNotNull { state.getClass(it.key)?.name }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("সাপ্তাহিক ক্লাস: ${bn(loadMap[selectedTeacherId] ?: 0)} টি")
                    if (ctClasses.isNotEmpty()) {
                        StatusBadge("শ্রেণি শিক্ষক: ${ctClasses.joinToString(", ")}", RoyalLight, RoyalAccent)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Interactive 5x8 blocked slot matrix (horizontal scroll)
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    // Header row
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.width(86.dp), contentAlignment = Alignment.Center) {
                            Text("দিন / ঘণ্টা", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        periods.forEach { p ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldLight,
                                modifier = Modifier
                                    .width(74.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { viewModel.toggleTeacherColBlock(selectedTeacherId, p.idx) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(p.short, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                    Text(p.time, style = MaterialTheme.typography.labelSmall, color = MutedSlate, maxLines = 1)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    DAYS.forEachIndexed { d, dName ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .width(86.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { viewModel.toggleTeacherRowBlock(selectedTeacherId, d) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                    Text("${DAYS_SHORT[d]} (সব)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            periods.forEach { p ->
                                val isBlocked = tRule?.blocked?.get("$d-${p.idx}") == true
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isBlocked) CrimsonLight else EmeraldLight,
                                    border = BorderStroke(1.dp, if (isBlocked) CrimsonBorder else EmeraldBorder),
                                    modifier = Modifier
                                        .width(74.dp)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { viewModel.toggleTeacherBlock(selectedTeacherId, d, p.idx) }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                        Text(
                                            text = if (isBlocked) "বন্ধ" else "উপলব্ধ",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isBlocked) CrimsonDanger else EmeraldDark,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. All Teachers Summary List
        item {
            SectionCard(title = "সকল শিক্ষকের সাপ্তাহিক ক্লাস লোড") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.teachers.forEachIndexed { idx, t ->
                        val ct = state.classTeachers.entries.filter { it.value == t.id }.mapNotNull { state.getClass(it.key)?.shortName }
                        val ld = loadMap[t.id] ?: 0
                        val blockedCount = state.teacherRules[t.id]?.blocked?.size ?: 0
                        val (stTxt, stBg, stFg) = when {
                            ct.isNotEmpty() && ld > 21 -> Triple("উচ্চ চাপ", AmberLight, AmberWarn)
                            ld > 26 -> Triple("অতিরিক্ত চাপ", CrimsonLight, CrimsonDanger)
                            ld == 0 -> Triple("খালি", RoyalLight, RoyalAccent)
                            else -> Triple("স্বাভাবিক", EmeraldLight, EmeraldDark)
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${bn(idx + 1)}. ${t.name} (${t.shortName})", style = MaterialTheme.typography.titleSmall)
                                    Text(t.desig, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (ct.isNotEmpty() || blockedCount > 0) {
                                        Spacer(Modifier.height(4.dp))
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (ct.isNotEmpty()) StatusBadge("শ্রেণি: ${ct.joinToString(", ")}", RoyalLight, RoyalAccent)
                                            if (blockedCount > 0) StatusBadge("বন্ধ: ${bn(blockedCount)} স্লট", CrimsonLight, CrimsonDanger)
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${bn(ld)} পিরিয়ড", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    StatusBadge(stTxt, stBg, stFg)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

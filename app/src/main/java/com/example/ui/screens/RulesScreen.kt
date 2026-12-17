package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.RoutineAppState
import com.example.ui.RoutineViewModel
import com.example.ui.components.*
import com.example.util.BengaliUtils.DAYS_SHORT
import com.example.util.BengaliUtils.bn
import com.example.util.getActiveProfile

@Composable
fun RulesScreen(
    state: RoutineAppState,
    viewModel: RoutineViewModel,
    modifier: Modifier = Modifier
) {
    val r = state.rules
    val prof = state.getActiveProfile()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Solver Rules
        item {
            SectionCard(title = "রুটিন তৈরির শর্ত ও নিয়মাবলি") {
                RuleToggleRow(
                    title = "১ম ঘণ্টার শিক্ষকের ২য় ঘণ্টা খালি রাখার চেষ্টা",
                    description = "যে শিক্ষক ১ম ঘণ্টা নেবেন, ওই দিন তাঁকে ২য় ঘণ্টায় ক্লাস না দেওয়ার সর্বোচ্চ চেষ্টা করা হবে।",
                    checked = r.use2ndEmptyRule,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(use2ndEmptyRule = v) } },
                    testTag = "rule_2nd_empty"
                )
                RuleToggleRow(
                    title = "১ম ঘণ্টার শিক্ষকের ৮ম (শেষ) ঘণ্টা খালি রাখার চেষ্টা",
                    description = "যে শিক্ষক সকাল ৮:০০-এ ১ম ঘণ্টা নেন, তাঁকে দুপুরের শেষ ঘণ্টায় না দেওয়ার চেষ্টা করা হবে।",
                    checked = r.use8thEmptyRule,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(use8thEmptyRule = v) } },
                    testTag = "rule_8th_empty"
                )
                RuleToggleRow(
                    title = "কোনো শিক্ষকের টানা ২টির বেশি (৩টি) ক্লাস না দেওয়া",
                    description = "একজন শিক্ষকের পরপর সর্বোচ্চ ২টি ক্লাস থাকবে।",
                    checked = r.noThreeConsecutive,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(noThreeConsecutive = v) } },
                    testTag = "rule_no_3_consec"
                )
                RuleToggleRow(
                    title = "টিফিন বিরতিতে টানা ক্লাস হিসাব ভাঙবে",
                    description = "চালু থাকলে বিরতির আগের ও পরের ঘণ্টাকে একটানা হিসেবে গণ্য করা হবে না।",
                    checked = r.breakResetsConsecutive,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(breakResetsConsecutive = v) } },
                    modifier = Modifier.padding(start = 16.dp)
                )
                RuleToggleRow(
                    title = "শিক্ষকদের মাঝের অতিরিক্ত ফাঁকা সময় (Idle Gap) কমানো",
                    description = "১ম ও ৮ম ঘণ্টায় ক্লাস পড়ে মাঝখানে দীর্ঘ সময় বসে থাকা কমানোর চেষ্টা করবে।",
                    checked = r.minimizeIdleGaps,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(minimizeIdleGaps = v) } }
                )
                RuleToggleRow(
                    title = "সপ্তাহের ৫ দিনে শিক্ষকের ক্লাস সমানুপাতিক রাখা",
                    description = "একদিন খুব বেশি আর অন্যদিন খুব কম ক্লাস না দিয়ে সপ্তাহজুড়ে সমান ভারসাম্য রাখবে।",
                    checked = r.balanceDailyTeacherLoad,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(balanceDailyTeacherLoad = v) } }
                )
                RuleToggleRow(
                    title = "ভারী/কঠিন বিষয় শেষের ঘণ্টায় বা পরপর না রাখা",
                    description = "সেটিংসে “ভারী/কঠিন” চিহ্নিত বিষয়গুলো টিফিনের আগে রাখার চেষ্টা করবে।",
                    checked = r.avoidLateHeavySubjects,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(avoidLateHeavySubjects = v) } }
                )
                RuleToggleRow(
                    title = "ল্যাব / একই কক্ষের বিষয়ের সীমা মানা",
                    description = "“ল্যাব” চিহ্নিত বিষয়গুলো একই ঘণ্টায় সর্বোচ্চ নির্ধারিত সংখ্যক শ্রেণিতে চলবে।",
                    checked = r.enableLabLimits,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(enableLabLimits = v) } }
                )
                if (r.enableLabLimits) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
                    ) {
                        Text("একই ঘণ্টায় সর্বোচ্চ ল্যাব শ্রেণি:", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = r.labMaxParallel.toString(),
                            onValueChange = { v ->
                                val n = v.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 5) ?: 1
                                viewModel.updateRules { it.copy(labMaxParallel = n) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(80.dp)
                        )
                    }
                }
                RuleToggleRow(
                    title = "গভীর জট খোলা (শক্তিশালী ২-ধাপ সলভার)",
                    description = "ক্লাস আটকে গেলে ২-ধাপে অদলবদল করে সমাধান খোঁজে (“একই ঘণ্টায়” মোডের জন্য কার্যকর)।",
                    checked = r.enableDeepSwap,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(enableDeepSwap = v) } }
                )
            }
        }

        // 2. Schedule Profile & Period Times
        item {
            SectionCard(title = "সময়সূচি প্রোফাইল ও দিনভিত্তিক ঘণ্টা") {
                AppDropdownSelector(
                    label = "সক্রিয় সময়সূচি প্রোফাইল:",
                    selectedLabel = prof.name,
                    options = listOf(
                        DropdownOption("normal", "সাধারণ সময়সূচি"),
                        DropdownOption("ramadan", "রমজান / সংক্ষিপ্ত সময়সূচি")
                    ),
                    onSelect = { viewModel.switchScheduleProfile(it) },
                    testTag = "schedule_profile_dropdown"
                )

                Spacer(Modifier.height(10.dp))

                val breakOpts = listOf(
                    DropdownOption(3, "৪র্থ ঘণ্টার পর"),
                    DropdownOption(4, "৫ম ঘণ্টার পর"),
                    DropdownOption(5, "৬ষ্ঠ ঘণ্টার পর"),
                    DropdownOption(-1, "বিরতি নেই")
                )
                AppDropdownSelector(
                    label = "টিফিন বিরতি কোন ঘণ্টার পর?",
                    selectedLabel = breakOpts.find { it.value == prof.breakAfter }?.label ?: "৫ম ঘণ্টার পর",
                    options = breakOpts,
                    onSelect = { br -> viewModel.updateActiveProfile { it.copy(breakAfter = br) } }
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = prof.breakLabel,
                    onValueChange = { txt -> viewModel.updateActiveProfile { it.copy(breakLabel = txt) } },
                    label = { Text("বিরতির লেখা ও সময়") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                Text("প্রতি ঘণ্টার সময়সূচি (যেকোনো সময় পরিবর্তনযোগ্য):", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))

                prof.periods.forEachIndexed { i, p ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = p.short,
                            onValueChange = { v ->
                                viewModel.updateActiveProfile { cur ->
                                    val list = cur.periods.toMutableList()
                                    list[i] = list[i].copy(short = v)
                                    cur.copy(periods = list)
                                }
                            },
                            label = { Text("সংক্ষিপ্ত") },
                            singleLine = true,
                            modifier = Modifier.weight(0.75f)
                        )
                        OutlinedTextField(
                            value = p.time,
                            onValueChange = { v ->
                                viewModel.updateActiveProfile { cur ->
                                    val list = cur.periods.toMutableList()
                                    list[i] = list[i].copy(time = v)
                                    cur.copy(periods = list)
                                }
                            },
                            label = { Text("${p.label} সময়") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                RuleToggleRow(
                    title = "দিনভিত্তিক সর্বোচ্চ ঘণ্টা চালু করুন (যেমন বৃহস্পতিবার অর্ধদিবস)",
                    description = "চালু থাকলে নিচের প্রতিটি দিনের সর্বোচ্চ ঘণ্টার বেশি ক্লাস ওই দিন বসবে না।",
                    checked = state.settings.useDayMaxOverride,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(useDayMaxOverride = v) } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DAYS_SHORT.forEachIndexed { d, dShort ->
                        OutlinedTextField(
                            value = (state.settings.dayMaxPeriods.getOrElse(d) { 8 }).toString(),
                            onValueChange = { v ->
                                val n = v.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 8) ?: 8
                                viewModel.updateSettings { cur ->
                                    val arr = cur.dayMaxPeriods.toMutableList()
                                    while (arr.size < 5) arr.add(8)
                                    arr[d] = n
                                    cur.copy(dayMaxPeriods = arr)
                                }
                            },
                            enabled = state.settings.useDayMaxOverride,
                            label = { Text(dShort) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. Master 1-Page & Print Options
        item {
            SectionCard(title = "মাস্টার রুটিন (১ পেইজ) ও প্রিন্ট অপশন") {
                RuleToggleRow(
                    title = "মাস্টার রুটিনে সংক্ষিপ্ত নাম ব্যবহার করুন",
                    description = "১ পেইজে পুরো সপ্তাহ সুন্দরভাবে আঁটাতে এটি চালু রাখা ভালো।",
                    checked = r.useShortNamesInMaster,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(useShortNamesInMaster = v) } }
                )
                RuleToggleRow(
                    title = "শ্রেণি ও শিক্ষক রুটিনেও সংক্ষিপ্ত নাম ব্যবহার করুন",
                    description = "সাধারণত শ্রেণি/শিক্ষক রুটিনে পূর্ণ নামই ভালো দেখায়।",
                    checked = r.useShortNamesInClass,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(useShortNamesInClass = v) } }
                )
                RuleToggleRow(
                    title = "১-পেজ মাস্টার রুটিনের নিচে সংক্ষিপ্ত নামের পূর্ণরূপ দেখান",
                    description = "সংক্ষিপ্ত নাম ব্যবহার করলে নিচে ছোট করে কোড তালিকা দেখাবে।",
                    checked = r.showMasterLegend,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(showMasterLegend = v) } }
                )
                RuleToggleRow(
                    title = "রঙিন বিষয় কোডিং ব্যবহার করুন",
                    description = "কিতাব/সাধারণ/বিজ্ঞান আলাদা রঙে দেখাবে; সাদা-কালো প্রিন্টে চাইলে বন্ধ রাখুন।",
                    checked = r.masterColorCoding,
                    onCheckedChange = { v -> viewModel.updateRules { it.copy(masterColorCoding = v) } }
                )

                val layoutOpts = listOf(
                    DropdownOption("transposed", "পুরো সপ্তাহ ১ পেইজে (উপরে শ্রেণি)"),
                    DropdownOption("day-cards", "দিন অনুযায়ী আলাদা কার্ড")
                )
                AppDropdownSelector(
                    label = "মাস্টার রুটিনের ধরন:",
                    selectedLabel = layoutOpts.find { it.value == r.masterLayoutMode }?.label ?: "",
                    options = layoutOpts,
                    onSelect = { m -> viewModel.updateRules { it.copy(masterLayoutMode = m) } }
                )

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pageOpts = listOf(
                        DropdownOption("A4", "A4 (আড়াআড়ি)"),
                        DropdownOption("legal", "Legal (লম্বা)"),
                        DropdownOption("A3", "A3 (বড়)")
                    )
                    AppDropdownSelector(
                        label = "প্রিন্ট পেপার:",
                        selectedLabel = pageOpts.find { it.value == r.masterPageSize }?.label ?: "A4",
                        options = pageOpts,
                        onSelect = { ps -> viewModel.updateRules { it.copy(masterPageSize = ps) } },
                        modifier = Modifier.weight(1f)
                    )
                    val perPageOpts = listOf(
                        DropdownOption(1, "১ জন/পাতা"),
                        DropdownOption(2, "২ জন/পাতা"),
                        DropdownOption(4, "৪ জন/পাতা")
                    )
                    AppDropdownSelector(
                        label = "শিক্ষক প্রিন্ট:",
                        selectedLabel = perPageOpts.find { it.value == r.teacherPrintPerPage }?.label ?: "২ জন/পাতা",
                        options = perPageOpts,
                        onSelect = { cnt -> viewModel.updateRules { it.copy(teacherPrintPerPage = cnt) } },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "১-পেজ মাস্টার রুটিন ফন্ট সাইজ: ${bn(r.masterFontSize)}px",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = r.masterFontSize,
                    onValueChange = { f -> viewModel.updateRules { it.copy(masterFontSize = f) } },
                    valueRange = 6f..12f,
                    steps = 11
                )

                OutlinedTextField(
                    value = state.settings.printNotice,
                    onValueChange = { txt -> viewModel.updateSettings { it.copy(printNotice = txt) } },
                    label = { Text("প্রিন্টের নিচে বিশেষ নির্দেশনা") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.settings.sigLeft,
                        onValueChange = { txt -> viewModel.updateSettings { it.copy(sigLeft = txt) } },
                        label = { Text("বাম স্বাক্ষর") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.settings.sigRight,
                        onValueChange = { txt -> viewModel.updateSettings { it.copy(sigRight = txt) } },
                        label = { Text("ডান স্বাক্ষর") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

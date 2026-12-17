package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.RoutineAppState
import com.example.ui.RoutineViewModel
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.BengaliUtils.bn
import com.example.util.getClass

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: RoutineAppState,
    viewModel: RoutineViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // SAF JSON Backup Export & Import (zero storage permissions required!)
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.buildBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                viewModel.markBackupExported()
            }.onFailure {
                viewModel.notify("ব্যাকআপ সেভ করতে সমস্যা হয়েছে।")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
                if (text != null) viewModel.importBackupJson(text)
            }.onFailure {
                viewModel.notify("ফাইল পড়তে সমস্যা হয়েছে।")
            }
        }
    }

    var showClearConfirm by remember { mutableStateOf(false) }
    var showFactoryConfirm by remember { mutableStateOf(false) }

    // New Class inputs
    var newClsName by remember { mutableStateOf("") }
    var newClsShort by remember { mutableStateOf("") }
    var newClsMax by remember { mutableStateOf("8") }
    var copyFromId by remember(state.classes) { mutableStateOf(state.classes.firstOrNull()?.id ?: "") }
    var copyToId by remember(state.classes) { mutableStateOf(state.classes.getOrNull(1)?.id ?: state.classes.firstOrNull()?.id ?: "") }

    // New Teacher inputs
    var newTName by remember { mutableStateOf("") }
    var newTShort by remember { mutableStateOf("") }
    var newTDesig by remember { mutableStateOf("") }

    // New Subject inputs
    var subClassId by remember(state.classes) { mutableStateOf(state.classes.firstOrNull()?.id ?: "") }
    if (state.getClass(subClassId) == null && state.classes.isNotEmpty()) {
        subClassId = state.classes.first().id
    }
    var newSubName by remember { mutableStateOf("") }
    var newSubShort by remember { mutableStateOf("") }
    var newSubOpt by remember { mutableStateOf(false) }
    var newSubHeavy by remember { mutableStateOf(false) }
    var newSubLab by remember { mutableStateOf(false) }

    val daysSinceBackup = ((System.currentTimeMillis() - state.settings.lastBackupAt) / (1000L * 60 * 60 * 24)).toInt()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (daysSinceBackup >= 7 && state.assignments.isNotEmpty()) {
            item {
                AlertBanner(
                    text = "⚠️ আপনি গত ${bn(daysSinceBackup)} দিন ধরে কোনো ব্যাকআপ ফাইল ডাউনলোড করেননি। সুরক্ষার জন্য এখনই একটি ব্যাকআপ সেভ করে রাখুন।",
                    type = AlertType.WARN
                )
            }
        }

        // 1. Institution Info & Backup
        item {
            SectionCard(title = "প্রতিষ্ঠানের তথ্য ও অফলাইন ব্যাকআপ") {
                OutlinedTextField(
                    value = state.settings.instName,
                    onValueChange = { txt -> viewModel.updateSettings { it.copy(instName = txt) } },
                    label = { Text("প্রতিষ্ঠানের নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_inst_name")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.settings.instSub,
                    onValueChange = { txt -> viewModel.updateSettings { it.copy(instSub = txt) } },
                    label = { Text("রুটিন উপ-শিরোনাম / সন") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "মোবাইল ↔ ল্যাপটপ ডাটা আদান-প্রদান ও সুরক্ষার জন্য JSON ব্যাকআপ ব্যবহার করুন:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("madrasa_routine_backup.json") },
                        modifier = Modifier.testTag("btn_backup_export")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ব্যাকআপ সেভ (.json)")
                    }
                    Button(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalAccent),
                        modifier = Modifier.testTag("btn_backup_import")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ব্যাকআপ লোড করুন")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberWarn)
                    ) {
                        Text("শুধু বণ্টন ও রুটিন মুছুন")
                    }
                    OutlinedButton(
                        onClick = { showFactoryConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger)
                    ) {
                        Text("প্রাথমিক অবস্থায় ফেরান")
                    }
                }
            }
        }

        // 2. Classes Management & Copy Structure
        item {
            SectionCard(title = "শ্রেণি ব্যবস্থাপনা ও কাঠামো কপি") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newClsName,
                        onValueChange = { newClsName = it },
                        label = { Text("নতুন শ্রেণি") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = newClsShort,
                        onValueChange = { newClsShort = it },
                        label = { Text("সংক্ষিপ্ত") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newClsMax,
                        onValueChange = { newClsMax = it.filter { c -> c.isDigit() } },
                        label = { Text("ঘণ্টা") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.6f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    viewModel.addNewClass(newClsName, newClsShort, newClsMax.toIntOrNull() ?: 8)
                    newClsName = ""
                    newClsShort = ""
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("নতুন শ্রেণি যুক্ত করুন")
                }

                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("অন্য শ্রেণি থেকে বিষয় ও বণ্টন কপি:", style = MaterialTheme.typography.labelLarge, color = RoyalAccent)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppDropdownSelector(
                                label = "উৎস:",
                                selectedLabel = state.getClass(copyFromId)?.name ?: "",
                                options = state.classes.map { DropdownOption(it.id, it.name) },
                                onSelect = { copyFromId = it },
                                modifier = Modifier.weight(1f)
                            )
                            AppDropdownSelector(
                                label = "গন্তব্য:",
                                selectedLabel = state.getClass(copyToId)?.name ?: "",
                                options = state.classes.map { DropdownOption(it.id, it.name) },
                                onSelect = { copyToId = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.copyClassStructure(copyFromId, copyToId, false) },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalAccent)
                            ) { Text("শুধু বিষয় কপি") }
                            OutlinedButton(onClick = { viewModel.copyClassStructure(copyFromId, copyToId, true) }) {
                                Text("বিষয়+বণ্টন কপি")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.classes.forEach { c ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${c.name} (${c.shortName}) — ${bn(c.maxPerDay)} ঘণ্টা/দিন", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.deleteClass(c.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "${c.name} মুছুন", tint = CrimsonDanger)
                            }
                        }
                    }
                }
            }
        }

        // 3. Teachers Management
        item {
            SectionCard(title = "শিক্ষক তালিকা ও সংক্ষিপ্ত নাম (${bn(state.teachers.size)} জন)") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newTName,
                        onValueChange = { newTName = it },
                        label = { Text("পূর্ণ নাম") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = newTShort,
                        onValueChange = { newTShort = it },
                        label = { Text("সংক্ষিপ্ত") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = newTDesig,
                        onValueChange = { newTDesig = it },
                        label = { Text("পদবি") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    viewModel.addNewTeacher(newTName, newTShort, newTDesig)
                    newTName = ""
                    newTShort = ""
                    newTDesig = ""
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("শিক্ষক যুক্ত করুন")
                }

                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.teachers.forEachIndexed { idx, t ->
                        var shortTxt by remember(t.id, t.shortName) { mutableStateOf(t.shortName) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1.2f)) {
                                Text("${bn(idx + 1)}. ${t.name}", style = MaterialTheme.typography.titleSmall)
                                Text(t.desig, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                            }
                            OutlinedTextField(
                                value = shortTxt,
                                onValueChange = {
                                    shortTxt = it
                                    viewModel.updateTeacherShortName(t.id, it)
                                },
                                label = { Text("সংক্ষিপ্ত") },
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )
                            IconButton(onClick = { viewModel.deleteTeacher(t.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "${t.name} মুছুন", tint = CrimsonDanger)
                            }
                        }
                    }
                }
            }
        }

        // 4. Subjects Management
        item {
            val selectedCls = state.getClass(subClassId)
            SectionCard(title = "বিষয়, সংক্ষিপ্ত নাম ও প্রকৃতি (ভারী/ল্যাব)") {
                AppDropdownSelector(
                    label = "শ্রেণি নির্বাচন:",
                    selectedLabel = selectedCls?.name ?: "",
                    options = state.classes.map { DropdownOption(it.id, it.name) },
                    onSelect = { subClassId = it }
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newSubName,
                        onValueChange = { newSubName = it },
                        label = { Text("বিষয়ের পূর্ণ নাম") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = newSubShort,
                        onValueChange = { newSubShort = it },
                        label = { Text("সংক্ষিপ্ত") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = newSubOpt, onClick = { newSubOpt = !newSubOpt }, label = { Text("ঐচ্ছিক") })
                    FilterChip(selected = newSubHeavy, onClick = { newSubHeavy = !newSubHeavy }, label = { Text("ভারী/কঠিন") })
                    FilterChip(selected = newSubLab, onClick = { newSubLab = !newSubLab }, label = { Text("ল্যাব") })
                }
                Spacer(Modifier.height(6.dp))
                Button(onClick = {
                    viewModel.addNewSubject(subClassId, newSubName, newSubShort, newSubOpt, newSubHeavy, newSubLab)
                    newSubName = ""
                    newSubShort = ""
                    newSubOpt = false
                    newSubHeavy = false
                    newSubLab = false
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("বিষয় যুক্ত করুন")
                }

                Spacer(Modifier.height(10.dp))
                selectedCls?.subjects?.forEach { s ->
                    var subShortTxt by remember(s.id, s.shortName) { mutableStateOf(s.shortName) }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(s.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1.2f))
                                OutlinedTextField(
                                    value = subShortTxt,
                                    onValueChange = {
                                        subShortTxt = it
                                        viewModel.updateSubjectField(subClassId, s.id, shortName = it)
                                    },
                                    label = { Text("সংক্ষিপ্ত") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.8f)
                                )
                                IconButton(onClick = { viewModel.deleteSubject(subClassId, s.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "${s.name} মুছুন", tint = CrimsonDanger)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = s.heavy,
                                    onClick = { viewModel.updateSubjectField(subClassId, s.id, heavy = !s.heavy) },
                                    label = { Text("ভারী/কঠিন") }
                                )
                                FilterChip(
                                    selected = s.isLab,
                                    onClick = { viewModel.updateSubjectField(subClassId, s.id, isLab = !s.isLab) },
                                    label = { Text("ল্যাব") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("নিশ্চিত করুন") },
            text = { Text("সকল শ্রেণির বণ্টন ও তৈরি করা রুটিন মুছে যাবে। শিক্ষক ও বিষয় তালিকা ঠিক থাকবে।") },
            confirmButton = {
                Button(
                    onClick = { viewModel.clearAssignmentsOnly(); showClearConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarn)
                ) { Text("হ্যাঁ, মুছুন") }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("না") } }
        )
    }

    if (showFactoryConfirm) {
        AlertDialog(
            onDismissRequest = { showFactoryConfirm = false },
            title = { Text("সতর্কতা!") },
            text = { Text("সব বণ্টন, রুটিন ও আপনার করা সব পরিবর্তন মুছে একদম প্রাথমিক অবস্থায় ফিরে যাবে!") },
            confirmButton = {
                Button(
                    onClick = { viewModel.factoryReset(); showFactoryConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) { Text("রিসেট করুন") }
            },
            dismissButton = { TextButton(onClick = { showFactoryConfirm = false }) { Text("বাতিল") } }
        )
    }
}

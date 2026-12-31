package com.proscreenrecorder.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val MAX_EDIT = 80_000

private fun AdminActivity.forgetTest() {
    aiPrefs().edit().remove("branch").remove("summary").apply()
    testBranchName = ""
    testState = ""
}

/** Puts changed files on a branch of their own and runs every test there. Nothing reaches users. */
fun AdminActivity.sendToTest(files: Map<String, String>, summary: String, sent: () -> Unit) {
    val name = "ai/change-${System.currentTimeMillis() / 1000}"
    github("Test ke liye bhej raha hoon…", { api ->
        api.createBranch(name)
        files.forEach { (path, text) -> api.writeFile(path, text.toByteArray(), "Change from the admin app [skip ci]", name) }
        api.writeWhatsNew(summary.ifBlank { "• Sudhaar" }, name, summary.ifBlank { "• Improvements" })
        api.testBranch(name)
    }) {
        aiPrefs().edit().putString("branch", name).putString("summary", summary).apply()
        testBranchName = name
        testState = ""
        sent()
    }
}

/** A change that is being tested; it can be released only after every test passed. */
@Composable
private fun AdminActivity.TestPanel() {
    val branch = testBranchName
    SoftPanel {
        Text("Test mein hai", fontWeight = FontWeight.Bold)
        Text(aiPrefs().getString("summary", "")!!, fontSize = 13.sp)
        Text(
            when (testState) {
                "" -> "Tests mein lagbhag ek ghanta lagta hai. Result dekhne ke liye button dabao."
                "running" -> "Tests abhi chal rahe hain."
                "success" -> "Saare tests pass. Ab release kar sakte ho."
                else -> "Tests fail hue ($testState). Ise hatao aur dobara, saaf shabdon mein, banwao."
            },
            fontSize = 13.sp,
        )
        OutlinedButton(onClick = { github("Dekh raha hoon…", { it.testResult(branch) }) { testState = it } }, enabled = !busy) {
            Text("Test result dekho")
        }
        if (testState == "success") Button(
            onClick = {
                github("Release ho raha hai…", { api ->
                    check(api.testResult(branch) == "success") { "Tests dobara dekho" }
                    api.merge(branch, "Owner-approved change from the admin app [skip ci]")
                    api.buildAndPublish()
                    runCatching { api.deleteBranch(branch) }
                    TokenStore.record(this@TestPanel, "Code change released")
                }) {
                    forgetTest()
                    status = "Naya version ban raha hai; tests pass hone par users ko update aayega."
                }
            },
            enabled = !busy,
        ) { Text("App mein daalo aur release karo") }
        TextButton(onClick = { github("Hata raha hoon…", { it.deleteBranch(branch) }) { forgetTest() } }, enabled = !busy) {
            Text("Hatao")
        }
    }
}

/** Coding, either by telling the AI or by typing it yourself. */
@Composable
fun AdminActivity.CodePage() {
    var manual by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!manual, { manual = false }, { Text("AI se") })
        FilterChip(manual, { manual = true }, { Text("Khud likho") })
    }
    when {
        testBranchName.isNotEmpty() -> TestPanel()
        manual -> ManualCode()
        else -> AiPage()
    }
}

@Composable
private fun AdminActivity.ManualCode() {
    var files by remember { mutableStateOf(listOf<String>()) }
    var search by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("") }
    var original by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    if (path.isEmpty()) {
        SoftPanel {
            Text("App ki files", fontWeight = FontWeight.Bold)
            Text("File chuno, badlo, phir test ke liye bhejo. Updater aur build ki files band hain.", fontSize = 12.sp)
            Button(
                onClick = { github("Files la raha hoon…", { api -> api.files().map { it.first }.filter(AiEdits::allowed) }) { files = it } },
                enabled = !busy,
            ) { Text("Files dikhao") }
            if (files.isNotEmpty()) {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("File ka naam dhoondho") }, singleLine = true)
                files.filter { it.contains(search.trim(), true) }.take(60).forEach { name ->
                    Text(
                        name.removePrefix("app/src/main/").removePrefix("java/com/proscreenrecorder/"),
                        Modifier.fillMaxWidth().clickable {
                            github("File khol raha hoon…", { it.readFile(name)!! }) {
                                if (it.length > MAX_EDIT) {
                                    problem = "Ye file phone par badalne ke liye bahut badi hai. AI se banwao."
                                } else {
                                    original = it
                                    code = it
                                    path = name
                                }
                            }
                        }.padding(vertical = 8.dp),
                        fontSize = 13.sp,
                    )
                }
            }
        }
        return
    }
    SoftPanel {
        Text(path.substringAfterLast('/'), fontWeight = FontWeight.Bold)
        OutlinedTextField(
            code, { code = it }, Modifier.fillMaxWidth().heightIn(max = 420.dp),
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
        )
        OutlinedTextField(note, { note = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Kya badla? (users ko dikhega)") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    sendToTest(mapOf(path to code), note.trim().let { if (it.isEmpty()) "" else "• $it" }) { path = "" }
                },
                enabled = !busy && code != original,
            ) { Text("Test ke liye bhejo") }
            TextButton(onClick = { code = original }, enabled = code != original) { Text("Wapas") }
            TextButton(onClick = { path = "" }) { Text("Band karo") }
        }
    }
}

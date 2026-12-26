package com.noop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.noop.data.StrengthPage

internal fun strengthDefaults(context: android.content.Context, page: StrengthPage): StrengthPage {
    val prefs = context.getSharedPreferences("noop-strength-rest", 0)
    val key = page.catalogId?.let { "catalog:$it" } ?: "local:${page.name}"
    val category = prefs.getString("category:$key", "").orEmpty()
    return page.copy(
        category = category,
        defaultRest = prefs.getInt("duration:$category", 90),
        rest = if (prefs.contains("rest:$key")) prefs.getInt("rest:$key", 0) else page.rest,
    )
}

@Composable
internal fun StrengthRestSettings(page: StrengthPage, cancel: () -> Unit, save: (StrengthPage) -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("noop-strength-rest", 0)
    val key = page.catalogId?.let { "catalog:$it" } ?: "local:${page.name}"
    var category by remember { mutableStateOf(page.category) }
    var override by remember { mutableStateOf(page.rest?.toString().orEmpty()) }
    val durations = remember {
        mutableStateMapOf<String, String>().apply {
            for (name in listOf("", "Light", "Medium", "Heavy")) {
                put(name, prefs.getInt("duration:$name", 90).toString())
            }
        }
    }
    val valid = durations.values.all { it.toIntOrNull() in 0..86400 } &&
        (override.isEmpty() || override.toIntOrNull() in 0..86400)
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("Rest · ${page.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    override, { override = it }, label = { Text("Exercise seconds · 0 off") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                for (name in listOf("", "Light", "Medium", "Heavy")) {
                    TextButton(onClick = { category = name }) {
                        Text((if (category == name) "✓ " else "") + name.ifBlank { "General" })
                    }
                    OutlinedTextField(
                        durations.getValue(name), { durations[name] = it }, label = { Text("Seconds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val editor = prefs.edit().putString("category:$key", category)
                for ((name, value) in durations) editor.putInt("duration:$name", value.toInt())
                if (override.isEmpty()) editor.remove("rest:$key") else editor.putInt("rest:$key", override.toInt())
                editor.apply()
                save(strengthDefaults(context, page.copy(rest = override.toIntOrNull())))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}

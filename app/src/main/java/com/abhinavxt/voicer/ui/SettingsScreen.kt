package com.abhinavxt.voicer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** One line of the settings. [words] are others it can be found by. [checked] is null for what opens something. */
class Option(
    val title: String,
    val detail: String,
    val words: String = "",
    val checked: Boolean? = null,
    val onClick: () -> Unit,
)

class OptionGroup(val title: String, val options: List<Option>)

/** Those that every word of what is looked for is in; groups without any are left out. */
fun optionsFor(looked: String, groups: List<OptionGroup>): List<OptionGroup> {
    val words = looked.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return groups.map { group ->
        OptionGroup(group.title, group.options.filter { option ->
            words.all { "${group.title} ${option.title} ${option.detail} ${option.words}".contains(it, ignoreCase = true) }
        })
    }.filter { it.options.isNotEmpty() }
}

/** All there is to be set, in one place. It takes the place of the page while it is open. */
@Composable
fun SettingsScreen(groups: List<OptionGroup>, onClose: () -> Unit) {
    var looked by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the page") }
                Text("Settings", Modifier.padding(start = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            PrivateTyping {
                OutlinedTextField(
                    looked, { looked = it }, Modifier.widthIn(max = WIDEST).fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Search settings") }, singleLine = true, shape = CircleShape,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (looked.isEmpty()) null else ({
                        IconButton({ looked = "" }) { Icon(Icons.Default.Close, "Clear the search") }
                    }),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                )
            }
            val found = optionsFor(looked, groups)
            LazyColumn(
                Modifier.widthIn(max = WIDEST).fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            ) {
                if (found.isEmpty()) item {
                    Text("Nothing found", Modifier.padding(16.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                }
                for (group in found) item(key = group.title) {
                    Text(
                        group.title, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall, color = colors.primary,
                    )
                    Column(Modifier.clip(MaterialTheme.shapes.medium).background(colors.surfaceContainer)) {
                        for ((i, option) in group.options.withIndex()) {
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            OptionRow(option)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(option: Option) {
    val press = if (option.checked == null) Modifier.clickable(onClick = option.onClick)
    else Modifier.toggleable(option.checked, role = Role.Switch) { option.onClick() }
    Row(
        Modifier.fillMaxWidth().then(press).padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(option.title, style = MaterialTheme.typography.bodyLarge)
            Text(option.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (option.checked != null) Switch(option.checked, onCheckedChange = null)
    }
}

private val WIDEST = 640.dp

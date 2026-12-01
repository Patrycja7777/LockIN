package com.example.lockin.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.lockin.LockInApplication
import com.example.lockin.data.ReminderSettings

@Composable
internal fun NotificationsDialog(
    settings: ReminderSettings, onDismiss: () -> Unit, onSave: (ReminderSettings) -> Unit,
    onAccessChanged: () -> Unit,
) {
    val context = LocalContext.current
    val reminders = (context.applicationContext as LockInApplication).reminders
    val lifecycleOwner = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(reminders.canSendNotifications()) }
    var enabled by rememberSaveable(settings) { mutableStateOf(settings.enabled && allowed) }
    var dayBefore by rememberSaveable(settings) { mutableStateOf(settings.dayBefore) }
    var weekBefore by rememberSaveable(settings) { mutableStateOf(settings.weekBefore) }
    var customEnabled by rememberSaveable(settings) { mutableStateOf(settings.customEnabled) }
    var customText by rememberSaveable(settings) { mutableStateOf(settings.customDays.toString()) }
    var blocked by rememberSaveable { mutableStateOf(settings.enabled && !allowed) }
    var waitingForSettings by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = reminders.canSendNotifications()
        enabled = allowed
        blocked = !allowed
        onAccessChanged()
    }
    DisposableEffect(lifecycleOwner, reminders) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = reminders.canSendNotifications()
                if (waitingForSettings) {
                    enabled = allowed
                    blocked = !allowed
                    waitingForSettings = false
                } else if (enabled && !allowed) {
                    enabled = false
                    blocked = true
                }
                onAccessChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun toggleNotifications(requested: Boolean) {
        if (!requested) {
            enabled = false
            blocked = false
        } else {
            allowed = reminders.canSendNotifications()
            when {
                allowed -> { enabled = true; blocked = false }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> { enabled = false; blocked = true }
            }
        }
    }

    val customDays = customText.toIntOrNull()?.takeIf { it > 0 }
    val hasSelection = dayBefore || weekBefore || customEnabled
    val valid = !enabled || (allowed && hasSelection && (!customEnabled || customDays != null))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Powiadomienia") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("notifications-switch")
                        .toggleable(value = enabled, role = Role.Switch, onValueChange = ::toggleNotifications),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Wysyłaj przypomnienia")
                        Text(if (enabled) "Włączone" else "Wyłączone", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = enabled, onCheckedChange = null)
                }
                if (blocked) {
                    Text("Telefon blokuje powiadomienia. Zezwól na nie w ustawieniach aplikacji.", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        } else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        waitingForSettings = true
                        try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        catch (_: ActivityNotFoundException) { waitingForSettings = false }
                    }) { Text("Otwórz ustawienia telefonu") }
                }
                if (enabled) {
                    HorizontalDivider()
                    Text("Przypomnij przed terminem kursu:", style = MaterialTheme.typography.labelLarge)
                    ReminderOption("1 dzień wcześniej", dayBefore) { dayBefore = it }
                    ReminderOption("Tydzień wcześniej", weekBefore) { weekBefore = it }
                    ReminderOption("X dni wcześniej", customEnabled) { customEnabled = it }
                    if (customEnabled) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { value -> customText = value.filter { it in '0'..'9' }.take(10) },
                            label = { Text("Liczba dni") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = customDays == null,
                            supportingText = { if (customDays == null) Text("Wpisz liczbę dni większą od zera.") },
                            modifier = Modifier.fillMaxWidth().testTag("notification-custom-days"),
                        )
                    }
                    if (!hasSelection) Text("Wybierz przynajmniej jeden termin przypomnienia.", color = MaterialTheme.colorScheme.error)
                    Text(
                        "Możesz wybrać kilka terminów. Przypomnienia przychodzą około 09:00 według czasu telefonu, dla kursów nieukończonych i niezarchiwizowanych.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(ReminderSettings(enabled, dayBefore, weekBefore, customEnabled, customDays ?: settings.customDays))
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun ReminderOption(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(title, Modifier.weight(1f))
    }
}

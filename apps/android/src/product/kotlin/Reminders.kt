package com.aqua_ix.youbimiku

import android.Manifest
import android.app.*
import android.content.*
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.*
import companion.ui.NotificationSetting
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.selection.selectable
import kotlin.random.Random
import companion.ui.TutorialOffer
import companion.ui.TutorialStep
import java.util.Calendar

private const val CHANNEL = "character_messages"
private const val ALARM = "com.aqua_ix.youbimiku.REMINDER"
private const val NOTICE = 71
private val Context.options get() = getSharedPreferences("reminders", Context.MODE_PRIVATE)
private val Context.manager get() = getSystemService(NotificationManager::class.java)!!
private val Context.allowed get() = manager.areNotificationsEnabled() &&
    (Build.VERSION.SDK_INT < 26 || manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)

internal enum class Frequency(val range: IntRange) {
    LOW(1..2), NORMAL(2..3), HIGH(3..5);

    fun dailyCount(day: Calendar, seed: Long) = range.random(Random(seed xor day.dayKey().toLong()))
}

private val Context.reminderSeed: Long
    get() {
        val prefs = options
        if (prefs.contains("seed")) return prefs.getLong("seed", 0)
        return Random.nextLong().also { prefs.edit().putLong("seed", it).apply() }
    }

private const val MIN_GAP = 2 * 60 * 60 * 1000L
private fun Calendar.dayKey() = get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR)
private fun Context.delivered(now: Calendar) =
    if (options.getInt("deliveryDay", 0) == now.dayKey()) options.getInt("delivered", 0) else 0

private val Context.frequency get() = Frequency.entries.firstOrNull {
    it.name == options.getString("frequency", null)
} ?: Frequency.NORMAL

internal fun nextReminder(
    now: Calendar, frequency: Frequency, lastSent: Long, delivered: Int, seed: Long, random: Random = Random.Default
): Long {
    val day = now.clone() as Calendar
    day.set(Calendar.MINUTE, 0)
    day.set(Calendar.SECOND, 0)
    day.set(Calendar.MILLISECOND, 0)
    val earliest = maxOf(now.timeInMillis + 60000L, lastSent + MIN_GAP)
    while (true) {
        day.set(Calendar.HOUR_OF_DAY, 8)
        val start = maxOf(day.timeInMillis, earliest)
        day.set(Calendar.HOUR_OF_DAY, 20)
        val end = day.timeInMillis
        val remaining = frequency.dailyCount(day, seed) - if (day.dayKey() == now.dayKey()) delivered else 0
        if (remaining > 0 && start < end) {
            // Pick the earliest of random times, reserving room for later deliveries.
            val slots = minOf(remaining, 1 + ((end - start - 1) / MIN_GAP).toInt())
            return (1..slots).minOf { random.nextLong(start, end - (slots - 1) * MIN_GAP) }
        }
        day.add(Calendar.DATE, 1)
    }
}

private fun Context.schedule() {
    val alarm = getSystemService(AlarmManager::class.java)!!
    val pending = PendingIntent.getBroadcast(this, NOTICE, Intent(this, ReminderReceiver::class.java).setAction(ALARM),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    if (options.getBoolean("enabled", false)) {
        val now = Calendar.getInstance()
        val next = nextReminder(now, frequency, options.getLong("lastSent", 0), delivered(now), reminderSeed)
        options.edit().putLong("scheduled", next).apply()
        alarm.set(AlarmManager.RTC_WAKEUP, next, pending)
    } else {
        alarm.cancel(pending)
        manager.cancel(NOTICE)
    }
}

internal fun Context.currentSinger(): Singer {
    val id = getSharedPreferences("cast", Context.MODE_PRIVATE).getString("selected", null)
    return Singer.entries.firstOrNull { it.id == id } ?: Singer.MIKU
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent): Unit = with(context) {
        if (!options.getBoolean("enabled", false)) return
        val now = Calendar.getInstance()
        val late = now.timeInMillis - options.getLong("scheduled", 0)
        if (intent.action != ALARM || !allowed || delivered(now) >= frequency.dailyCount(now, reminderSeed) ||
            now.timeInMillis - options.getLong("lastSent", 0) < MIN_GAP || late !in 0L until 3600000L ||
            now.get(Calendar.HOUR_OF_DAY) !in 8..20) {
            schedule()
            return
        }
        val character = currentSinger()
        val open = PendingIntent.getActivity(this, NOTICE,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT))
        val notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_message)
            .setContentTitle(getString(character.title)).setContentText(character.pickGreeting(this, now.get(Calendar.HOUR_OF_DAY)))
            .setContentIntent(open).setAutoCancel(true).build()
        try {
            manager.notify(NOTICE, notification)
            options.edit().putLong("lastSent", now.timeInMillis)
                .putInt("deliveryDay", now.dayKey()).putInt("delivered", delivered(now) + 1).apply()
        } catch (_: SecurityException) { /* Permission revoked during delivery. */ }
        finally { schedule() }
    }
}

@Composable
internal fun rememberReminders(): Reminders {
    val activity = LocalContext.current as MainActivity
    val options = activity.options
    fun enabled() = options.getBoolean("enabled", false) && activity.allowed
    var checked by remember { mutableStateOf(enabled()) }
    fun save(value: Boolean) {
        options.edit().putBoolean("enabled", value).apply()
        activity.schedule()
        checked = enabled()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { save(it) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) checked = enabled()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    fun enable() {
        if (activity.allowed) save(true)
        else if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED && (!options.getBoolean("asked", false) ||
            activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            options.edit().putBoolean("asked", true).apply()
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            save(true)
            val settings = if (Build.VERSION.SDK_INT >= 26)
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
            else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + activity.packageName))
            activity.startActivity(settings)
        }
    }
    var frequency by remember { mutableStateOf(activity.frequency) }
    val labels = stringArrayResource(R.array.reminder_frequencies)
    val title = stringResource(R.string.reminders)
    val offer = TutorialOffer(TutorialStep(title, stringResource(R.string.reminder_intro)),
        stringResource(R.string.reminder_enable), ::enable)
    val setting = NotificationSetting(stringResource(R.string.notification_title),
        if (checked) labels[frequency.ordinal] else stringResource(R.string.reminder_off)) {
        Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch) { if (it) enable() else save(false) }
            .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked, null)
        }
        HorizontalDivider()
        Text(stringResource(R.string.reminder_frequency), style = MaterialTheme.typography.titleSmall)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Frequency.entries.forEach { choice ->
                val selected = choice == frequency
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Row(Modifier.heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton) {
                        if (!selected) {
                            frequency = choice
                            options.edit().putString("frequency", choice.name).apply()
                            activity.schedule()
                        }
                    }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(labels[choice.ordinal], Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.reminder_daily_estimate, choice.range.first, choice.range.last),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    return Reminders(offer, setting)
}

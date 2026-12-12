package com.retro.minimallauncher

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Locale

internal data class LaunchableApp(
    val label: String,
    val packageName: String,
    val className: String
)

internal data class PhoneContact(
    val id: Long,
    val name: String,
    val numbers: List<String>
)

internal data class RecentCall(
    val id: Long,
    val name: String?,
    val number: String,
    val type: Int,
    val timestamp: Long
)

@Composable
internal fun rememberLaunchableApps(context: Context): List<LaunchableApp> {
    val appContext = context.applicationContext
    var apps by remember { mutableStateOf(loadLaunchableApps(appContext)) }

    DisposableEffect(appContext) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                apps = loadLaunchableApps(appContext)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }

        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    return apps
}

@Composable
internal fun rememberPhoneContacts(context: Context, enabled: Boolean): List<PhoneContact> {
    val appContext = context.applicationContext
    var contacts by remember { mutableStateOf(if (enabled) loadPhoneContacts(appContext) else emptyList()) }

    LaunchedEffect(enabled) {
        contacts = if (enabled) loadPhoneContacts(appContext) else emptyList()
    }

    DisposableEffect(appContext, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                contacts = loadPhoneContacts(appContext)
            }
        }
        val registered = runCatching {
            appContext.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                observer
            )
        }.isSuccess
        onDispose {
            if (registered) appContext.contentResolver.unregisterContentObserver(observer)
        }
    }

    return contacts
}

@Composable
internal fun rememberRecentCalls(context: Context, enabled: Boolean): List<RecentCall> {
    val appContext = context.applicationContext
    var calls by remember { mutableStateOf(if (enabled) loadRecentCalls(appContext) else emptyList()) }

    LaunchedEffect(enabled) {
        calls = if (enabled) loadRecentCalls(appContext) else emptyList()
    }

    DisposableEffect(appContext, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                calls = loadRecentCalls(appContext)
            }
        }
        val registered = runCatching {
            appContext.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        }.isSuccess
        onDispose {
            if (registered) appContext.contentResolver.unregisterContentObserver(observer)
        }
    }

    return calls
}

private fun loadRecentCalls(context: Context): List<RecentCall> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) !=
        PackageManager.PERMISSION_GRANTED
    ) return emptyList()

    val calls = mutableListOf<RecentCall>()
    val projection = arrayOf(
        CallLog.Calls._ID,
        CallLog.Calls.CACHED_NAME,
        CallLog.Calls.NUMBER,
        CallLog.Calls.TYPE,
        CallLog.Calls.DATE
    )

    runCatching {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
            val numberIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val typeIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val dateIndex = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)

            while (cursor.moveToNext() && calls.size < 20) {
                val number = cursor.getString(numberIndex)?.trim().orEmpty()
                if (number.isBlank()) continue
                calls += RecentCall(
                    id = cursor.getLong(idIndex),
                    name = cursor.getString(nameIndex)?.trim(),
                    number = number,
                    type = cursor.getInt(typeIndex),
                    timestamp = cursor.getLong(dateIndex)
                )
            }
        }
    }
    return calls
}

private fun loadLaunchableApps(context: Context): List<LaunchableApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .asSequence()
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            LaunchableApp(
                label = it.loadLabel(context.packageManager).toString(),
                packageName = it.activityInfo.packageName,
                className = it.activityInfo.name
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
        .toList()
}

private fun loadPhoneContacts(context: Context): List<PhoneContact> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
        PackageManager.PERMISSION_GRANTED
    ) return emptyList()

    data class MutableContact(
        val id: Long,
        var name: String,
        val numbers: MutableList<String>
    )

    val grouped = linkedMapOf<Long, MutableContact>()
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )

    runCatching {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val name = cursor.getString(nameIndex)?.trim().orEmpty().ifBlank { "Unnamed" }
                val number = cursor.getString(numberIndex)?.trim().orEmpty()
                if (number.isBlank()) continue

                val contact = grouped.getOrPut(id) {
                    MutableContact(id, name, mutableListOf())
                }
                contact.name = name
                if (number !in contact.numbers) contact.numbers += number
            }
        }
    }

    return grouped.values
        .map { PhoneContact(it.id, it.name, it.numbers.toList()) }
        .sortedBy { it.name.lowercase(Locale.getDefault()) }
}

internal fun defaultSelectedPackages(apps: List<LaunchableApp>): Set<String> {
    val wanted = setOf("phone", "messages", "camera", "maps", "calendar", "authenticator")
    val matches = apps.filter { app ->
        app.label.trim().lowercase(Locale.ROOT) in wanted
    }
    return matches
        .map { it.packageName }
        .toSet()
}

internal fun contactMatchesSearch(contact: PhoneContact, query: String): Boolean {
    if (query.isEmpty()) return true
    val words = contact.name.uppercase(Locale.ROOT).split(Regex("[^A-Z0-9]+")).filter(String::isNotEmpty)
    val encodedWords = words.map { word -> word.mapNotNull(::letterToT9Digit).joinToString("") }
    return encodedWords.any { it.startsWith(query) } ||
        encodedWords.joinToString("").startsWith(query) ||
        contact.numbers.any { it.filter(Char::isDigit).contains(query) }
}

private fun letterToT9Digit(char: Char): Char? = when (char) {
    in 'A'..'C' -> '2'
    in 'D'..'F' -> '3'
    in 'G'..'I' -> '4'
    in 'J'..'L' -> '5'
    in 'M'..'O' -> '6'
    in 'P'..'S' -> '7'
    in 'T'..'V' -> '8'
    in 'W'..'Z' -> '9'
    in '0'..'9' -> char
    else -> null
}

internal fun launchApp(context: Context, app: LaunchableApp) {
    runCatching {
        val intent = Intent()
            .setClassName(app.packageName, app.className)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.recoverCatching {
        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
            context.startActivity(it)
        }
    }
}

internal fun placeCallDirectly(context: Context, number: String) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) !=
        PackageManager.PERMISSION_GRANTED
    ) return

    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

internal fun requestDeviceAdmin(context: Context) {
    val admin = ComponentName(context, LockDeviceAdminReceiver::class.java)
    val manager = context.getSystemService(DevicePolicyManager::class.java)
    if (manager.isAdminActive(admin)) return

    runCatching {
        context.startActivity(
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Allow Retro Minimal Launcher to lock the screen when you double-tap empty launcher space."
                )
            }
        )
    }
}

internal fun lockScreenOrRequestAdmin(context: Context) {
    val admin = ComponentName(context, LockDeviceAdminReceiver::class.java)
    val manager = context.getSystemService(DevicePolicyManager::class.java)
    if (manager.isAdminActive(admin)) {
        runCatching { manager.lockNow() }
    } else {
        requestDeviceAdmin(context)
    }
}

internal fun launchMessage(context: Context, number: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")))
    }
}

internal fun launchHomeSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
}

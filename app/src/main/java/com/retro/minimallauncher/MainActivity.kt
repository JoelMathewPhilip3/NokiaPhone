package com.retro.minimallauncher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private var homeRequests by mutableIntStateOf(0)
    private var started by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent { MaterialTheme { Launcher(homeRequests, started) } }
    }

    override fun onStart() {
        super.onStart()
        started = true
    }

    override fun onStop() {
        started = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homeRequests++
    }
}

private enum class Screen { HOME, MENU, DIAL, RECENTS, CONTACTS, CONTACT, SETTINGS, SHORTCUTS, ASSIGN, ORDER, GAME }

private const val PREFS = "retro_launcher_prefs"
private const val KEY_SELECTED = "selected_packages"
private const val KEY_HAPTICS = "haptics"

@Composable
private fun Launcher(homeRequests: Int, started: Boolean) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var dialOrigin by rememberSaveable { mutableStateOf(Screen.HOME) }
    var dialNumber by rememberSaveable { mutableStateOf("") }
    var contactQuery by rememberSaveable { mutableStateOf("") }
    var contactId by rememberSaveable { mutableStateOf<Long?>(null) }
    var highlightedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCall by rememberSaveable { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var shortcutKey by rememberSaveable { mutableStateOf("2") }
    val settings = remember(revision) { prefs.all.toMap() }
    val sounds = settings["sounds"] == true
    val order = (settings["menu_order"] as? String).orEmpty().split("|")
    var haptics by remember { mutableStateOf(prefs.getBoolean(KEY_HAPTICS, false)) }
    var savedPackages by remember { mutableStateOf(prefs.getStringSet(KEY_SELECTED, null)?.toSet()) }
    val apps = rememberLaunchableApps(context)
    val defaultPackages = remember(apps) { defaultSelectedPackages(apps) }
    val selectedPackages = savedPackages ?: defaultPackages
    LaunchedEffect(prefs) {
        if (prefs.contains("theme")) prefs.edit().remove("theme").apply()
    }

    fun refresh() { revision++; RetroClockWidget.refresh(context) }
    fun save(key: String, value: String) { prefs.edit().putString(key, value).apply(); refresh() }
    fun toggle(key: String) { prefs.edit().putBoolean(key, prefs.getBoolean(key, false).not()).apply(); refresh() }
    val exportPrefs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { (context.contentResolver.openOutputStream(uri) ?: error("No file")).bufferedWriter().use { it.write(RetroExtras.export(prefs)) } }.onSuccess { RetroExtras.toast(context, "Backup saved") }.onFailure { RetroExtras.toast(context, "Backup failed") }
    }
    val importPrefs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { val data = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("No file"); RetroExtras.restore(prefs, data) }.onSuccess { haptics = prefs.getBoolean(KEY_HAPTICS, false); savedPackages = prefs.getStringSet(KEY_SELECTED, null)?.toSet(); refresh(); RetroExtras.toast(context, "Backup restored") }.onFailure { RetroExtras.toast(context, "Invalid backup") }
    }
    fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    var contactsAllowed by remember { mutableStateOf(granted(Manifest.permission.READ_CONTACTS)) }
    var recentsAllowed by remember { mutableStateOf(granted(Manifest.permission.READ_CALL_LOG)) }
    LaunchedEffect(started) {
        if (started) {
            contactsAllowed = granted(Manifest.permission.READ_CONTACTS)
            recentsAllowed = granted(Manifest.permission.READ_CALL_LOG)
        }
    }

    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) RetroExtras.torch(context) }
    val askForContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        contactsAllowed = it
    }
    val askForRecents = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        recentsAllowed = it
    }
    val askToCall = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        val number = pendingCall
        pendingCall = null
        if (allowed && number != null) placeCallDirectly(context, number)
    }

    fun show(destination: Screen) {
        if (screen != destination) {
            screen = destination
            highlightedKey = null
        }
    }

    fun home() {
        show(Screen.HOME)
        dialNumber = ""
        contactQuery = ""
        contactId = null
    }

    LaunchedEffect(homeRequests) {
        if (homeRequests > 0) home()
    }

    fun call(number: String) {
        if (number.none(Char::isDigit)) return
        if (granted(Manifest.permission.CALL_PHONE)) {
            placeCallDirectly(context, number)
        } else {
            pendingCall = number
            askToCall.launch(Manifest.permission.CALL_PHONE)
        }
    }

    fun openContacts() {
        contactQuery = ""
        show(Screen.CONTACTS)
        if (!contactsAllowed) askForContacts.launch(Manifest.permission.READ_CONTACTS)
    }

    fun openRecents() {
        show(Screen.RECENTS)
        if (!recentsAllowed) askForRecents.launch(Manifest.permission.READ_CALL_LOG)
    }

    fun startDial(number: String, origin: Screen = Screen.HOME) {
        dialNumber = number
        dialOrigin = origin
        show(Screen.DIAL)
    }

    fun back() {
        when (screen) {
            Screen.HOME -> Unit
            Screen.MENU, Screen.RECENTS -> home()
            Screen.DIAL -> if (dialOrigin == Screen.HOME) home() else show(dialOrigin)
            Screen.SETTINGS -> show(Screen.MENU)
            Screen.SHORTCUTS, Screen.ORDER -> show(Screen.SETTINGS)
            Screen.ASSIGN -> show(Screen.SHORTCUTS)
            Screen.GAME -> show(Screen.MENU)
            Screen.CONTACT -> show(Screen.CONTACTS)
            Screen.CONTACTS -> home()
        }
    }

    BackHandler(enabled = screen != Screen.HOME, onBack = ::back)

    val contacts = rememberPhoneContacts(
        context,
        contactsAllowed && (screen == Screen.CONTACTS || screen == Screen.CONTACT || screen == Screen.ASSIGN)
    )
    val recents = rememberRecentCalls(context, recentsAllowed && screen == Screen.RECENTS)
    val callDateFormat = remember { DateTimeFormatter.ofPattern("MMM d, h:mm a") }

    val orderedApps = apps.filter { it.packageName in selectedPackages }.sortedBy { order.indexOf(it.packageName).let { index -> if (index < 0) Int.MAX_VALUE else index } }
    fun hold(digit: String) {
        when (digit) {
            "*" -> if (granted(Manifest.permission.CAMERA)) RetroExtras.torch(context) else askCamera.launch(Manifest.permission.CAMERA)
            "#" -> RetroExtras.silent(context)
            else -> {
                val action = prefs.getString("shortcut_$digit", "").orEmpty()
                when {
                    action.startsWith("app:") -> apps.firstOrNull { it.packageName == action.removePrefix("app:") }?.let { launchApp(context, it) } ?: RetroExtras.toast(context, "App unavailable")
                    action.startsWith("tel:") -> call(action.removePrefix("tel:"))
                    else -> { shortcutKey = digit; show(Screen.ASSIGN) }
                }
            }
        }
    }
    val rows = when (screen) {
        Screen.MENU -> {
            orderedApps.map { app ->
                LcdRow(app.packageName, app.label) { launchApp(context, app) }
            } + LcdRow("snake", "Snake") { show(Screen.GAME) } + LcdRow("settings", "Retro Settings") { show(Screen.SETTINGS) }
        }

        Screen.CONTACTS -> remember(contacts, contactQuery, contactsAllowed) {
            if (!contactsAllowed) {
                listOf(LcdRow("permission", "Allow contacts access") {
                    askForContacts.launch(Manifest.permission.READ_CONTACTS)
                })
            } else {
                contacts.filter { contactMatchesSearch(it, contactQuery) }.map { contact ->
                    LcdRow(contact.id.toString(), contact.name) {
                        contactId = contact.id
                        show(Screen.CONTACT)
                    }
                }
            }
        }

        Screen.CONTACT -> remember(contacts, contactId) {
            contacts.firstOrNull { it.id == contactId }?.numbers.orEmpty().map { number ->
                LcdRow(number, number, callNumber = number) { call(number) }
            }
        }

        Screen.RECENTS -> remember(recents, recentsAllowed) {
            if (!recentsAllowed) {
                listOf(LcdRow("permission", "Allow call history access") {
                    askForRecents.launch(Manifest.permission.READ_CALL_LOG)
                })
            } else {
                recents.map { recent ->
                    val type = when (recent.type) {
                        CallLog.Calls.MISSED_TYPE -> "Missed"
                        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                        CallLog.Calls.INCOMING_TYPE -> "Incoming"
                        CallLog.Calls.REJECTED_TYPE -> "Rejected"
                        else -> "Call"
                    }
                    val date = Instant.ofEpochMilli(recent.timestamp).atZone(ZoneId.systemDefault())
                    LcdRow(
                        recent.id.toString(),
                        recent.name?.ifBlank { recent.number } ?: recent.number,
                        "$type · ${date.format(callDateFormat)}",
                        callNumber = recent.number
                    ) { startDial(recent.number, Screen.RECENTS) }
                }
            }
        }

        Screen.SETTINGS -> {
            val labelCounts = apps.groupingBy { it.label }.eachCount()
            listOf(
                LcdRow("shortcuts", "Speed dial / app shortcuts") { show(Screen.SHORTCUTS) },
                LcdRow("order", "Reorder menu") { show(Screen.ORDER) },
                LcdRow("sounds", "Keypad sounds", checked = sounds) { toggle("sounds") },
                LcdRow("widget", "Widget mode: ${settings["widget_mode"] ?: "Clock only"}") { save("widget_mode", RetroExtras.next(settings["widget_mode"] as? String ?: "Clock only", listOf("Clock only", "Clock & date", "Classic display"))) },
                LcdRow("size", "Clock size: ${settings["clock_size"] ?: "Normal"}") { save("clock_size", RetroExtras.next(settings["clock_size"] as? String ?: "Normal", listOf("Normal", "Large", "Small"))) },
                LcdRow("font", "Clock font: ${settings["clock_font"] ?: "Pixel"}") { save("clock_font", RetroExtras.next(settings["clock_font"] as? String ?: "Pixel", listOf("Pixel", "Standard"))) },
                LcdRow("color", "Clock color: ${settings["clock_color"] ?: "White"}") { save("clock_color", RetroExtras.next(settings["clock_color"] as? String ?: "White", listOf("White", "Green", "Amber"))) },
                LcdRow("battery", "Battery percentage", checked = settings["battery"] == true) { toggle("battery") },
                LcdRow("notifications", "Notification indicators", checked = settings["indicators"] == true) { toggle("indicators"); if (prefs.getBoolean("indicators", false)) context.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                LcdRow("backup", "Export settings backup") { exportPrefs.launch("retro-settings.json") },
                LcdRow("restore", "Restore settings backup") { importPrefs.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                LcdRow("set-home", "Android Home settings") { launchHomeSettings(context) },
                LcdRow("lock", "Set up double-tap lock") { requestDeviceAdmin(context) },
                LcdRow("haptics", "Key haptics", checked = haptics) {
                    haptics = !haptics
                    prefs.edit().putBoolean(KEY_HAPTICS, haptics).apply()
                }
            ) + apps.map { app ->
                LcdRow(
                    app.packageName,
                    app.label,
                    detail = app.packageName.takeIf { labelCounts.getOrDefault(app.label, 0) > 1 },
                    checked = app.packageName in selectedPackages
                ) {
                    val current = savedPackages ?: selectedPackages
                    val updated = if (app.packageName in current) current - app.packageName
                    else current + app.packageName
                    savedPackages = updated
                    prefs.edit().putStringSet(KEY_SELECTED, updated).apply()
                }
            }
        }

        Screen.SHORTCUTS -> (2..9).map { n ->
            val value = settings["shortcut_$n"] as? String ?: ""
            val label = if (value.startsWith("app:")) apps.firstOrNull { it.packageName == value.removePrefix("app:") }?.label ?: "Unavailable app" else value.removePrefix("tel:").ifBlank { "Not assigned" }
            LcdRow("shortcut$n", "$n: $label") { shortcutKey = n.toString(); show(Screen.ASSIGN) }
        }
        Screen.ASSIGN -> listOf(LcdRow("clear", "Clear shortcut") { save("shortcut_$shortcutKey", ""); show(Screen.SHORTCUTS) }, LcdRow("contacts", "Allow / load contacts") { if (!contactsAllowed) askForContacts.launch(Manifest.permission.READ_CONTACTS) }) + contacts.flatMap { contact -> contact.numbers.mapIndexed { index, number -> LcdRow("contact${contact.id}:$index", "Call ${contact.name}", number) { save("shortcut_$shortcutKey", "tel:$number"); show(Screen.SHORTCUTS) } } } + apps.map { app -> LcdRow(app.packageName, "Open ${app.label}") { save("shortcut_$shortcutKey", "app:${app.packageName}"); show(Screen.SHORTCUTS) } }
        Screen.ORDER -> orderedApps.mapIndexed { index, app -> LcdRow(app.packageName, "${index+1}. ${app.label}", "Select to move up") { if (index > 0) { val items = orderedApps.map { it.packageName }.toMutableList(); java.util.Collections.swap(items, index, index-1); save("menu_order", items.joinToString("|")); highlightedKey = app.packageName } } }
        Screen.HOME, Screen.DIAL, Screen.GAME -> emptyList()
    }

    fun currentIndex(): Int = rows.indexOfFirst { it.key == highlightedKey }.coerceAtLeast(0)
    val selectedIndex = currentIndex()
    val current = rows.getOrNull(selectedIndex)

    fun move(delta: Int) {
        val target = rows.getOrNull(currentIndex() + delta) ?: return
        highlightedKey = target.key
    }

    fun numberKey(digit: String) {
        when (screen) {
            Screen.HOME -> startDial(digit)
            Screen.DIAL -> if (dialNumber.length < 40) dialNumber += digit
            Screen.CONTACTS -> if (contactsAllowed && digit.all(Char::isDigit) && contactQuery.length < 16) {
                contactQuery += digit
                highlightedKey = null
            }
            else -> Unit
        }
    }

    val left = when (screen) {
        Screen.HOME -> KeyAction("Menu") { show(Screen.MENU) }
        Screen.DIAL -> KeyAction("Call") { call(dialNumber) }.takeIf { dialNumber.any(Char::isDigit) }
        Screen.CONTACT -> current?.callNumber?.let { number ->
            KeyAction("Message") { launchMessage(context, number) }
        }
        else -> current?.let { KeyAction(if (screen == Screen.SETTINGS) "Change" else "Open", it.open) }
    }
    val right = when {
        screen == Screen.HOME -> KeyAction("Contacts", ::openContacts)
        screen == Screen.DIAL && dialNumber.isNotEmpty() ->
            KeyAction("Erase") { dialNumber = dialNumber.dropLast(1) }
        screen == Screen.CONTACTS && contactQuery.isNotEmpty() -> KeyAction("Clear") {
            contactQuery = ""
            highlightedKey = null
        }
        else -> KeyAction("Back", ::back)
    }
    val callAction: (() -> Unit)? = when (screen) {
        Screen.HOME -> ::openRecents
        Screen.DIAL -> if (dialNumber.any(Char::isDigit)) ({ call(dialNumber) }) else null
        Screen.CONTACT, Screen.RECENTS -> current?.callNumber?.let { number -> { call(number) } }
        else -> null
    }

    if (screen == Screen.GAME) { SnakeScreen(started) { show(Screen.MENU) }; return }
    Handset(
        left = left,
        right = right,
        haptics = haptics,
        sounds = sounds,
        onHoldNumber = if (screen == Screen.HOME) ::hold else null,
        onCall = callAction,
        onEnd = ::home,
        onLock = { lockScreenOrRequestAdmin(context) },
        onMove = if (rows.isNotEmpty()) ({ delta -> move(delta) }) else null,
        onSelect = when {
            rows.isNotEmpty() -> ({ rows[currentIndex()].open() })
            screen == Screen.HOME -> left?.press
            else -> null
        },
        onNumber = if (screen == Screen.HOME || screen == Screen.DIAL ||
            (screen == Screen.CONTACTS && contactsAllowed)
        ) ::numberKey else null,
        acceptSymbols = screen != Screen.CONTACTS,
        onHoldZero = if (screen == Screen.HOME || (screen == Screen.DIAL && dialNumber.isEmpty())) {
            { numberKey("+") }
        } else null
    ) {
        key(screen) {
            when (screen) {
                Screen.HOME -> HomeDisplay(started, settings)
                Screen.DIAL -> DialDisplay(dialNumber)
                else -> {
                    val title = when (screen) {
                        Screen.MENU -> "MENU"
                        Screen.CONTACTS -> "CONTACTS"
                        Screen.CONTACT -> contacts.firstOrNull { it.id == contactId }?.name ?: "CONTACT"
                        Screen.RECENTS -> "RECENTS"
                        Screen.SETTINGS -> "RETRO SETTINGS"
                        Screen.SHORTCUTS -> "SHORTCUTS"
                        Screen.ASSIGN -> "ASSIGN KEY $shortcutKey"
                        Screen.ORDER -> "MENU ORDER"
                        else -> ""
                    }
                    ListDisplay(
                        title = title,
                        subtitle = when (screen) {
                            Screen.CONTACTS -> if (contactsAllowed) {
                                if (contactQuery.isEmpty()) "T9 search" else "T9  $contactQuery"
                            } else null
                            Screen.SETTINGS -> "Visible apps · ${apps.count { it.packageName in selectedPackages }}"
                            else -> null
                        },
                        rows = rows,
                        selectedIndex = selectedIndex,
                        emptyMessage = when (screen) {
                            Screen.RECENTS -> "No recent calls"
                            Screen.CONTACTS -> if (contactQuery.isEmpty()) "No contacts" else "No matches"
                            Screen.CONTACT -> "Contact unavailable"
                            else -> ""
                        },
                        onOpen = { row ->
                            highlightedKey = row.key
                            row.open()
                        }
                    )
                }
            }
        }
    }
}

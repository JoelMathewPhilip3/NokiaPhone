package com.retro.minimallauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class KeyAction(val label: String, val press: () -> Unit)

internal data class LcdRow(
    val key: String,
    val title: String,
    val detail: String? = null,
    val checked: Boolean? = null,
    val callNumber: String? = null,
    val open: () -> Unit
)

private val Backdrop = Color(0xFF101319)
private val SystemBarBezel = Color(0xFF141E35)
private val ShellBlue = Brush.horizontalGradient(
    0f to Color(0xFF0B1B57),
    0.05f to Color(0xFF385CB5),
    0.13f to Color(0xFF172D78),
    0.87f to Color(0xFF172D78),
    0.95f to Color(0xFF385CB5),
    1f to Color(0xFF0B1B57)
)
private val Faceplate = Brush.verticalGradient(
    0f to Color(0xFFD9DDE0),
    0.4f to Color(0xFFADB4BB),
    1f to Color(0xFF858E99)
)
private val SilverKey = Brush.verticalGradient(
    0f to Color(0xFFFAFAF9),
    0.48f to Color(0xFFDDE1E4),
    1f to Color(0xFFB0B7BE)
)
private val LcdWhite = Color(0xFFF1F1F1)
private val LcdDim = Color(0xFFAAAAAA)
private val KeyInk = Color(0xFF171B21)
private val KeyOutline = Color(0xFF4D545D)
private val KeyShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 13.dp, bottomEnd = 13.dp)
private val ShellShape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp, bottomStart = 31.dp, bottomEnd = 31.dp)
private val FaceShape = RoundedCornerShape(topStart = 31.dp, topEnd = 31.dp, bottomStart = 23.dp, bottomEnd = 23.dp)
private val DisplayShape = RoundedCornerShape(15.dp)
private val NumberRows = listOf(
    listOf("1" to "", "2" to "ABC", "3" to "DEF"),
    listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
    listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
    listOf("*" to "", "0" to "+", "#" to "")
)

@Composable
internal fun Handset(
    left: KeyAction?,
    right: KeyAction,
    haptics: Boolean,
    sounds: Boolean = false,
    onHoldNumber: ((String) -> Unit)? = null,
    onCall: (() -> Unit)?,
    onEnd: () -> Unit,
    onLock: () -> Unit,
    onMove: ((Int) -> Unit)?,
    onSelect: (() -> Unit)?,
    onNumber: ((String) -> Unit)?,
    acceptSymbols: Boolean,
    onHoldZero: (() -> Unit)?,
    display: @Composable () -> Unit
) {
    val feedback = LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current

    fun activate(action: () -> Unit) {
        if (sounds) view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
        if (haptics) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        action()
    }

    HandsetFrame(onLock) {
        // The silver faceplate can scroll on short displays. The blue shell stays behind the system bars.
        val handsetHeight = (maxHeight - 8.dp).coerceAtLeast(642.dp)
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp)
                .height(handsetHeight)
                .clip(FaceShape)
                .background(Faceplate)
                .border(1.dp, Color(0xFFDEE2E6), FaceShape)
                .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 15.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(Modifier.width(44.dp).height(15.dp), contentAlignment = Alignment.Center) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) {
                        Box(Modifier.width(27.dp).height(2.dp).background(KeyInk, CircleShape))
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .background(Color(0xFF6B747E), DisplayShape)
                    .padding(2.dp)
                    .clip(DisplayShape)
                    .background(Color.Black)
                    .border(1.dp, Color(0xFF32363C), DisplayShape)
                    .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 3.dp)
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) { display() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (left != null) {
                        LcdText(left.label, 14, Modifier.clickable(role = Role.Button) {
                            activate(left.press)
                        }.padding(vertical = 7.dp, horizontal = 3.dp))
                    } else {
                        Box(Modifier.weight(1f))
                    }
                    LcdText(right.label, 14, Modifier.clickable(role = Role.Button) {
                        activate(right.press)
                    }.padding(vertical = 7.dp, horizontal = 3.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    MetalKey(
                        description = left?.label ?: "Left soft key",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = left?.let { { activate(it.press) } }
                    ) { SoftKeyMark() }
                    MetalKey(
                        description = "Call",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCall?.let { { activate(it) } }
                    ) { CallMark(hangUp = false) }
                }
                Rocker(
                    onMove = onMove?.let { action -> { delta -> activate { action(delta) } } },
                    onSelect = onSelect?.let { { activate(it) } }
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    MetalKey(right.label, Modifier.fillMaxWidth(), onClick = { activate(right.press) }) {
                        SoftKeyMark()
                    }
                    MetalKey("End", Modifier.fillMaxWidth(), onClick = { activate(onEnd) }) {
                        CallMark(hangUp = true)
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                NumberRows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { (number, letters) ->
                            MetalKey(
                                description = number,
                                modifier = Modifier.weight(1f),
                                onLongClick = if (number == "0") onHoldZero?.let { { activate(it) } } else if (number in listOf("2","3","4","5","6","7","8","9","*","#")) onHoldNumber?.let { { activate { it(number) } } } else null,
                                onClick = onNumber?.takeIf { acceptSymbols || number[0].isDigit() }
                                    ?.let { { activate { it(number) } } }
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LcdText(number, 19, color = KeyInk, bold = true)
                                    if (letters.isNotEmpty()) LcdText(letters, 9, color = KeyInk, bold = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandsetFrame(onLock: () -> Unit, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    val lock by rememberUpdatedState(onLock)
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Backdrop)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier.widthIn(max = 460.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 4.dp)
                .clip(ShellShape)
                .background(ShellBlue)
                .border(1.dp, Color(0xFF536DB1), ShellShape)
                .padding(horizontal = 10.dp)
                .clip(FaceShape)
                .background(SystemBarBezel)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { lock() }) },
            content = content
        )
    }
}

@Composable
private fun SoftKeyMark() {
    Box(Modifier.width(25.dp).height(3.dp).background(KeyInk, CircleShape))
}

@Composable
private fun CallMark(hangUp: Boolean) {
    val color = if (hangUp) Color(0xFF9A2327) else Color(0xFF156036)
    Canvas(Modifier.size(30.dp, 20.dp)) {
        val w = size.width
        val h = size.height
        val icon = Path().apply {
            moveTo(0.06f * w, 0.62f * h)
            cubicTo(0.11f * w, 0.22f * h, 0.89f * w, 0.22f * h, 0.94f * w, 0.62f * h)
            lineTo(0.94f * w, 0.77f * h)
            quadraticTo(0.93f * w, 0.82f * h, 0.86f * w, 0.8f * h)
            lineTo(0.72f * w, 0.76f * h)
            lineTo(0.71f * w, 0.56f * h)
            quadraticTo(0.5f * w, 0.44f * h, 0.29f * w, 0.56f * h)
            lineTo(0.28f * w, 0.76f * h)
            lineTo(0.14f * w, 0.8f * h)
            quadraticTo(0.07f * w, 0.82f * h, 0.06f * w, 0.77f * h)
            close()
        }
        rotate(if (hangUp) 0f else -32f) { drawPath(icon, color) }
    }
}

@Composable
private fun Rocker(onMove: ((Int) -> Unit)?, onSelect: (() -> Unit)?) {
    Box(
        modifier = Modifier.size(136.dp, 126.dp)
            .clip(CircleShape)
            .background(SilverKey)
            .border(2.dp, KeyOutline, CircleShape)
    ) {
        RockerArrow("▲", "Up", Modifier.align(Alignment.TopCenter).size(48.dp, 39.dp), onMove?.let { { it(-1) } })
        RockerArrow("▼", "Down", Modifier.align(Alignment.BottomCenter).size(48.dp, 39.dp), onMove?.let { { it(1) } })
        RockerArrow("◀", "Left", Modifier.align(Alignment.CenterStart).size(43.dp, 48.dp), onMove?.let { { it(-1) } })
        RockerArrow("▶", "Right", Modifier.align(Alignment.CenterEnd).size(43.dp, 48.dp), onMove?.let { { it(1) } })
        MetalKey(
            "Select", Modifier.align(Alignment.Center).size(48.dp),
            shape = CircleShape, onClick = onSelect
        ) {}
    }
}

@Composable
private fun RockerArrow(label: String, description: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Box(
        modifier = modifier
            .semantics { contentDescription = description }
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() },
        contentAlignment = Alignment.Center
    ) { LcdText(label, 16, color = KeyInk, bold = true) }
}

@Composable
private fun MetalKey(
    description: String,
    modifier: Modifier,
    shape: Shape = KeyShape,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.heightIn(min = 48.dp)
            .clip(shape)
            .background(SilverKey)
            .border(1.dp, KeyOutline, shape)
            .semantics { contentDescription = description }
            .combinedClickable(
                enabled = onClick != null,
                role = Role.Button,
                onLongClickLabel = if (onLongClick != null) "Hold key" else null,
                onLongClick = onLongClick,
                onClick = { onClick?.invoke() }
            )
            .padding(horizontal = 3.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
internal fun HomeDisplay(started: Boolean, settings: Map<String, *>) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(context, started) {
        if (!started) return@DisposableEffect onDispose {}
        now = System.currentTimeMillis()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = System.currentTimeMillis()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val dateTime = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val timeFormat = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val clock = dateTime.format(DateTimeFormatter.ofPattern(timeFormat, Locale.ROOT))
    val date = dateTime.format(DateTimeFormatter.ofPattern("EEE dd MMM", Locale.getDefault()))
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        val color = Color(RetroExtras.color(settings["clock_color"] as? String))
        val height = when(settings["clock_size"]) { "Large" -> 80; "Small" -> 45; else -> 64 }
        if (settings["battery"] == true) LcdText("Battery ${RetroExtras.battery(context)}%", 12)
        if (settings["clock_font"] == "Standard") LcdText(clock, height / 2, color = color, bold = true) else PixelClock(clock, height, color)
        val summary = NotificationSummaryStore.summary
        if (settings["indicators"] == true && summary.connected && (summary.messageCount + summary.missedCallCount > 0)) LcdText("Messages ${summary.messageCount} · Missed ${summary.missedCallCount}", 12)
        LcdText(date.uppercase(Locale.getDefault()), 16, bold = true)
    }
}

private val ClockGlyphs = mapOf(
    '0' to listOf("01110", "11011", "11011", "11011", "11011", "11011", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "11011", "00011", "00110", "01100", "11000", "11111"),
    '3' to listOf("11110", "00011", "00011", "01110", "00011", "00011", "11110"),
    '4' to listOf("00011", "00111", "01111", "11011", "11111", "00011", "00011"),
    '5' to listOf("11111", "11000", "11000", "11110", "00011", "00011", "11110"),
    '6' to listOf("01110", "11000", "11000", "11110", "11011", "11011", "01110"),
    '7' to listOf("11111", "00011", "00110", "00110", "01100", "01100", "01100"),
    '8' to listOf("01110", "11011", "11011", "01110", "11011", "11011", "01110"),
    '9' to listOf("01110", "11011", "11011", "01111", "00011", "00011", "01110"),
    ':' to listOf("00", "00", "11", "00", "11", "00", "00")
)

@Composable
private fun PixelClock(clock: String, height: Int, color: Color) {
    val glyphs = remember(clock) { clock.mapNotNull(ClockGlyphs::get) }
    val width = glyphs.sumOf { it.first().length } + glyphs.size - 1
    Canvas(
        Modifier.fillMaxWidth().height(height.dp).semantics { contentDescription = clock }
    ) {
        val pixel = minOf(size.width * 0.82f / width, size.height / 7)
        var x = (size.width - width * pixel) / 2
        val y = (size.height - 7 * pixel) / 2
        for (glyph in glyphs) {
            glyph.forEachIndexed { row, line ->
                line.forEachIndexed { column, cell ->
                    if (cell == '1') {
                        drawRect(color, Offset(x + pixel * column, y + pixel * row), Size(pixel, pixel))
                    }
                }
            }
            x += (glyph.first().length + 1) * pixel
        }
    }
}

@Composable
internal fun DialDisplay(number: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(11.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LcdText("PHONE", 13, color = LcdDim, bold = true)
        LcdText(
            number.ifEmpty { "Enter number" },
            if (number.length > 10) 20 else 28,
            maxLines = 3,
            bold = true,
            alignment = TextAlign.Center
        )
    }
}

@Composable
internal fun ListDisplay(
    title: String,
    subtitle: String?,
    rows: List<LcdRow>,
    selectedIndex: Int,
    emptyMessage: String,
    onOpen: (LcdRow) -> Unit
) {
    val state = rememberLazyListState()
    LaunchedEffect(selectedIndex, rows.size) {
        if (selectedIndex !in rows.indices) return@LaunchedEffect
        val layout = state.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        if (item == null || item.offset < layout.viewportStartOffset ||
            item.offset + item.size > layout.viewportEndOffset
        ) state.scrollToItem(selectedIndex)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LcdText(title, 20, bold = true)
        if (subtitle != null) LcdText(subtitle, 12, color = LcdDim)
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LcdText(emptyMessage, 14, color = LcdDim)
            }
        } else {
            LazyColumn(state = state, modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(rows, key = { it.key }) { row ->
                    val active = row.key == rows.getOrNull(selectedIndex)?.key
                    val ink = if (active) Color.Black else LcdWhite
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                            .background(if (active) LcdWhite else Color.Transparent)
                            .semantics {
                                selected = active
                                row.checked?.let { stateDescription = if (it) "On" else "Off" }
                            }
                            .clickable(role = Role.Button) { onOpen(row) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val marker = when (row.checked) {
                            true -> "[x]"
                            false -> "[ ]"
                            null -> if (active) "▸" else " "
                        }
                        LcdText(marker, 13, Modifier.width(if (row.checked == null) 14.dp else 26.dp), color = ink)
                        Column(Modifier.weight(1f)) {
                            LcdText(row.title, 15, color = ink, bold = active)
                            row.detail?.let { LcdText(it, 10, color = ink) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LcdText(
    label: String,
    size: Int,
    modifier: Modifier = Modifier,
    color: Color = LcdWhite,
    bold: Boolean = false,
    maxLines: Int = 1,
    alignment: TextAlign? = null
) {
    Text(
        label,
        modifier = modifier,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontSize = size.sp,
        lineHeight = (size + 4).sp,
        textAlign = alignment,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

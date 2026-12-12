package com.aibuddy.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.aibuddy.assistant.ui.Activity
import com.aibuddy.assistant.ui.BuddyCharacter

private val appIcon by lazy {
    val bytes = DesktopSession::class.java.getResourceAsStream("/buddy.png")!!.use { it.readBytes() }
    BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

fun main() = application {
    val prefs = remember { DesktopPrefs() }
    var alwaysOnTop by remember { mutableStateOf(prefs.alwaysOnTop) }
    val windowState = rememberWindowState(size = DpSize(520.dp, 760.dp), position = WindowPosition(Alignment.Center))
    var typingFocused by remember { mutableStateOf(false) }
    var sessionRef by remember { mutableStateOf<DesktopSession?>(null) }

    Window(
        onCloseRequest = {
            sessionRef?.onClose()
            exitApplication()
        },
        title = "AI Buddy",
        icon = appIcon,
        state = windowState,
        alwaysOnTop = alwaysOnTop,
        onPreviewKeyEvent = { e ->
            val s = sessionRef
            when {
                s == null || e.type != KeyEventType.KeyDown -> false
                e.key == Key.Escape -> { s.cancel(); true }
                e.key == Key.Spacebar && !typingFocused -> { s.tap(); true }
                else -> false
            }
        },
    ) {
        LaunchedEffect(sessionRef?.timerAlerts?.value) {
            if ((sessionRef?.timerAlerts?.value ?: 0) > 0) {
                window.isMinimized = false
                window.toFront()
            }
        }
        MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF7FE8B5))) {
            BuddyScreen(
                prefs = prefs,
                onSession = { sessionRef = it },
                onTypingFocus = { typingFocused = it },
                onAlwaysOnTop = { alwaysOnTop = it },
            )
        }
    }
}

@Composable
fun BuddyScreen(
    prefs: DesktopPrefs,
    onSession: (DesktopSession) -> Unit,
    onTypingFocus: (Boolean) -> Unit,
    onAlwaysOnTop: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val session = remember { DesktopSession(prefs, scope).also(onSession) }
    var showSettings by remember { mutableStateOf(prefs.apiKey.isNullOrBlank()) }
    var typed by remember { mutableStateOf("") }
    val typeFocus = remember { FocusRequester() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
            // What Buddy heard
            Text(
                session.heard,
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 28.dp, start = 24.dp, end = 24.dp),
            )

            BuddyCharacter(
                activity = session.state,
                mood = session.mood,
                micLevel = session.micLevel,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { session.tap() },
            )

            // What Buddy said
            Text(
                session.said,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 18.sp,
                lineHeight = 25.sp,
                textAlign = TextAlign.Center,
                maxLines = 7,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).widthIn(max = 640.dp),
            )
            Text(
                hint(session.state),
                color = Color.White.copy(alpha = 0.3f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            )

            // Type box
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    placeholder = { Text("Type to Buddy…", color = Color.White.copy(alpha = 0.35f)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        session.ask(typed); typed = ""
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                        focusedBorderColor = Color.White.copy(alpha = 0.4f),
                        cursorColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(typeFocus)
                        .onFocusChanged { onTypingFocus(it.isFocused) }
                        .onPreviewKeyEventEnter { session.ask(typed); typed = "" },
                )
                IconButton(onClick = { session.ask(typed); typed = "" }, enabled = typed.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White.copy(alpha = if (typed.isBlank()) 0.25f else 0.8f))
                }
            }
        }

        IconButton(onClick = { showSettings = true }, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
            Icon(Icons.Filled.Settings, "Settings", tint = Color.White.copy(alpha = 0.35f))
        }

        if (showSettings) {
            SettingsPanel(
                prefs = prefs,
                google = session.google,
                onAlwaysOnTop = onAlwaysOnTop,
                onClose = {
                    showSettings = false
                    if (!prefs.apiKey.isNullOrBlank() && session.said.contains("API key")) {
                        session.said = if (Voice.isWindows) "All set! Click me or press Space, and talk." else "All set! Type to me below."
                    }
                },
            )
        }
    }
}

private fun hint(state: Activity) = when (state) {
    Activity.IDLE -> if (Voice.isWindows) "Click Buddy or press Space to talk" else ""
    Activity.LISTENING -> "Listening… click to stop"
    Activity.THINKING -> "Thinking… Esc to cancel"
    Activity.SPEAKING -> "Click to interrupt, Esc to stop"
}

/** Enter in the type box sends (Compose desktop doesn't always fire the IME action). */
private fun Modifier.onPreviewKeyEventEnter(onEnter: () -> Unit): Modifier =
    onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
            onEnter(); true
        } else false
    }

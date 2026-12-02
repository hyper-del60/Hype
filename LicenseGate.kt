package com.mist.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.UUID

/**
 * Launcher lock: har phone ka apna request code hota hai, aur unlock code sirf usi phone par chalta hai.
 * Hisaab LicenseCore.kt mein hai; unlock code unlock-generator.html se banta hai.
 */
object LicenseGate {
    private const val PREFS = "mist_license"
    private const val KEY_UNLOCK = "unlock_code"
    private const val KEY_FALLBACK_ID = "fallback_id"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Phone ki pehchaan: ANDROID_ID (wahi signing key ke saath reinstall par bhi same rehti hai). */
    fun deviceId(c: Context): String {
        val androidId = Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID)
        if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") return androidId
        val sp = prefs(c)
        val saved = sp.getString(KEY_FALLBACK_ID, null)
        if (saved != null) return saved
        val fresh = UUID.randomUUID().toString()
        sp.edit().putString(KEY_FALLBACK_ID, fresh).apply()
        return fresh
    }

    fun requestCode(c: Context): String = LicenseCore.requestCodeFor(deviceId(c))

    /** Pehle se unlock hai? Saved code har baar dobara jaanchta hai. */
    fun isUnlocked(c: Context): Boolean {
        val saved = prefs(c).getString(KEY_UNLOCK, null) ?: return false
        return LicenseCore.isValid(requestCode(c), saved)
    }

    fun tryUnlock(c: Context, input: String): Boolean {
        if (!LicenseCore.isValid(requestCode(c), input)) return false
        prefs(c).edit().putString(KEY_UNLOCK, LicenseCore.normalize(input)).apply()
        return true
    }
}

private val LockBg = Color(0xFF0E1014)
private val LockPanel = Color(0xFF171A20)
private val LockLine = Color(0xFF2A2F37)
private val LockInk = Color(0xFFF2F3F5)
private val LockDim = Color(0xFF9AA0A8)
private val LockAccent = Color(0xFFD9D0FF)
private val LockOnAccent = Color(0xFF14102B)
private val LockError = Color(0xFFFF8A80)

private fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Mist request code", text))
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

private fun pasteText(ctx: Context): String {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount == 0) return ""
    return clip.getItemAt(0).coerceToText(ctx)?.toString().orEmpty()
}

@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val ctx = LocalContext.current
    val request = remember { LicenseCore.pretty(LicenseGate.requestCode(ctx), 4) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    fun attempt() {
        if (LicenseGate.tryUnlock(ctx, input)) {
            onUnlocked()
        } else {
            wrong = true
        }
    }

    val field = RoundedCornerShape(18.dp)

    Column(
        Modifier
            .fillMaxSize()
            .background(LockBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp)
    ) {
        Spacer(Modifier.height(64.dp))
        MistText(
            "Mist Launcher",
            style = TextStyle(color = LockInk, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(8.dp))
        MistText(
            "This launcher is locked. Send your request code to the owner, then enter the unlock code you get back.",
            style = TextStyle(color = LockDim, fontSize = 15.sp, lineHeight = 21.sp)
        )

        Spacer(Modifier.height(28.dp))
        MistText(
            "YOUR REQUEST CODE",
            style = TextStyle(color = LockDim, fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(field)
                .background(LockPanel)
                .border(1.dp, LockLine, field)
                .padding(vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            MistText(
                request,
                style = TextStyle(
                    color = LockInk,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 4.sp,
                    textAlign = TextAlign.Center
                )
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LockButton("Copy", primary = false, modifier = Modifier.weight(1f)) { copyText(ctx, request) }
            LockButton("Share", primary = false, modifier = Modifier.weight(1f)) {
                runCatching {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Mist Launcher request code: $request")
                    }
                    ctx.startActivity(
                        Intent.createChooser(send, "Share request code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }

        Spacer(Modifier.height(30.dp))
        MistText(
            "UNLOCK CODE",
            style = TextStyle(color = LockDim, fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = input,
            onValueChange = {
                input = it.take(24)
                wrong = false
            },
            singleLine = true,
            textStyle = TextStyle(color = LockInk, fontSize = 22.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(LockAccent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { attempt() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(field)
                        .background(LockPanel)
                        .border(1.dp, if (wrong) LockError else LockLine, field)
                        .padding(16.dp)
                ) {
                    if (input.isEmpty()) {
                        MistText(
                            "XXXXX-XXXXX",
                            style = TextStyle(color = LockDim, fontSize = 22.sp, letterSpacing = 3.sp)
                        )
                    }
                    inner()
                }
            }
        )
        if (wrong) {
            Spacer(Modifier.height(8.dp))
            MistText(
                "That code does not match this phone.",
                style = TextStyle(color = LockError, fontSize = 14.sp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LockButton("Paste", primary = false, modifier = Modifier.weight(1f)) {
                input = pasteText(ctx).take(24)
                wrong = false
            }
            LockButton("Unlock", primary = true, modifier = Modifier.weight(1f)) { attempt() }
        }

        // Bahar nikalne ka raasta: agar code nahi hai to user apna purana launcher wapas chun sake.
        Spacer(Modifier.height(36.dp))
        Pressable(
            onClick = {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { pressed ->
            MistText(
                "Use another launcher",
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (pressed) 0.5f else 1f)
                    .padding(vertical = 12.dp),
                style = TextStyle(color = LockDim, fontSize = 15.sp, textAlign = TextAlign.Center)
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LockButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Pressable(onClick = onClick, modifier = modifier) { pressed ->
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(if (primary) LockAccent else LockPanel)
                .border(1.dp, if (primary) LockAccent else LockLine, shape)
                .alpha(if (pressed) 0.6f else 1f),
            contentAlignment = Alignment.Center
        ) {
            MistText(
                label,
                style = TextStyle(
                    color = if (primary) LockOnAccent else LockInk,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

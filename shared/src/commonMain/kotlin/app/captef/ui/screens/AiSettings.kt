package app.captef.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.ai.AiClient
import app.captef.ai.DeepLinks
import app.captef.ai.ModelInfo
import app.captef.ai.Msg
import app.captef.ai.ProviderId
import app.captef.data.Settings
import app.captef.ui.components.*
import app.captef.ui.theme.LocalExtra
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Connect AI services. OpenRouter connects with one tap (OAuth); for the others the key page opens and,
 * once the learner has copied the new key and comes back, the key is picked up from the clipboard.
 */
@Suppress("DEPRECATION") // LocalClipboardManager: the replacement has no common way to read plain text.
@Composable
fun AiSettingsSection() {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val s = p.settings
    fun set(f: (Settings) -> Settings) = app.store.update { it.copy(settings = f(it.settings)) }

    var revision by remember { mutableIntStateOf(0) }
    val messages = remember { mutableStateMapOf<ProviderId, String>() }
    var awaiting by remember { mutableStateOf<ProviderId?>(null) }
    // Only look at the clipboard after the learner actually left for the key page and came back.
    var wentAway by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf<String?>(null) }
    fun keyOf(id: ProviderId): String { revision; return app.keys[id] }
    fun save(id: ProviderId, key: String, how: String) {
        app.keys[id] = key; revision++; messages[id] = how; test = ""
        // A newly connected service becomes the text AI if the current one has no key.
        if (app.keys[ProviderId.of(s.aiProvider) ?: ProviderId.OPENROUTER].isBlank()) set { it.copy(aiProvider = id.id) }
    }

    // OpenRouter sends the learner back to captef://auth/openrouter with a one-time code.
    LaunchedEffect(Unit) {
        DeepLinks.links.collect { url ->
            val result = app.openRouterAuth.complete(url) ?: return@collect
            DeepLinks.consumed()
            awaiting = null
            result.onSuccess { save(ProviderId.OPENROUTER, it, "✓ وصل شد. کلید ساخته و ذخیره شد.") }
                .onFailure { messages[ProviderId.OPENROUTER] = it.message ?: "خطا" }
        }
    }
    // Back from a key page: look for the new key on the clipboard.
    var returned by remember { mutableIntStateOf(0) }
    var handled by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(awaiting) {
        if (awaiting != null && wentAway) { wentAway = false; returned++ }
        val current = awaiting
        onPauseOrDispose { if (current != null) wentAway = true }
    }
    fun pickUp(id: ProviderId, text: String?): Boolean {
        val found = id.findKey(text) ?: return false
        save(id, found, "✓ کلید از حافظه‌ی کپی برداشته و ذخیره شد.")
        try { clipboard.setText(androidx.compose.ui.text.AnnotatedString("")) } catch (_: Exception) {}
        awaiting = null
        return true
    }
    fun readClip(): String? = try { clipboard.getText()?.text } catch (_: Exception) { null }
    // Android lets an app read the clipboard only once its window has focus, which comes a moment after
    // resume; asking at resume returns nothing. Wait for focus, then for the clipboard to report text
    // (hasText does not trigger iOS's paste prompt, so the prompt appears once).
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(returned, focused) {
        val id = awaiting ?: return@LaunchedEffect
        if (returned == handled || !focused) return@LaunchedEffect
        handled = returned
        var text: String? = null
        for (i in 0 until 8) {
            if (try { clipboard.hasText() } catch (_: Exception) { false }) { text = readClip(); break }
            delay(250)
        }
        if (pickUp(id, text)) return@LaunchedEffect
        messages[id] = when {
            id == ProviderId.OPENROUTER && app.openRouterAuth.pending ->
                "اگر بعد از تأیید به اپ برنگشتی، دوباره «اتصال» را بزن یا کلید را از openrouter.ai/keys کپی کن و برگرد."
            id == ProviderId.OPENROUTER -> ""
            else -> "کلیدی در حافظه‌ی کپی پیدا نشد. کلید را کپی کن و «چسباندن کلید کپی‌شده» را بزن."
        }
    }

    Text("هوش مصنوعی", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
    AutoText("هر سرویسی را که داری وصل کن. Gemini و OpenRouter رایگان‌اند (با سقف روزانه). کلیدها فقط روی همین گوشی می‌مانند.",
        Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    ProviderId.entries.forEach { id ->
        ProviderCard(
            id = id,
            key = keyOf(id),
            message = messages[id].orEmpty(),
            onConnect = {
                messages[id] = ""
                wentAway = false
                awaiting = id
                if (id == ProviderId.OPENROUTER) app.platform.openUrl(app.openRouterAuth.start())
                else app.platform.openUrl(id.keyPage)
            },
            onManual = { k -> save(id, k, "✓ ذخیره شد.") },
            onPaste = {
                if (!pickUp(id, readClip())) messages[id] = "در حافظه‌ی کپی کلید ${id.title} نیست. اول کلید را در صفحه‌ی سرویس کپی کن."
            },
            onDisconnect = { app.keys[id] = ""; revision++; messages[id] = "قطع شد." },
        ) {
            when (id) {
                ProviderId.GEMINI -> ModelField(s.geminiModel, "مدل (خالی = ${AiClient.GEMINI_MODELS.first()})") { v -> set { it.copy(geminiModel = v) } }
                ProviderId.OPENROUTER -> {
                    ModelField(s.orModel, "مدل متن", onList = { picker = "text" }) { v -> set { it.copy(orModel = v) } }
                    ModelField(s.audioModel, "مدل صوتی (خالی = رایگانِ خودکار)", onList = { picker = "audio" }) { v -> set { it.copy(audioModel = v) } }
                }
                ProviderId.OPENAI -> {
                    ModelField(s.openaiModel, "مدل متن (خالی = ${AiClient.OPENAI_TEXT_MODEL})") { v -> set { it.copy(openaiModel = v) } }
                    ModelField(s.openaiAudioModel, "مدل صوتی (خالی = ${AiClient.OPENAI_AUDIO_MODELS.first()})") { v -> set { it.copy(openaiAudioModel = v) } }
                }
                ProviderId.CLAUDE -> {
                    val current = AiClient.resolveClaudeModel(s.aiModel)
                    AiClient.CLAUDE_MODELS.forEach { m ->
                        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { set { it.copy(aiModel = m.id) } },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = current == m.id, onClick = { set { it.copy(aiModel = m.id) } })
                            Column(Modifier.weight(1f)) {
                                Fr(m.name, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Fr("$" + dollars(m.inPrice) + " in / $" + dollars(m.outPrice) + " out · 1M tokens", Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    val connected = ProviderId.entries.filter { keyOf(it).isNotBlank() }
    if (connected.isNotEmpty()) {
        Text("کدام سرویس جواب بدهد؟", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            connected.forEach { id ->
                FilterChip(selected = s.aiProvider == id.id, onClick = { set { it.copy(aiProvider = id.id) }; test = "" }, label = { Text(id.title) })
            }
        }
        val hearing = connected.filter { it.hearsAudio }
        Text("چه کسی به صدایت گوش بدهد؟", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        if (hearing.isEmpty()) AutoText("برای تحلیل تلفظ از روی صدا، Gemini یا OpenRouter یا OpenAI را وصل کن.", Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = ProviderId.of(s.audioProvider) == null, onClick = { set { it.copy(audioProvider = "") } },
                    label = { Text("خودکار · ${app.ai.listener?.title ?: "—"}") })
                hearing.forEach { id ->
                    FilterChip(selected = s.audioProvider == id.id, onClick = { set { it.copy(audioProvider = id.id) } }, label = { Text(id.title) })
                }
            }
        }
        Row(Modifier.padding(top = 8.dp)) {
            SecondaryButton("آزمایش اتصال", enabled = app.ai.configured) {
                test = "در حال آزمایش…"
                scope.launch { test = app.ai.chat(listOf(Msg("user", "Réponds uniquement : OK")), maxTokens = 2000).fold({ "✓ وصل شد." }, { it.message ?: "خطا" }) }
            }
        }
        if (test.isNotBlank()) AutoText(test, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
    }

    picker?.let { kind ->
        ModelPicker(audio = kind == "audio", onPick = { m -> set { if (kind == "audio") it.copy(audioModel = m) else it.copy(orModel = m) }; picker = null }, onDismiss = { picker = null })
    }
}

@Composable
private fun ProviderCard(
    id: ProviderId,
    key: String,
    message: String,
    onConnect: () -> Unit,
    onManual: (String) -> Unit,
    onPaste: () -> Unit,
    onDisconnect: () -> Unit,
    options: @Composable () -> Unit,
) {
    val extra = LocalExtra.current
    var manual by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val connected = key.isNotBlank()
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Fr(id.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (id.free) Pill("رایگان")
            if (id.hearsAudio) { Spacer(Modifier.width(4.dp)); Pill("🎧") }
        }
        AutoText(id.note, Modifier.fillMaxWidth().padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        if (connected) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✓ وصل است", Modifier.weight(1f), color = extra.success, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDisconnect) { Text("قطع اتصال") }
            }
            options()
        } else {
            PrimaryButton(if (id == ProviderId.OPENROUTER) "اتصال با یک دکمه" else "ساخت کلید و برگشت", onClick = onConnect)
            if (id != ProviderId.OPENROUTER) AutoText("صفحه‌ی ساخت کلید باز می‌شود؛ کلید بساز، Copy را بزن و به اپ برگرد. بقیه‌اش خودکار است.",
                Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onPaste) { Text("چسباندن کلید کپی‌شده") }
                TextButton(onClick = { manual = !manual }) { Text(if (manual) "بستن" else "وارد کردن دستی") }
            }
            if (manual) {
                OutlinedTextField(typed, { typed = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("کلید") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                SecondaryButton("ذخیره", Modifier.padding(top = 4.dp), enabled = typed.length >= 20) { onManual(typed); typed = ""; manual = false }
            }
        }
        if (message.isNotBlank()) AutoText(message, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
            color = if (message.startsWith("✓")) extra.success else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ModelField(value: String, label: String, onList: (() -> Unit)? = null, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = { onChange(it.trim()) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        singleLine = true, label = { Text(label) }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
        trailingIcon = onList?.let { { TextButton(onClick = it) { Text("فهرست") } } })
}

/** "1.25" style amount with two decimals, without platform formatting APIs. */
internal fun dollars(v: Double): String {
    val cents = kotlin.math.round(v * 100).toLong()
    return "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}

@Composable
private fun ModelPicker(audio: Boolean, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val app = LocalApp.current
    var models by remember { mutableStateOf<List<ModelInfo>?>(null) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var freeOnly by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { app.ai.models().onSuccess { models = it }.onFailure { error = it.message ?: "خطا" } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Column(Modifier.padding(16.dp)) {
                Text(if (audio) "انتخاب مدل صوتی" else "انتخاب مدل متن", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp), singleLine = true, label = { Text("جست‌وجو") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(freeOnly, { freeOnly = it }); Text("فقط مدل‌های رایگان") }
                if (audio) TextButton(onClick = { onPick("") }) { Text("انتخاب خودکار مدل صوتی رایگان") }
                val list = models
                when {
                    error.isNotBlank() -> Text(error, color = MaterialTheme.colorScheme.error)
                    list == null -> Loading("در حال دریافت فهرست…")
                    else -> LazyColumn(Modifier.weight(1f)) {
                        items(list.filter { (!audio || it.audio) && (!freeOnly || it.free) && it.id.contains(query, ignoreCase = true) }.take(200), key = { it.id }) { m ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(m.id) }.padding(vertical = 8.dp)) {
                                Fr((if (m.audio) "🎧 " else "") + m.id, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Fr(if (m.free) "free" else if (m.inPrice >= 0) "$" + dollars(m.inPrice) + " / 1M input tokens" else "", Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("بستن") }
            }
        }
    }
}

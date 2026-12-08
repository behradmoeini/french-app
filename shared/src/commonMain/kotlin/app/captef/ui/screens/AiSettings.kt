package app.captef.ui.screens

import app.captef.i18n.tr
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
            result.onSuccess { save(ProviderId.OPENROUTER, it, tr("✓ وصل شد. کلید ساخته و ذخیره شد.", "✓ Connected. A key was created and saved.", "✓ 已连接。密钥已创建并保存。")) }
                .onFailure { messages[ProviderId.OPENROUTER] = it.message ?: tr("خطا", "Error", "出错了") }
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
        save(id, found, tr("✓ کلید از حافظه‌ی کپی برداشته و ذخیره شد.", "✓ Key taken from the clipboard and saved.", "✓ 已从剪贴板读取并保存密钥。"))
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
                tr("اگر بعد از تأیید به اپ برنگشتی، دوباره «اتصال» را بزن یا کلید را از openrouter.ai/keys کپی کن و برگرد.", "If you weren't sent back to the app after approving, tap “Connect” again, or copy a key from openrouter.ai/keys and come back.", "如果授权后没有回到应用，请再次点击“连接”，或从 openrouter.ai/keys 复制密钥后返回。")
            id == ProviderId.OPENROUTER -> ""
            else -> tr("کلیدی در حافظه‌ی کپی پیدا نشد. کلید را کپی کن و «چسباندن کلید کپی‌شده» را بزن.", "No key found on the clipboard. Copy the key and tap “Paste copied key”.", "剪贴板中没有找到密钥。请复制密钥后点击“粘贴已复制的密钥”。")
        }
    }

    Text(tr("هوش مصنوعی", "AI", "人工智能"), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
    AutoText(tr("هر سرویسی را که داری وصل کن. Gemini و OpenRouter رایگان‌اند (با سقف روزانه). کلیدها فقط روی همین گوشی می‌مانند.", "Connect any service you have. Gemini and OpenRouter are free (with a daily limit). Keys stay on this phone only.", "连接你拥有的任意服务。Gemini 和 OpenRouter 免费（有每日上限）。密钥只保存在这台手机上。"),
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
            onManual = { k -> save(id, k, tr("✓ ذخیره شد.", "✓ Saved.", "✓ 已保存。")) },
            onPaste = {
                if (!pickUp(id, readClip())) messages[id] = tr("در حافظه‌ی کپی کلید ${id.title} نیست. اول کلید را در صفحه‌ی سرویس کپی کن.", "There's no ${id.title} key on the clipboard. Copy the key on the service's page first.", "剪贴板中没有 ${id.title} 密钥。请先在服务页面复制密钥。")
            },
            onDisconnect = { app.keys[id] = ""; revision++; messages[id] = tr("قطع شد.", "Disconnected.", "已断开。") },
        ) {
            when (id) {
                ProviderId.GEMINI -> ModelDropdown(s.geminiModel, tr("مدل", "Model", "模型"),
                    recommended = listOf("" to auto(AiClient.GEMINI_MODELS.first())) + AiClient.GEMINI_MODELS.drop(1).map { it to it },
                    load = { app.ai.providerModels(ProviderId.GEMINI).map { l -> l.map { it to it } } }) { v -> set { it.copy(geminiModel = v) } }
                ProviderId.OPENROUTER -> {
                    ModelDropdown(s.orModel, tr("مدل متن", "Text model", "文本模型"),
                        recommended = listOf(AiClient.OR_DEFAULT_MODEL to AiClient.OR_DEFAULT_MODEL, AiClient.OR_FREE_ROUTER to AiClient.OR_FREE_ROUTER),
                        load = { app.ai.models().map { l -> l.filter { it.free }.map { it.id to it.id } } },
                        onMore = { picker = "text" }) { v -> set { it.copy(orModel = v) } }
                    ModelDropdown(s.audioModel, tr("مدل صوتی", "Audio model", "语音模型"),
                        recommended = listOf("" to tr("خودکار (رایگان)", "Automatic (free)", "自动（免费）")),
                        load = { app.ai.models().map { l -> l.filter { it.audio && it.free }.map { it.id to "🎧 " + it.id } } },
                        onMore = { picker = "audio" }) { v -> set { it.copy(audioModel = v) } }
                }
                ProviderId.OPENAI -> {
                    ModelDropdown(s.openaiModel, tr("مدل متن", "Text model", "文本模型"),
                        recommended = listOf("" to auto(AiClient.OPENAI_TEXT_MODEL)),
                        load = { app.ai.providerModels(ProviderId.OPENAI).map { l -> l.filterNot { AiClient.isOpenAiAudio(it) }.map { it to it } } }) { v -> set { it.copy(openaiModel = v) } }
                    ModelDropdown(s.openaiAudioModel, tr("مدل صوتی", "Audio model", "语音模型"),
                        recommended = listOf("" to auto(AiClient.OPENAI_AUDIO_MODELS.first())) + AiClient.OPENAI_AUDIO_MODELS.drop(1).map { it to it },
                        load = { app.ai.providerModels(ProviderId.OPENAI).map { l -> l.filter { AiClient.isOpenAiAudio(it) }.map { it to it } } }) { v -> set { it.copy(openaiAudioModel = v) } }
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
        Text(tr("کدام سرویس جواب بدهد؟", "Which service should answer?", "由哪个服务回答？"), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            connected.forEach { id ->
                FilterChip(selected = s.aiProvider == id.id, onClick = { set { it.copy(aiProvider = id.id) }; test = "" }, label = { Text(id.title) })
            }
        }
        val hearing = connected.filter { it.hearsAudio }
        Text(tr("چه کسی به صدایت گوش بدهد؟", "Who should listen to your voice?", "由谁来听你的声音？"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        if (hearing.isEmpty()) AutoText(tr("برای تحلیل تلفظ از روی صدا، Gemini یا OpenRouter یا OpenAI را وصل کن.", "To analyse pronunciation from audio, connect Gemini, OpenRouter or OpenAI.", "要根据录音分析发音，请连接 Gemini、OpenRouter 或 OpenAI。"), Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = ProviderId.of(s.audioProvider) == null, onClick = { set { it.copy(audioProvider = "") } },
                    label = { Text(tr("خودکار · ${app.ai.listener?.title ?: "—"}", "Automatic · ${app.ai.listener?.title ?: "—"}", "自动 · ${app.ai.listener?.title ?: "—"}")) })
                hearing.forEach { id ->
                    FilterChip(selected = s.audioProvider == id.id, onClick = { set { it.copy(audioProvider = id.id) } }, label = { Text(id.title) })
                }
            }
        }
        Row(Modifier.padding(top = 8.dp)) {
            SecondaryButton(tr("آزمایش اتصال", "Test connection", "测试连接"), enabled = app.ai.configured) {
                test = tr("در حال آزمایش…", "Testing…", "正在测试…")
                scope.launch { test = app.ai.chat(listOf(Msg("user", "Réponds uniquement : OK")), maxTokens = 2000).fold({ tr("✓ وصل شد.", "✓ Connected.", "✓ 已连接。") }, { it.message ?: tr("خطا", "Error", "出错了") }) }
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
            if (id.free) Pill(tr("رایگان", "Free", "免费"))
            if (id.hearsAudio) { Spacer(Modifier.width(4.dp)); Pill("🎧") }
        }
        AutoText(id.note, Modifier.fillMaxWidth().padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        if (connected) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("✓ وصل است", "✓ Connected", "✓ 已连接"), Modifier.weight(1f), color = extra.success, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDisconnect) { Text(tr("قطع اتصال", "Disconnect", "断开连接")) }
            }
            options()
        } else {
            PrimaryButton(if (id == ProviderId.OPENROUTER) tr("اتصال با یک دکمه", "Connect with one tap", "一键连接") else tr("ساخت کلید و برگشت", "Create a key and come back", "创建密钥后返回"), onClick = onConnect)
            if (id != ProviderId.OPENROUTER) AutoText(tr("صفحه‌ی ساخت کلید باز می‌شود؛ کلید بساز، Copy را بزن و به اپ برگرد. بقیه‌اش خودکار است.", "The key page opens. Create a key, tap Copy and come back to the app. The rest is automatic.", "将打开密钥页面。创建密钥，点击 Copy，然后回到应用。其余步骤自动完成。"),
                Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(verticalArrangement = Arrangement.Center) {
                TextButton(onClick = onPaste) { Text(tr("چسباندن کلید کپی‌شده", "Paste copied key", "粘贴已复制的密钥")) }
                TextButton(onClick = { manual = !manual }) { Text(if (manual) tr("بستن", "Close", "关闭") else tr("وارد کردن دستی", "Enter manually", "手动输入")) }
            }
            if (manual) {
                OutlinedTextField(typed, { typed = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("کلید", "Key", "密钥")) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                SecondaryButton(tr("ذخیره", "Save", "保存"), Modifier.padding(top = 4.dp), enabled = typed.length >= 20) { onManual(typed); typed = ""; manual = false }
            }
        }
        if (message.isNotBlank()) AutoText(message, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
            color = if (message.startsWith("✓")) extra.success else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun auto(model: String) = tr("پیش‌فرض · $model", "Default · $model", "默认 · $model")

/**
 * Pick a model from a list instead of typing its id. [recommended] comes first (an empty value means the app's default);
 * [load] adds the provider's own list when the menu opens. "Other model" still lets an id be typed by hand.
 */
@Composable
private fun ModelDropdown(
    value: String,
    label: String,
    recommended: List<Pair<String, String>>,
    load: (suspend () -> Result<List<Pair<String, String>>>)? = null,
    onMore: (() -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var live by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(open) {
        if (open && live == null && load != null && !loading) {
            loading = true
            load().onSuccess { live = it; error = "" }.onFailure { error = it.message ?: "" }
            loading = false
        }
    }
    val shown = (recommended + live.orEmpty()).firstOrNull { it.first == value }?.second ?: value.ifBlank { recommended.firstOrNull()?.second ?: "" }
    Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        OutlinedTextField(value = shown, onValueChange = {}, readOnly = true, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(label) }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            trailingIcon = { Text(if (open) "▲" else "▼", Modifier.padding(end = 12.dp)) })
        // The read-only field swallows taps, so a transparent layer on top opens the menu.
        Box(Modifier.matchParentSize().clip(MaterialTheme.shapes.extraSmall).clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 420.dp)) {
            @Composable fun item(v: String, text: String) = DropdownMenuItem(
                text = { Fr(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = if (v == value) FontWeight.Bold else null) },
                onClick = { onChange(v); open = false; typing = false })
            val seen = mutableSetOf<String>()
            recommended.forEach { (v, t) -> if (seen.add(v)) item(v, t) }
            if (value.isNotBlank() && value !in seen && live.orEmpty().none { it.first == value }) { seen.add(value); item(value, value) }
            val rest = live.orEmpty().filter { it.first !in seen && recommended.none { r -> r.first.isEmpty() && r.second.endsWith(" " + it.first) } }
            if (rest.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            rest.forEach { (v, t) -> item(v, t) }
            if (loading) DropdownMenuItem(text = { Text(tr("در حال دریافت فهرست…", "Loading the list…", "正在获取列表…")) }, onClick = {}, enabled = false)
            if (error.isNotBlank()) DropdownMenuItem(text = { Text(error, style = MaterialTheme.typography.bodySmall) }, onClick = {}, enabled = false)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (onMore != null) DropdownMenuItem(text = { Text(tr("همه‌ی مدل‌ها و جست‌وجو…", "All models and search…", "全部模型与搜索…")) }, onClick = { open = false; onMore() })
            DropdownMenuItem(text = { Text(tr("مدل دیگر (نوشتن نام)…", "Other model (type its name)…", "其他模型（输入名称）…")) },
                onClick = { open = false; typed = value; typing = true })
        }
    }
    if (typing) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(typed, { typed = it.trim() }, Modifier.weight(1f).padding(top = 4.dp), singleLine = true,
                label = { Text(tr("نام مدل", "Model name", "模型名称")) }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
            TextButton(onClick = { onChange(typed); typing = false }) { Text(tr("ذخیره", "Save", "保存")) }
        }
    }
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
    LaunchedEffect(Unit) { app.ai.models().onSuccess { models = it }.onFailure { error = it.message ?: tr("خطا", "Error", "出错了") } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Column(Modifier.padding(16.dp)) {
                Text(if (audio) tr("انتخاب مدل صوتی", "Choose audio model", "选择语音模型") else tr("انتخاب مدل متن", "Choose text model", "选择文本模型"), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp), singleLine = true, label = { Text(tr("جست‌وجو", "Search", "搜索")) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(freeOnly, { freeOnly = it }); Text(tr("فقط مدل‌های رایگان", "Free models only", "仅显示免费模型")) }
                if (audio) TextButton(onClick = { onPick("") }) { Text(tr("انتخاب خودکار مدل صوتی رایگان", "Pick a free audio model automatically", "自动选择免费语音模型")) }
                val list = models
                when {
                    error.isNotBlank() -> Text(error, color = MaterialTheme.colorScheme.error)
                    list == null -> Loading(tr("در حال دریافت فهرست…", "Loading the list…", "正在获取列表…"))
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
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(tr("بستن", "Close", "关闭")) }
            }
        }
    }
}

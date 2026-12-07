package com.jarvis.ai

import android.Manifest
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.AlarmClock
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.telephony.PhoneNumberUtils
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore

private val Night = Color(0xFF090711)
private val Panel = Color(0xFF19142A)
private val Purple = Color(0xFFAC83FF)
private val MainText = Color(0xFFF4F0FF)
private val SoftText = Color(0xFFD4CBE8)
private val MutedText = Color(0xFFB8ACD2)

private fun incomingPayload(intent: Intent?): String? {
    val payload = intent?.getStringExtra("payload") ?: intent?.getStringExtra(Intent.EXTRA_TEXT) ?: return null
    return when (intent?.action) {
        "com.jarvis.ai.SYNC_SCHEDULE" -> "[[JARVIS_SCHEDULE]]\n$payload"
        "com.jarvis.ai.SYNC_TASKS" -> "[[JARVIS_TASKS]]\n$payload"
        else -> payload
    }
}
class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var sharedText by mutableStateOf<String?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedText = incomingPayload(intent)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                engine.setLanguage(Locale("ru", "RU"))
                val bestRussianVoice = engine.voices
                    .filter { it.locale.language == "ru" }
                    .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.latency })
                    .firstOrNull()
                if (bestRussianVoice != null) engine.voice = bestRussianVoice
                engine.setSpeechRate(0.94f)
                engine.setPitch(0.98f)
            }
        }
        setContent { JarvisApp(sharedText, { sharedText = null }, { speakNaturally(it) }) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedText = incomingPayload(intent)
    }
    private fun speakNaturally(rawText: String) {
        val spoken = rawText
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("\\[([^]]+)]\\((https?://[^)]+)\\)"), "$1")
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
            .replace(Regex("[*_~`#>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (spoken.isNotBlank()) {
            tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "jarvis-${System.currentTimeMillis()}")
        }
    }

    override fun onDestroy() { tts?.stop(); tts?.shutdown(); super.onDestroy() }
}

private enum class Page(val title: String, val icon: ImageVector) {
    HOME("Jarvis", Icons.Default.AutoAwesome), SCHOOL("School 7", Icons.Default.School),
    TASKS("Задачи", Icons.Default.CheckCircle), STUDY("Учёба + ИИ", Icons.Default.MenuBook),
    INFO("Информация + ИИ", Icons.Default.Public), PHONE("Телефон", Icons.Default.PhoneAndroid),
    GRAPH("Граф связей", Icons.Default.AccountTree), SETTINGS("Настройки ИИ", Icons.Default.Tune)
}
private data class Source(val title: String, val url: String)

private class LocalData(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_data", Context.MODE_PRIVATE)
    fun get(key: String): List<String> = try {
        val a = JSONArray(prefs.getString(key, "[]") ?: "[]")
        (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
    } catch (_: Exception) { emptyList() }
    fun put(key: String, values: List<String>) {
        val a = JSONArray()
        values.forEach { a.put(it) }
        prefs.edit().putString(key, a.toString()).apply()
    }
}

private class ApiKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_api", Context.MODE_PRIVATE)
    private val alias = "jarvis_deepseek_key"
    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }
    fun save(value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val bytes = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("value", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }
    fun read(): String? {
        return try {
            val iv = prefs.getString("iv", null) ?: return null
            val data = prefs.getString("value", null) ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) { null }
    }
    fun clear() { prefs.edit().clear().apply() }
}

private object DeepSeek {
    suspend fun ask(key: String, prompt: String, webSearch: Boolean = false): Pair<String, List<Source>> =
        perform(key, JSONArray()
            .put(JSONObject().put("role", "system").put("content", "Ты — Jarvis, полезный русскоязычный персональный ИИ-помощник. Отвечай ясно, точно и не выдумывай факты."))
            .put(JSONObject().put("role", "user").put("content", prompt)), webSearch)

    suspend fun askWithImages(context: Context, key: String, prompt: String, webSearch: Boolean, images: List<Uri>): Pair<String, List<Source>> =
        withContext(Dispatchers.IO) {
            val content = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
            images.take(10).forEach { uri ->
                val data = imageAsDataUri(context, uri)
                content.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", data)))
            }
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", "Ты — Jarvis, полезный русскоязычный помощник. Анализируй приложенные изображения и отвечай по ним точно. Если изображение нечёткое или данных недостаточно, скажи об этом."))
                .put(JSONObject().put("role", "user").put("content", content))
            perform(key, messages, webSearch)
        }

    private fun imageAsDataUri(context: Context, uri: Uri): String {
        val bitmap = context.contentResolver.openInputStream(uri).use { input ->
            BitmapFactory.decodeStream(input) ?: throw IllegalArgumentException("Не удалось открыть одно из выбранных изображений.")
        }
        val maxSide = 1280
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 82, output)
        if (resized !== bitmap) resized.recycle()
        bitmap.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    private suspend fun perform(key: String, messages: JSONArray, webSearch: Boolean): Pair<String, List<Source>> =
        withContext(Dispatchers.IO) {
            val c = URL("https://api.aijuju.rest/v1/chat/completions").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"; c.connectTimeout = 20000; c.readTimeout = 120000; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Authorization", "Bearer $key")
                val body = JSONObject().put("model", "deepseek-v4.1-flash-1017")
                    .put("messages", messages).put("max_tokens", 2400)
                    .put("thinking", JSONObject().put("type", "disabled"))
                if (webSearch) body.put("tools", JSONArray()
                    .put(JSONObject().put("type", "deepseek_web_search"))
                    .put(JSONObject().put("type", "deepseek_read_url")))
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = c.responseCode
                val stream = if (status in 200..299) c.inputStream else c.errorStream
                val raw = stream.bufferedReader().use { it.readText() }
                if (status !in 200..299) {
                    val msg = try { JSONObject(raw).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }
                    throw IllegalStateException(msg?.takeIf { it.isNotBlank() } ?: "API HTTP $status: " + raw.take(500))
                }
                val root = JSONObject(raw)
                if (root.has("error")) throw IllegalStateException(root.optJSONObject("error")?.optString("message") ?: "Ошибка API")
                val message = root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                val answer = message?.optString("content").orEmpty().trim().ifBlank { "ИИ не вернул текстовый ответ. Проверь поддержку формата запроса шлюзом." }
                val sources = mutableListOf<Source>()
                fun addSource(title: String?, url: String?) {
                    if (!url.isNullOrBlank() && (url.startsWith("https://") || url.startsWith("http://")))
                        sources.add(Source(title?.takeIf { it.isNotBlank() } ?: url, url))
                }
                val annotations = message?.optJSONArray("annotations")
                if (annotations != null) for (i in 0 until annotations.length()) {
                    val a = annotations.optJSONObject(i) ?: continue
                    val citation = a.optJSONObject("url_citation")
                    addSource(a.optString("title").ifBlank { citation?.optString("title") }, a.optString("url").ifBlank { citation?.optString("url") })
                }
                val citations = message?.optJSONArray("citations") ?: root.optJSONArray("citations")
                if (citations != null) for (i in 0 until citations.length()) {
                    val item = citations.optJSONObject(i)
                    if (item != null) addSource(item.optString("title"), item.optString("url")) else addSource(null, citations.optString(i))
                }
                val steps = message?.optJSONArray("server_tool_calls")
                if (steps != null) for (i in 0 until steps.length()) {
                    val step = steps.optJSONObject(i) ?: continue
                    val calls = step.optJSONArray("calls") ?: continue
                    for (j in 0 until calls.length()) {
                        val call = calls.optJSONObject(j) ?: continue
                        val results = call.optJSONArray("sources")
                        if (results != null) for (k in 0 until results.length()) {
                            val item = results.optJSONObject(k) ?: continue
                            addSource(item.optString("title").ifBlank { item.optString("site_name") }, item.optString("url"))
                        }
                        val page = call.optJSONObject("page")
                        if (page != null) addSource(page.optString("title"), page.optString("url"))
                    }
                }
                answer to sources.distinctBy { it.url }
            } finally { c.disconnect() }
        }
}

@Composable
private fun JarvisApp(sharedText: String?, clearShared: () -> Unit, speak: (String) -> Unit) {
    val context = LocalContext.current
    val data = remember { LocalData(context) }
    val keyStore = remember { ApiKeyStore(context) }
    var page by remember { mutableStateOf(Page.HOME) }
    var tasks by remember { mutableStateOf(data.get("tasks")) }
    var lessons by remember { mutableStateOf(data.get("lessons")) }
    var apiKey by remember { mutableStateOf(keyStore.read().orEmpty()) }
    var notice by remember { mutableStateOf("") }
    LaunchedEffect(tasks) { data.put("tasks", tasks) }
    LaunchedEffect(lessons) { data.put("lessons", lessons) }
    LaunchedEffect(sharedText) {
        val incoming = sharedText?.trim().orEmpty()
        if (incoming.isNotBlank()) {
            val forceSchedule = incoming.startsWith("[[JARVIS_SCHEDULE]]")
            val forceTasks = incoming.startsWith("[[JARVIS_TASKS]]")
            val payload = incoming.removePrefix("[[JARVIS_SCHEDULE]]").removePrefix("[[JARVIS_TASKS]]").trim()
            val lines = try {
                when {
                    payload.startsWith("[") -> {
                        val array = JSONArray(payload)
                        (0 until array.length()).map { array.optString(it).trim() }.filter { it.isNotBlank() }
                    }
                    payload.startsWith("{") -> {
                        val obj = JSONObject(payload)
                        val array = obj.optJSONArray(if (forceSchedule) "lessons" else "tasks")
                        if (array != null) (0 until array.length()).map { array.optString(it).trim() }.filter { it.isNotBlank() }
                        else payload.lines().map { it.trim() }.filter { it.isNotBlank() }
                    }
                    else -> payload.lines().map { it.trim() }.filter { it.isNotBlank() }
                }
            } catch (_: Exception) { payload.lines().map { it.trim() }.filter { it.isNotBlank() } }
            val isSchedule = forceSchedule || (!forceTasks && (
                Regex("\\b\\d{1,2}:\\d{2}\\s*[-–]").containsMatchIn(payload) ||
                payload.contains("распис", true) || payload.contains("урок", true) || payload.contains("кабинет", true)))
            if (isSchedule) { lessons = lines; page = Page.SCHOOL; notice = "Расписание синхронизировано из School 7" }
            else { tasks = lines; page = Page.TASKS; notice = "Список задач синхронизирован" }
            Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
            clearShared()
        }
    }
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Purple, onBackground = MainText, onSurface = MainText, onSurfaceVariant = SoftText)) {
        Column(Modifier.fillMaxSize().background(Night).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).background(Brush.linearGradient(listOf(Purple, Color(0xFF56318C))), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Color.White)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("JARVIS AI", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text(page.title, color = MainText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { page = Page.SETTINGS }) { Icon(Icons.Default.Tune, "Настройки ИИ", tint = SoftText) }
            }
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(Page.entries.size) { i ->
                    val item = Page.entries[i]
                    FilterChip(selected = page == item, onClick = { page = item },
                        label = { Text(item.title, fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = { Icon(item.icon, null, Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF3B285D), selectedLabelColor = Color.White, labelColor = SoftText, iconColor = MutedText))
                }
            }
            Spacer(Modifier.height(10.dp))
            if (notice.isNotBlank()) Text(notice, color = Purple, fontSize = 12.sp)
            when (page) {
                Page.HOME -> HomeScreen(apiKey, tasks.size, lessons.size, speak) { page = it }
                Page.SCHOOL -> SchoolScreen(lessons, { lessons = lessons + it }, { lessons = emptyList() })
                Page.TASKS -> TasksScreen(tasks, { tasks = tasks + it }, { tasks = tasks.filterIndexed { i, _ -> i != it } })
                Page.STUDY -> AiScreen(apiKey, false, "Ты — терпеливый русскоязычный преподаватель. Объясняй пошагово, понятным языком, проверяй ход решения, не выдумывай данные.", speak)
                Page.INFO -> AiScreen(apiKey, true, "Ты — исследователь открытых источников. Ищи актуальные сведения, отделяй подтверждённые факты от предположений, указывай даты и используй публичные законные источники.", speak)
                Page.PHONE -> PhoneScreen(apiKey)
                Page.GRAPH -> GraphScreen(apiKey)
                Page.SETTINGS -> SettingsScreen(apiKey, { apiKey = it; keyStore.save(it) }, { apiKey = ""; keyStore.clear() })
            }
        }
    }
}

private fun speechIntent(prompt: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)

@Composable
private fun HomeScreen(key: String, taskCount: Int, lessonCount: Int, speak: (String) -> Unit, navigate: (Page) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("Привет. Я Джарвис. Подключи API-ключ в настройках, чтобы включить ИИ.") }
    var busy by remember { mutableStateOf(false) }
    var images by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { selected ->
        images = (images + selected).distinct().take(10)
    }
    val commandLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) prompt = spoken
        }
    }
    val wakeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.contains("джарвис помоги", true) || spoken.contains("jarvis помоги", true)) {
                runCatching { commandLauncher.launch(speechIntent("Слушаю. Продиктуй команду.")) }
                    .onFailure { answer = "Не удалось запустить распознавание речи: " + it.message }
            } else if (spoken.isNotBlank()) prompt = spoken
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runCatching { wakeLauncher.launch(speechIntent("Скажи: Джарвис, помоги")) }
            .onFailure { answer = "На устройстве нет доступного сервиса распознавания речи." }
        else answer = "Для голосового ввода нужно разрешить доступ к микрофону."
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(166.dp).background(Brush.linearGradient(listOf(Color(0xFF43266B), Color(0xFF211632), Color(0xFF100D1B))), RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(78.dp).background(Purple.copy(alpha = .17f), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(58.dp).background(Purple.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.GraphicEq, null, tint = Color(0xFFE0D0FF), modifier = Modifier.size(38.dp))
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text("Джарвис на связи", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(if (key.isBlank()) "Добавь API-ключ в настройках" else "DeepSeek готов к работе", color = SoftText, fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Stat("Задачи", taskCount.toString(), Icons.Default.CheckCircle, Modifier.weight(1f))
            Stat("Уроки", lessonCount.toString(), Icons.Default.School, Modifier.weight(1f))
        }
        Text("Спроси Джарвиса", color = MainText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(answer, color = SoftText, lineHeight = 22.sp)
        OutlinedTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Напиши или продиктуй сообщение") }, minLines = 2, colors = inputColors())
        OutlinedButton(onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("Прикрепить фотографии (${images.size}/10)")
        }
        images.forEachIndexed { index, uri ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Image, null, tint = Purple)
                Text("Фото ${index + 1}", color = MainText, modifier = Modifier.weight(1f))
                IconButton(onClick = { images = images.filterIndexed { i, _ -> i != index } }) { Icon(Icons.Default.Close, "Удалить фото", tint = SoftText) }
            }
        }
        OutlinedButton(onClick = {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                runCatching { wakeLauncher.launch(speechIntent("Скажи: Джарвис, помоги")) }
                    .onFailure { answer = "Не найдено приложение для распознавания речи." }
            } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Mic, null); Spacer(Modifier.width(8.dp)); Text("Голосовой ввод • «Jarvis, помоги»")
        }
        Button(onClick = {
            if (key.isBlank()) { answer = "Сначала добавь API-ключ в настройках."; return@Button }
            if (prompt.isNotBlank() || images.isNotEmpty()) scope.launch {
                busy = true
                try {
                    val request = prompt.trim().ifBlank { "Проанализируй прикреплённые фотографии и расскажи, что на них." }
                    answer = if (images.isEmpty()) DeepSeek.ask(key, request).first
                    else DeepSeek.askWithImages(context, key, request, false, images).first
                    speak(answer)
                }
                catch (e: Exception) { answer = "Ошибка ИИ: " + (e.message ?: "проверь интернет и ключ") }
                busy = false
            }
        }, enabled = !busy && (prompt.isNotBlank() || images.isNotEmpty()), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Default.Send, null)
            Spacer(Modifier.width(8.dp)); Text(if (busy) "Думаю…" else "Отправить")
        }
        Text("Быстрый доступ", color = MainText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        listOf(Page.SCHOOL, Page.TASKS, Page.STUDY, Page.INFO, Page.PHONE, Page.GRAPH).forEach { p ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).clickable { navigate(p) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(p.icon, null, tint = Purple); Spacer(Modifier.width(12.dp)); Text(p.title, color = MainText, modifier = Modifier.weight(1f)); Icon(Icons.Default.ChevronRight, null, tint = MutedText)
            }
        }
    }
}

@Composable
private fun Stat(title: String, value: String, icon: ImageVector, modifier: Modifier) {
    Row(modifier.background(Panel, RoundedCornerShape(15.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Purple); Spacer(Modifier.width(8.dp))
        Column { Text(value, color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Bold); Text(title, color = SoftText, fontSize = 11.sp) }
    }
}

@Composable
private fun TasksScreen(tasks: List<String>, add: (String) -> Unit, remove: (Int) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("Задачи сохраняются на устройстве. Для автоматической передачи приложение-источник должно отправлять в Jarvis intent com.jarvis.ai.SYNC_TASKS; пока также доступен импорт через «Поделиться → Jarvis AI».", color = SoftText, lineHeight = 20.sp)
        OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Новая задача") }, colors = inputColors())
        Button(onClick = { if (draft.isNotBlank()) { add(draft.trim()); draft = "" } }, enabled = draft.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Icon(Icons.Default.Add, null); Text("Добавить") }
        if (tasks.isEmpty()) Text("Задач пока нет", color = SoftText)
        tasks.forEachIndexed { index, task ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(task, color = MainText, modifier = Modifier.weight(1f)); IconButton(onClick = { remove(index) }) { Icon(Icons.Default.Delete, null, tint = Purple) }
            }
        }
    }
}

@Composable
private fun SchoolScreen(lessons: List<String>, add: (String) -> Unit, clear: () -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("School 7 • 7 «Инж»", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Расписание сохраняется на телефоне. School 7 может передавать его автоматически через intent com.jarvis.ai.SYNC_SCHEDULE. Пока исходное приложение не подключено к этому каналу, используй «Поделиться → Jarvis AI».", color = SoftText, lineHeight = 20.sp)
        OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Время • предмет • кабинет") }, colors = inputColors())
        Button(onClick = { if (draft.isNotBlank()) { add(draft.trim()); draft = "" } }, enabled = draft.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Icon(Icons.Default.Add, null); Text("Добавить урок") }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Моё расписание", color = MainText, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton(onClick = clear) { Text("Очистить", color = SoftText) } }
        if (lessons.isEmpty()) Text("Расписание ещё не импортировано", color = SoftText)
        lessons.forEach { lesson -> Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Schedule, null, tint = Purple); Spacer(Modifier.width(9.dp)); Text(lesson, color = MainText) } }
    }
}

@Composable
private fun AiScreen(key: String, search: Boolean, instruction: String, speak: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf(if (key.isBlank()) "Добавь API-ключ в настройках ИИ." else "Задай вопрос и прикрепи до 10 фотографий.") }
    var sources by remember { mutableStateOf(emptyList<Source>()) }
    var images by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { selected ->
        images = (images + selected).distinct().take(10)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text(if (search) "DeepSeek + веб-поиск" else "Учебный помощник DeepSeek", color = Purple, fontWeight = FontWeight.Bold)
        Text(if (search) "Поиск по открытым веб-источникам с ссылками. Можно приложить до 10 фотографий." else "Разбор домашней работы, объяснение тем и пошаговые решения по тексту и фотографиям.", color = SoftText)
        OutlinedTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (search) "Что найти или проверить?" else "Что объяснить?") }, minLines = 3, colors = inputColors())
        OutlinedButton(onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("Выбрать фотографии из галереи")
        }
        Text("Прикреплено: " + images.size + "/10", color = if (images.size == 10) Purple else SoftText, fontWeight = FontWeight.Medium)
        images.forEachIndexed { index, uri ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Image, null, tint = Purple)
                Text("Фотография " + (index + 1), color = MainText, modifier = Modifier.weight(1f))
                IconButton(onClick = { images = images.filterIndexed { i, _ -> i != index } }) { Icon(Icons.Default.Close, "Удалить фотографию", tint = SoftText) }
            }
        }
        Button(onClick = {
            if (key.isBlank()) { answer = "Добавь API-ключ в настройках ИИ."; return@Button }
            if (prompt.isNotBlank() || images.isNotEmpty()) scope.launch {
                busy = true; sources = emptyList()
                try {
                    val query = instruction + "\n\nЗапрос пользователя: " + (prompt.ifBlank { "Проанализируй приложенные изображения и опиши, что на них видно." })
                    val r = DeepSeek.askWithImages(context, key, query, search, images)
                    answer = r.first; sources = r.second; speak(answer)
                } catch (e: Exception) { answer = "Ошибка запроса: " + (e.message ?: "проверь сеть, ключ и поддержку изображений у API-провайдера") }
                busy = false
            }
        }, enabled = !busy && (prompt.isNotBlank() || images.isNotEmpty()), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Default.AutoAwesome, null)
            Spacer(Modifier.width(8.dp)); Text(if (busy) "Обрабатываю…" else "Спросить ИИ")
        }
        Text(answer, color = SoftText, lineHeight = 22.sp)
        if (sources.isNotEmpty()) Text("Источники", color = MainText, fontWeight = FontWeight.Bold)
        sources.forEachIndexed { i, source -> SourceRow(i + 1, source) }
    }
}

@Composable
private fun GraphScreen(key: String) {
    val scope = rememberCoroutineScope()
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    val fullName = (firstName.trim() + " " + lastName.trim()).trim()
    var answer by remember { mutableStateOf("Поиск покажет только подтверждённые публичные сведения. Совпадение имени само по себе не доказывает личность.") }
    var sources by remember { mutableStateOf(emptyList<Source>()) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("Граф публичных связей", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("Проверяю варианты написания и разные открытые сайты, разделяю однофамильцев и показываю доказательства со ссылками. Частные данные не собираются.", color = SoftText, lineHeight = 20.sp)
        OutlinedTextField(firstName, { firstName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя") }, colors = inputColors(), singleLine = true)
        OutlinedTextField(lastName, { lastName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Фамилия") }, colors = inputColors(), singleLine = true)
        Button(onClick = {
            if (key.isBlank()) { answer = "Сначала добавь API-ключ в настройках."; return@Button }
            if (firstName.isNotBlank() && lastName.isNotBlank()) scope.launch {
                busy = true; sources = emptyList()
                try {
                    val q = "Проведи тщательный поиск по открытым веб-источникам для точного полного имени «" + fullName + "». Ищи точную фразу и разумные варианты написания на кириллице и латинице, учитывая транслитерацию, но не придумывай варианты фамилии. Проверяй официальные сайты организаций, публикации СМИ, профессиональные страницы, публичные научные и спортивные профили и другие законно доступные страницы. Составь отдельные варианты совпадений, не объединяй однофамильцев. Для каждого кандидата приведи подтверждающие факты, даты, прямые URL и уровень уверенности; укажи, какие данные не удалось подтвердить. Если надёжных источников нет, напиши «открытых подтверждений не найдено», а не выдумывай результат. Не ищи и не показывай домашние адреса, личные телефоны, частные email, закрытые аккаунты, текущее местоположение или иные чувствительные личные сведения. Используй веб-поиск и чтение найденных страниц, если доступны оба инструмента."
                    val r = DeepSeek.ask(key, q, true); answer = r.first; sources = r.second
                } catch (e: Exception) { answer = "Поиск не удался: " + (e.message ?: "проверь ключ и интернет") }
                busy = false
            }
        }, enabled = !busy && firstName.isNotBlank() && lastName.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Default.Search, null)
            Spacer(Modifier.width(8.dp)); Text(if (busy) "Проверяю источники…" else "Найти и проверить")
        }
        Text(answer, color = SoftText, lineHeight = 22.sp)
        sources.forEachIndexed { i, source -> SourceRow(i + 1, source) }
    }
}

@Composable
private fun SourceRow(number: Int, source: Source) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).clickable {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url))) }
    }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$number. ${source.title}", color = Color(0xFFE0D1FF), modifier = Modifier.weight(1f), lineHeight = 18.sp)
        Icon(Icons.Default.OpenInNew, null, tint = Purple)
    }
}

@Composable
private fun PhoneScreen(key: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phoneNumber by remember { mutableStateOf("") }
    var phoneResult by remember { mutableStateOf("Введи номер, чтобы проверить формат и привести его к международному виду. Поиск частных владельцев и утёкших баз здесь не выполняется.") }
    var lookupAnswer by remember { mutableStateOf("Здесь появятся публичные упоминания номера: официальные контакты организаций и открытые предупреждения о спаме. Частные владельцы и утечки не ищутся.") }
    var lookupSources by remember { mutableStateOf(emptyList<Source>()) }
    var lookupBusy by remember { mutableStateOf(false) }
    var command by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("Примеры команд: «открой настройки», «открой браузер», «поставь будильник на 07:30». Перед выполнением попросит подтверждение.") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("Проверка номера", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Проверка структуры номера и международного формата. Это не устанавливает личность владельца и не подтверждает, что номер активен.", color = SoftText, lineHeight = 20.sp)
        OutlinedTextField(phoneNumber, { phoneNumber = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Номер телефона") }, colors = inputColors(), singleLine = true)
        Button(onClick = {
            val region = Locale.getDefault().country.ifBlank { "RU" }
            val normalized = PhoneNumberUtils.formatNumberToE164(phoneNumber, region)
            phoneResult = if (normalized != null) {
                "Похоже на корректный международный формат: $normalized\nРегион разбора: $region. Активность номера и его владелец не проверялись."
            } else {
                "Не удалось распознать номер для региона $region. Проверь код страны и цифры."
            }
        }, enabled = phoneNumber.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
            Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Проверить формат номера")
        }
        Text(phoneResult, color = SoftText, lineHeight = 21.sp)
        Button(onClick = {
            val region = Locale.getDefault().country.ifBlank { "RU" }
            val normalized = PhoneNumberUtils.formatNumberToE164(phoneNumber, region)
            if (normalized == null) {
                lookupAnswer = "Сначала проверь формат номера и код страны."
            } else if (key.isBlank()) {
                lookupAnswer = "Для поиска нужен API-ключ. Добавь его в разделе «Настройки ИИ»."
            } else scope.launch {
                lookupBusy = true
                lookupSources = emptyList()
                lookupAnswer = "Ищу только открытые и законно доступные упоминания…"
                try {
                    val query = "Проверь публичные упоминания телефонного номера $normalized в открытом интернете. Ищи только официально опубликованные контакты компаний, организаций, служб поддержки, публичные бизнес-каталоги и открытые предупреждения о мошеннических или спам-звонках. Не пытайся установить личность частного владельца номера. Не используй утечки, слитые базы, закрытые источники, социальную инженерию и обход ограничений доступа. Не показывай адреса проживания, личные аккаунты, личные email или другие частные данные. Разделяй подтверждённые совпадения и неподтверждённые упоминания. Для каждого вывода укажи источник и дату, если они доступны. Если надёжных совпадений нет, прямо сообщи об этом. Не выдумывай результаты и ссылки."
                    val result = DeepSeek.ask(key, query, true)
                    lookupAnswer = result.first
                    lookupSources = result.second
                } catch (e: Exception) {
                    lookupAnswer = "Поиск не удался: " + (e.message ?: "проверь интернет и API-ключ")
                }
                lookupBusy = false
            }
        }, enabled = !lookupBusy && phoneNumber.isNotBlank(), modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8655D8), contentColor = Color.White),
            shape = RoundedCornerShape(18.dp), elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp)) {
            if (lookupBusy) CircularProgressIndicator(Modifier.size(19.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(Icons.Default.Public, null)
            Spacer(Modifier.width(10.dp))
            Text(if (lookupBusy) "Проверяю открытые источники…" else "Проверить публичные упоминания", fontWeight = FontWeight.Bold)
        }
        Text(lookupAnswer, color = SoftText, lineHeight = 21.sp)
        lookupSources.forEachIndexed { i, source -> SourceRow(i + 1, source) }
        Divider(color = Color(0xFF58466F))
        Text("Управление телефоном", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Доступные действия выполняются только после твоего подтверждения.", color = SoftText)
        OutlinedTextField(command, { command = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Команда для телефона") }, colors = inputColors())
        Button(onClick = {
            val q = command.lowercase()
            pending = when {
                "настройк" in q -> "settings"
                "браузер" in q || "интернет" in q -> "browser"
                "будильник" in q -> "alarm"
                else -> ""
            }
            if (pending.isNotBlank()) answer = "Подтверди действие: ${when (pending) { "settings" -> "открыть системные настройки"; "browser" -> "открыть браузер"; else -> "создать будильник по указанному времени" }}"
            else if (key.isNotBlank() && command.isNotBlank()) scope.launch {
                busy = true
                try { answer = DeepSeek.ask(key, "Объясни, как безопасно выполнить на Android команду «$command». Ничего не запускай и не меняй.", false).first }
                catch (e: Exception) { answer = "Ошибка ИИ: ${e.message}" }
                busy = false
            } else answer = "Команду не распознал. Уточни её или подключи DeepSeek."
        }, enabled = !busy && command.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
            Text(if (busy) "Обрабатываю…" else "Разобрать команду")
        }
        if (pending.isNotBlank()) Button(onClick = {
            try {
                when (pending) {
                    "settings" -> context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    "browser" -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
                    "alarm" -> {
                        val match = Regex("(\\d{1,2})[:.](\\d{2})").find(command)
                        if (match == null) answer = "Не нашёл время. Напиши, например, 07:30."
                        else context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
                            .putExtra(AlarmClock.EXTRA_HOUR, match.groupValues[1].toInt().coerceIn(0, 23))
                            .putExtra(AlarmClock.EXTRA_MINUTES, match.groupValues[2].toInt().coerceIn(0, 59))
                            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis"))
                    }
                }
                if (pending != "alarm" || Regex("(\\d{1,2})[:.](\\d{2})").containsMatchIn(command)) answer = "Действие передано Android."
            } catch (_: Exception) { answer = "Android не смог выполнить это действие на устройстве." }
            pending = ""
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF67469A))) {
            Icon(Icons.Default.Check, null); Text("Подтвердить действие")
        }
        Text(answer, color = SoftText, lineHeight = 22.sp)
    }
}

@Composable
private fun SettingsScreen(key: String, save: (String) -> Unit, clear: () -> Unit) {
    val context = LocalContext.current
    var draft by remember(key) { mutableStateOf(key) }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Подключение DeepSeek", color = MainText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Вставь API-ключ своего провайдера AIJuJu. Ключ не добавляется в GitHub или исходный код, а хранится на устройстве в зашифрованном виде через Android Keystore.", color = SoftText, lineHeight = 21.sp)
        OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("AIJuJu API key") }, visualTransformation = PasswordVisualTransformation(), colors = inputColors())
        Button(onClick = { save(draft.trim()); message = "Ключ сохранён на устройстве." }, enabled = draft.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Icon(Icons.Default.Save, null); Text("Сохранить ключ") }
        OutlinedButton(onClick = { clear(); draft = ""; message = "Ключ удалён." }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Delete, null); Text("Удалить ключ") }
        Text(message, color = Purple)
        Divider(color = Color(0xFF58466F))
        Text("Голос Джарвиса", color = MainText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Используется самый качественный доступный русский голос системного движка Android. Реалистичность зависит от установленного голосового пакета.", color = SoftText, lineHeight = 20.sp)
        OutlinedButton(onClick = {
            runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
                .onFailure { message = "Не удалось открыть установку голосовых данных." }
        }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.RecordVoiceOver, null)
            Spacer(Modifier.width(8.dp))
            Text("Установить более качественный голос")
        }
        Text("Модель: DeepSeek V4.1 Flash (deepseek-v4.1-flash-1017). Для интернет-поиска используется встроенный веб-поиск DeepSeek. Для работы нужен интернет и действующий API-ключ.", color = SoftText, lineHeight = 20.sp)
    }
}

@Composable
private fun inputColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF58466F),
    focusedLabelColor = Color(0xFFE0D1FF), unfocusedLabelColor = SoftText,
    focusedTextColor = MainText, unfocusedTextColor = MainText,
    cursorColor = Purple, focusedPlaceholderColor = MutedText, unfocusedPlaceholderColor = MutedText
)

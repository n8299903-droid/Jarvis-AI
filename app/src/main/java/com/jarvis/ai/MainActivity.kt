package com.jarvis.ai

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Night = Color(0xFF090711)
private val Panel = Color(0xFF171226)
private val Purple = Color(0xFF9B6CFF)
private val Muted = Color(0xFFB7ADC9)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("ru", "RU")
        }
        setContent { JarvisApp(onSpeak = { speak(it) }) }
    }
    private fun speak(text: String) { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply") }
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); super.onDestroy() }
}

private enum class Section(val title: String, val icon: ImageVector) {
    HOME("Jarvis", Icons.Default.AutoAwesome), SCHOOL("School 7", Icons.Default.School),
    TASKS("Задачи", Icons.Default.CheckCircle), STUDY("Учёба и ИИ", Icons.Default.MenuBook),
    INFO("Информация", Icons.Default.Public), PHONE("Телефон", Icons.Default.PhoneAndroid),
    GRAPH("Граф связей", Icons.Default.AccountTree)
}

@Composable
private fun JarvisApp(onSpeak: (String) -> Unit) {
    var section by remember { mutableStateOf(Section.HOME) }
    var tasks by remember { mutableStateOf(listOf<String>()) }
    var lessons by remember { mutableStateOf(listOf("08:30–09:15  Первый урок", "09:25–10:10  Второй урок", "10:20–11:05  Третий урок")) }
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Purple, onBackground = Color.White, onSurface = Color.White)) {
        Row(Modifier.fillMaxSize().background(Night)) {
            NavigationRail(containerColor = Color(0xFF100C1B), contentColor = Color.White) {
                Spacer(Modifier.height(12.dp))
                Section.entries.forEach { item ->
                    NavigationRailItem(selected = section == item, onClick = { section = item },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title, fontSize = 9.sp) }, alwaysShowLabel = false)
                }
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(20.dp))
                Text("JARVIS AI", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text(section.title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                when (section) {
                    Section.HOME -> HomeScreen(onSpeak, { section = it }, tasks.size)
                    Section.SCHOOL -> SchoolScreen(lessons) { lessons = lessons + it }
                    Section.TASKS -> TasksScreen(tasks, { tasks = tasks + it }, { tasks = tasks.filterIndexed { i, _ -> i != it } })
                    Section.STUDY -> InfoScreen("Учёба и ИИ", "Раздел подготовлен для объяснения задач, разбора фотографий и подготовки к контрольным. Подключение ИИ-модели и безопасного серверного API будет следующим этапом.", Icons.Default.MenuBook)
                    Section.INFO -> InfoScreen("Информация", "Здесь будет поиск по открытым источникам с прямыми ссылками, датами и проверкой достоверности. Сейчас внешний поиск ещё не подключён.", Icons.Default.Public)
                    Section.PHONE -> InfoScreen("Управление телефоном", "Следующий этап: запуск установленных приложений, создание будильников и системные действия через Android API. Команды, меняющие настройки, будут требовать подтверждения.", Icons.Default.PhoneAndroid)
                    Section.GRAPH -> GraphScreen()
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(onSpeak: (String) -> Unit, navigate: (Section) -> Unit, taskCount: Int) {
    var prompt by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Привет. Я Джарвис. Пока работаю в базовом локальном режиме. Напиши команду.") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.linearGradient(listOf(Color(0xFF38205F), Color(0xFF120E20))), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(70.dp).background(Purple.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Purple, modifier = Modifier.size(42.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Джарвис на связи", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text("Голосовой ответ доступен", color = Muted, fontSize = 12.sp)
            }
        }
        Text("АССИСТЕНТ", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text(reply, color = Color.White, lineHeight = 21.sp)
        OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Напиши Джарвису…") }, shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF403451), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
        Button(onClick = {
            val q = prompt.trim().lowercase()
            reply = when {
                q.isBlank() -> "Напиши, что нужно сделать."
                "задач" in q -> "У тебя сейчас задач: $taskCount. Открой раздел «Задачи», чтобы посмотреть список и добавить новую."
                "расписан" in q || "урок" in q -> "Открой School 7: там можно посмотреть и добавить уроки. Расписание пока нужно заполнить вручную."
                "привет" in q -> "Привет! Я на связи. Чем займёмся?"
                else -> "Я получил команду: «${prompt.trim()}». Пока доступен базовый локальный режим. Подключение полноценной ИИ-модели и интернет-поиска ещё впереди."
            }
            onSpeak(reply); prompt = ""
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
            Icon(Icons.Default.Send, null); Spacer(Modifier.width(8.dp)); Text("Отправить")
        }
        Text("Быстрый доступ", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        listOf(Section.SCHOOL, Section.TASKS, Section.STUDY, Section.INFO, Section.GRAPH, Section.PHONE).forEach { item ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).clickable { navigate(item) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(item.icon, null, tint = Purple); Spacer(Modifier.width(12.dp)); Text(item.title, modifier = Modifier.weight(1f)); Icon(Icons.Default.ChevronRight, null, tint = Muted)
            }
        }
    }
}

@Composable
private fun TasksScreen(tasks: List<String>, onAdd: (String) -> Unit, onRemove: (Int) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Добавляй дела и отмечай выполненные. Пока список хранится в памяти открытого приложения.", color = Muted)
        OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Новая задача") })
        Button(onClick = { if (draft.isNotBlank()) { onAdd(draft.trim()); draft = "" } }, enabled = draft.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Icon(Icons.Default.Add, null); Text("Добавить задачу") }
        if (tasks.isEmpty()) Text("Пока задач нет. Подозрительно свободная жизнь.", color = Muted)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tasks) { index, task ->
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(task, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemove(index) }) { Icon(Icons.Default.Delete, "Удалить", tint = Purple) }
                }
            }
        }
    }
}

@Composable
private fun SchoolScreen(lessons: List<String>, onAdd: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Моё расписание", fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text("Добавляй строки в формате «08:30–09:15 Математика, кабинет 12». Автоматический расчёт текущего урока добавим следующим этапом.", color = Muted)
        OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Время, предмет и кабинет") })
        Button(onClick = { if (draft.isNotBlank()) { onAdd(draft.trim()); draft = "" } }, enabled = draft.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Icon(Icons.Default.Add, null); Text("Добавить урок") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(lessons) { _, lesson -> Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp)) { Text(lesson) } }
        }
    }
}

@Composable
private fun InfoScreen(title: String, description: String, icon: ImageVector) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = Purple, modifier = Modifier.size(36.dp)); Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(description, color = Muted, lineHeight = 22.sp); Text("Статус: базовый модуль", color = Purple, fontSize = 12.sp)
    }
}

@Composable
private fun GraphScreen() {
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Публичное исследование связей", color = Muted)
        OutlinedTextField(firstName, { firstName = it; submitted = false }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя") })
        OutlinedTextField(lastName, { lastName = it; submitted = false }, modifier = Modifier.fillMaxWidth(), label = { Text("Фамилия") })
        Button(onClick = { submitted = true }, enabled = firstName.isNotBlank() && lastName.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Purple), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AccountTree, null); Spacer(Modifier.width(8.dp)); Text("Построить структуру")
        }
        if (submitted) {
            Text("Центральный узел: $firstName $lastName", fontWeight = FontWeight.Bold)
            GraphNode("Публичные профили", "Нужно проверить совпадения по источникам")
            GraphNode("Организации и проекты", "Публично подтверждённые связи")
            GraphNode("Публикации и упоминания", "Публичные материалы и даты")
            Text("Это пока демонстрационная структура, не результаты реального поиска. Источники и совпадения появятся после подключения поискового backend.", color = Muted, fontSize = 12.sp)
        } else {
            Text("Будут отображаться только публичные сведения с источниками. Закрытые контакты, адреса, пароли и утёкшие базы не используются.", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun GraphNode(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp)) {
        Box(Modifier.width(3.dp).height(42.dp).background(Purple, CircleShape))
        Spacer(Modifier.width(12.dp))
        Column { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, color = Muted, fontSize = 11.sp) }
    }
}

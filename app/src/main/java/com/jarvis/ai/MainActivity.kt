package com.jarvis.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

private val Night = Color(0xFF090711)
private val Panel = Color(0xFF171226)
private val Purple = Color(0xFF9B6CFF)
private val Muted = Color(0xFFB7ADC9)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisApp() }
    }
}

private enum class Section(val title: String, val icon: ImageVector) {
    HOME("Jarvis", Icons.Default.AutoAwesome),
    SCHOOL("School 7", Icons.Default.School),
    TASKS("Задачи", Icons.Default.CheckCircle),
    STUDY("Учёба и ИИ", Icons.Default.MenuBook),
    INFO("Информация", Icons.Default.Public),
    PHONE("Телефон", Icons.Default.PhoneAndroid),
    GRAPH("Граф связей", Icons.Default.AccountTree)
}

@Composable
private fun JarvisApp() {
    var section by remember { mutableStateOf(Section.HOME) }
    MaterialTheme(colorScheme = darkColorScheme(
        background = Night, surface = Panel, primary = Purple,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Row(Modifier.fillMaxSize().background(Night)) {
            NavigationRail(
                containerColor = Color(0xFF100C1B),
                contentColor = Color.White
            ) {
                Spacer(Modifier.height(18.dp))
                Section.entries.forEach { item ->
                    NavigationRailItem(
                        selected = section == item,
                        onClick = { section = item },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title, fontSize = 9.sp) },
                        alwaysShowLabel = false
                    )
                }
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                Spacer(Modifier.height(24.dp))
                Text("JARVIS AI", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text(section.title, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                when (section) {
                    Section.HOME -> HomeScreen()
                    Section.SCHOOL -> InfoScreen("School 7", "Здесь появятся расписание на каждый день, текущий урок, кабинет и таймер до следующего занятия.", Icons.Default.School)
                    Section.TASKS -> InfoScreen("Твои задачи", "Создавай задачи, назначай сроки и приоритеты. Локальное хранение и уведомления добавим следующим этапом.", Icons.Default.CheckCircle)
                    Section.STUDY -> InfoScreen("Учёба и ИИ", "Помощь с домашними заданиями, объяснениями и фотографиями. Для ИИ подключим защищённый сервер, ключи не будут храниться в APK.", Icons.Default.MenuBook)
                    Section.INFO -> InfoScreen("Информация", "Поиск по открытым источникам, сводки и проверка ссылок. Источники будут отображаться рядом с выводами.", Icons.Default.Public)
                    Section.PHONE -> InfoScreen("Управление телефоном", "Запуск приложений, будильники и системные действия через разрешённые Android API. Важные действия потребуют подтверждения.", Icons.Default.PhoneAndroid)
                    Section.GRAPH -> GraphScreen()
                }
            }
        }
    }
}

@Composable
private fun HomeScreen() {
    var prompt by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.fillMaxWidth().height(190.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF2D1750), Color(0xFF120E20))), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(88.dp).background(Purple.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Purple, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text("Джарвис на связи", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("Голосовой режим готовится", color = Muted, fontSize = 12.sp)
            }
        }
        Text("Чем займёмся?", color = Muted)
        OutlinedTextField(
            value = prompt, onValueChange = { prompt = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Напиши команду для Jarvis…") },
            trailingIcon = {
                IconButton(onClick = { prompt = "" }) { Icon(Icons.Default.Send, "Отправить", tint = Purple) }
            },
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF403451),
                focusedTextColor = Color.White, unfocusedTextColor = Color.White
            )
        )
        Text("Быстрый доступ", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Section.entries.drop(1).forEach { item ->
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).clickable { /* navigation handled by rail */ }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(item.icon, null, tint = Purple)
                Spacer(Modifier.width(12.dp))
                Text(item.title, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null, tint = Muted)
            }
        }
    }
}

@Composable
private fun InfoScreen(title: String, description: String, icon: ImageVector) {
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, tint = Purple, modifier = Modifier.size(38.dp))
        Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(description, color = Muted, lineHeight = 22.sp)
        Text("Статус: каркас модуля", color = Purple, fontSize = 12.sp)
    }
}

@Composable
private fun GraphScreen() {
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Исследование публичных связей", color = Muted)
        OutlinedTextField(firstName, { firstName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя") })
        OutlinedTextField(lastName, { lastName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Фамилия") })
        Button(
            onClick = { },
            enabled = firstName.isNotBlank() && lastName.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = Purple),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.AccountTree, null)
            Spacer(Modifier.width(8.dp))
            Text("Построить ветки")
        }
        Text("Пример структуры графа", fontWeight = FontWeight.Bold)
        GraphNode("Человек: имя и фамилия", "Центральный узел", true)
        GraphNode("Публичные профили", "Совпадения проверяются по источникам")
        GraphNode("Организации и проекты", "Только подтверждённые публичные связи")
        GraphNode("Публикации и упоминания", "Ссылки и даты публикаций")
        Text("Jarvis будет показывать источники и уровень уверенности. Частные адреса, телефоны, пароли и закрытые данные не собираются.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun GraphNode(title: String, subtitle: String, root: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(start = if (root) 0.dp else 22.dp)) {
        Box(Modifier.width(3.dp).height(48.dp).background(Purple, CircleShape))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 11.sp)
        }
    }
}

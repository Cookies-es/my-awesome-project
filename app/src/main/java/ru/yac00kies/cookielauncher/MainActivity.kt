package ru.yac00kies.cookielauncher
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

private data class LaunchApp(val label: String, val pkg: String, val icon: Drawable)
private data class AppFolder(val name: String, val packages: List<String>)

class MainActivity : ComponentActivity() {
    private lateinit var host: AppWidgetHost
    private lateinit var manager: AppWidgetManager
    private val widgetIds = mutableStateListOf<Int>()
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (id >= 0 && result.resultCode == RESULT_OK) {
            widgetIds.add(id)
            getSharedPreferences("cookie_launcher", MODE_PRIVATE).edit().putString("widgets", widgetIds.joinToString(",")).apply()
        } else if (id >= 0) host.deleteAppWidgetId(id)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = AppWidgetHost(this, 7301)
        manager = AppWidgetManager.getInstance(this)
        getSharedPreferences("cookie_launcher", MODE_PRIVATE).getString("widgets", "").orEmpty()
            .split(",").mapNotNull { it.toIntOrNull() }.forEach { widgetIds.add(it) }
        setContent { CookieLauncher(this, host, manager, widgetIds) }
    }
    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { host.stopListening(); super.onStop() }
    fun addWidget() {
        val id = host.allocateAppWidgetId()
        picker.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
    }
}

@Composable
private fun CookieLauncher(activity: MainActivity, host: AppWidgetHost, manager: AppWidgetManager, widgetIds: List<Int>) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("cookie_launcher", Context.MODE_PRIVATE) }
    var apps by remember { mutableStateOf(emptyList<LaunchApp>()) }
    var order by remember { mutableStateOf(prefs.getString("order", "").orEmpty().split("|").filter(String::isNotBlank)) }
    var page by remember { mutableStateOf("home") }
    var query by remember { mutableStateOf("") }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var iconStyle by remember { mutableStateOf(prefs.getString("shape", "Squircle") ?: "Squircle") }
    var iconScale by remember { mutableFloatStateOf(prefs.getFloat("scale", 1f)) }
    var listMode by remember { mutableStateOf(false) }
    var animation by remember { mutableStateOf(true) }
    var customNames by remember { mutableStateOf(prefs.getString("names", "").orEmpty()) }
    var folders by remember { mutableStateOf(readFolders(prefs.getString("folders", "").orEmpty())) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LaunchApp?>(null) }
    var openedFolder by remember { mutableStateOf<AppFolder?>(null) }

    fun refresh() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = context.packageManager.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val ai = ri.activityInfo ?: return@mapNotNull null
            LaunchApp(ri.loadLabel(context.packageManager).toString(), ai.packageName, ri.loadIcon(context.packageManager))
        }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
        apps = if (order.isEmpty()) found else found.sortedBy { val i = order.indexOf(it.pkg); if (i < 0) Int.MAX_VALUE else i }
    }
    LaunchedEffect(Unit) { refresh() }
    val bg = if (dark) Color(0xFF0D111B) else Color(0xFFF2F4F9)
    val panel = if (dark) Color(0xFF1A2130) else Color.White
    val fg = if (dark) Color(0xFFF5F6FC) else Color(0xFF171B25)
    val muted = if (dark) Color(0xFF9BA6BC) else Color(0xFF687186)

    fun saveOrder(list: List<LaunchApp>) {
        order = list.map { it.pkg }
        prefs.edit().putString("order", order.joinToString("|")).apply()
    }
    fun launch(app: LaunchApp) {
        val intent = context.packageManager.getLaunchIntentForPackage(app.pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opts = if (animation) android.app.ActivityOptions.makeCustomAnimation(context, android.R.anim.fade_in, android.R.anim.fade_out).toBundle() else null
        context.startActivity(intent, opts)
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF9A8CFF), background = bg, surface = panel) else lightColorScheme(primary = Color(0xFF6555C7), background = bg, surface = panel)) {
        Surface(Modifier.fillMaxSize(), color = bg) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("COOKIE", color = muted, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Text(when(page) { "apps" -> "Приложения"; "widgets" -> "Виджеты"; "settings" -> "Настройки"; else -> "Рабочий стол" }, color = fg, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { page = "settings" }) { Icon(Icons.Default.Settings, null, tint = fg) }
                }
                Spacer(Modifier.height(12.dp))
                when (page) {
                    "settings" -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Setting("Тёмная тема", "Сохраняет выбор на устройстве") { Switch(dark, { dark = it; prefs.edit().putBoolean("dark", it).apply() }) }
                        Setting("Анимация запуска", "Короткое системное появление") { Switch(animation, { animation = it }) }
                        Text("Форма иконок", color = fg, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Circle", "Squircle", "Rounded").forEach { FilterChip(iconStyle == it, { iconStyle = it; prefs.edit().putString("shape", it).apply() }, label = { Text(it) }) } }
                        Text("Размер иконок", color = fg, fontWeight = FontWeight.SemiBold)
                        Slider(iconScale, { iconScale = it; prefs.edit().putFloat("scale", it).apply() }, valueRange = .8f..1.25f)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(!listMode, { listMode = false }, label = { Text("Сетка") }); FilterChip(listMode, { listMode = true }, label = { Text("Список") }) }
                        Button(onClick = { showFolderDialog = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Folder, null); Spacer(Modifier.width(8.dp)); Text("Создать папку") }
                        Text("Перетаскивай иконки долгим нажатием. Долгое нажатие без движения открывает редактор подписи.", color = muted, fontSize = 12.sp)
                        Text("Cookie Launcher 1.0 • без постоянных фоновых служб", color = muted, fontSize = 11.sp)
                    }
                    "widgets" -> Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text("Системные виджеты Android", color = fg, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Button(onClick = { activity.addWidget() }) { Text("+ Добавить") } }
                        Spacer(Modifier.height(10.dp))
                        if (widgetIds.isEmpty()) Text("Добавляй часы, календарь, погоду и виджеты установленных приложений.", color = muted)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(widgetIds) { id ->
                                val info = manager.getAppWidgetInfo(id)
                                if (info != null) AndroidView(factory = { host.createView(it, id, info).apply { setAppWidget(id, info) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 360.dp))
                                TextButton(onClick = { host.deleteAppWidgetId(id); (widgetIds as? MutableList<Int>)?.remove(id); prefs.edit().putString("widgets", widgetIds.joinToString(",")).apply() }) { Text("Удалить виджет") }
                            }
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, null, tint = muted); Spacer(Modifier.width(8.dp))
                            BasicTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, textStyle = LocalTextStyle.current.copy(color = fg), decorationBox = { inner -> if (query.isEmpty()) Text("Поиск приложений", color = muted); inner() })
                        }
                        Spacer(Modifier.height(12.dp))
                        if (openedFolder != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(openedFolder!!.name, color = fg, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold); TextButton(onClick = { openedFolder = null }) { Text("Назад") } }
                            AppGrid(apps.filter { it.pkg in openedFolder!!.packages }, iconStyle, iconScale, customNames, fg, ::launch, { editing = it }, ::saveOrder, Modifier.weight(1f))
                        } else {
                            val showAll = page == "apps" || query.isNotBlank()
                            if (showAll) {
                                val filtered = apps.filter { (it.label + customName(customNames, it.pkg)).contains(query, true) }
                                if (listMode) LazyColumn(Modifier.weight(1f)) {
                                    items(filtered, key = { it.pkg }) { app ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(panel).clickable { launch(app) }.pointerInput(app.pkg) { detectTapGestures(onLongPress = { editing = app }) }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AppIcon(app, iconStyle, 42, iconScale); Spacer(Modifier.width(12.dp)); Text(customName(customNames, app.pkg).ifBlank { app.label }, color = fg)
                                        }
                                    }
                                } else AppGrid(filtered, iconStyle, iconScale, customNames, fg, ::launch, { editing = it }, ::saveOrder, Modifier.weight(1f))
                            } else {
                                Text("Избранное", color = fg, fontWeight = FontWeight.SemiBold)
                                val inFolders = folders.flatMap { it.packages }.toSet()
                                AppGrid(apps.filter { it.pkg !in inFolders }.take(12), iconStyle, iconScale, customNames, fg, ::launch, { editing = it }, ::saveOrder, Modifier.weight(1f))
                                folders.forEach { f -> TextButton(onClick = { openedFolder = f }) { Icon(Icons.Default.Folder, null); Spacer(Modifier.width(6.dp)); Text(f.name + " (" + f.packages.size + ")") } }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                NavigationBar(containerColor = panel, modifier = Modifier.clip(RoundedCornerShape(22.dp)).height(66.dp)) {
                    NavigationBarItem(page == "home", { page = "home"; query = ""; openedFolder = null }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Домой") })
                    NavigationBarItem(page == "apps", { page = "apps"; query = ""; openedFolder = null }, icon = { Icon(Icons.Default.Apps, null) }, label = { Text("Все") })
                    NavigationBarItem(page == "widgets", { page = "widgets" }, icon = { Icon(Icons.Default.Widgets, null) }, label = { Text("Виджеты") })
                }
            }
        }
    }

    if (editing != null) {
        var label by remember(editing) { mutableStateOf(customName(customNames, editing!!.pkg)) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Редактор иконки") }, text = { Column { Text(editing!!.label); OutlinedTextField(label, { label = it }, label = { Text("Название приложения") }) } },
            confirmButton = { TextButton(onClick = { val map = parseNames(customNames); if (label.isBlank()) map.remove(editing!!.pkg) else map[editing!!.pkg] = label; customNames = map.entries.joinToString(";") { it.key + "=" + it.value }; prefs.edit().putString("names", customNames).apply(); editing = null }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } })
    }
    if (showFolderDialog) {
        var folderName by remember { mutableStateOf("Новая папка") }
        var selected by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(onDismissRequest = { showFolderDialog = false }, title = { Text("Создать папку") },
            text = { Column(Modifier.heightIn(max = 420.dp)) { OutlinedTextField(folderName, { folderName = it }, label = { Text("Название") }); LazyColumn { items(apps) { app -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(app.pkg in selected, { selected = if (it) selected + app.pkg else selected - app.pkg }); Text(app.label, maxLines = 1) } } } } },
            confirmButton = { TextButton(onClick = { if (selected.size >= 2) { folders = folders + AppFolder(folderName.ifBlank { "Папка" }, selected.toList()); prefs.edit().putString("folders", writeFolders(folders)).apply() }; showFolderDialog = false }) { Text("Создать") } },
            dismissButton = { TextButton(onClick = { showFolderDialog = false }) { Text("Отмена") } })
    }
}

@Composable
private fun AppGrid(apps: List<LaunchApp>, shape: String, scale: Float, names: String, fg: Color, launch: (LaunchApp) -> Unit, edit: (LaunchApp) -> Unit, saveOrder: (List<LaunchApp>) -> Unit, modifier: Modifier) {
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    LazyVerticalGrid(GridCells.Fixed(4), modifier, verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        gridItems(apps, key = { it.pkg }) { app ->
            val x = if (dragKey == app.pkg) dx.roundToInt() else 0
            val y = if (dragKey == app.pkg) dy.roundToInt() else 0
            Column(Modifier.offset { IntOffset(x, y) }.pointerInput(app.pkg, apps) {
                detectDragGesturesAfterLongPress(onDragStart = { dragKey = app.pkg; dx = 0f; dy = 0f }, onDrag = { change, amount -> change.consume(); dx += amount.x; dy += amount.y }, onDragEnd = {
                    val from = apps.indexOfFirst { it.pkg == dragKey }
                    val to = (from + (dy / 100f).roundToInt() * 4 + (dx / 88f).roundToInt()).coerceIn(0, apps.lastIndex)
                    if (from >= 0 && from != to) { val changed = apps.toMutableList(); val item = changed.removeAt(from); changed.add(to, item); saveOrder(changed) }
                    dragKey = null; dx = 0f; dy = 0f
                }, onDragCancel = { dragKey = null })
            }.pointerInput(app.pkg) { detectTapGestures(onTap = { launch(app) }, onLongPress = { edit(app) }) }.padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(app, shape, 48, scale)
                Spacer(Modifier.height(5.dp))
                Text(customName(names, app.pkg).ifBlank { app.label }, color = fg, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}
@Composable
private fun AppIcon(app: LaunchApp, style: String, size: Int, scale: Float) {
    val shape = when (style) { "Circle" -> CircleShape; "Rounded" -> RoundedCornerShape(12.dp); else -> RoundedCornerShape(18.dp) }
    val s by animateFloatAsState(scale, label = "iconScale")
    val bitmap = remember(app.pkg) {
        val w = app.icon.intrinsicWidth.coerceAtLeast(1); val h = app.icon.intrinsicHeight.coerceAtLeast(1)
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> val c = Canvas(b); app.icon.setBounds(0, 0, c.width, c.height); app.icon.draw(c) }
    }
    Box(Modifier.size((size * s).dp).clip(shape).background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
        Image(bitmap.asImageBitmap(), app.label, Modifier.fillMaxSize().padding(3.dp))
    }
}
@Composable private fun Setting(title: String, sub: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp) }; control() }
}
private fun parseNames(raw: String): MutableMap<String, String> = raw.split(";").mapNotNull { val p = it.split("=", limit = 2); if (p.size == 2) p[0] to p[1] else null }.toMap().toMutableMap()
private fun customName(raw: String, pkg: String) = parseNames(raw)[pkg].orEmpty()
private fun writeFolders(fs: List<AppFolder>) = fs.joinToString("#") { it.name + "|" + it.packages.joinToString(",") }
private fun readFolders(raw: String): List<AppFolder> = raw.split("#").mapNotNull { val p = it.split("|", limit = 2); if (p.size != 2) null else AppFolder(p[0], p[1].split(",").filter(String::isNotBlank)) }

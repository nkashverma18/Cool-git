package com.coolgits

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.security.crypto.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import androidx.compose.ui.graphics.Color
import org.json.*

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    enableEdgeToEdge()
    val store = EncryptedSharedPreferences.create(this, "vault",
      MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
      EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
      EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    setContent {
      var dark by remember { mutableStateOf(store.getBoolean("dark", false)) }
      LaunchedEffect(dark) {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
      }
      val colors = if (dark) darkColorScheme(primary = BabyBlue, background = Night, surface = Night, onBackground = Cyan, onSurface = Cyan)
        else lightColorScheme(primary = Sapphire, background = Color.White, onBackground = Night, onSurface = Night)
      MaterialTheme(colors) {
        Surface(Modifier.fillMaxSize()) {
          var motion by remember { mutableStateOf(store.getBoolean("motion", true)) }
          CompositionLocalProvider(LocalMotion provides motion, LocalTextStyle provides TextStyle(fontWeight = FontWeight.Light, fontSize = 15.sp)) {
            App(store, dark, { motion = it; store.edit().putBoolean("motion", it).apply() }) { dark = it; store.edit().putBoolean("dark", it).apply() }
          }
        }
      }
    }
  }
}

@Composable fun App(store: android.content.SharedPreferences, dark: Boolean, setMotion: (Boolean) -> Unit, setDark: (Boolean) -> Unit) {
  val stack = remember { mutableStateListOf("home") }
  val scope = rememberCoroutineScope()
  var token by remember { mutableStateOf(store.getString("gh", "")!!) }
  var user by remember { mutableStateOf<JSONObject?>(null) }
  var repos by remember { mutableStateOf<List<String>?>(null) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }
  val pending = remember { mutableStateMapOf<String, List<Change>>() }
  val back = rememberGraphicsLayer()
  val motion = LocalMotion.current
  fun go(p: String) { if (stack.last() != p) stack.add(p) }
  fun <T> io(work: () -> T, done: (T) -> Unit) {
    scope.launch {
      busy = true; error = ""
      try { done(withContext(Dispatchers.IO) { work() }) }
      catch (e: Exception) { error = e.message ?: "Something went wrong" }
      busy = false
    }
  }
  fun login(t: String) = io({
    JSONObject(call("https://api.github.com/user", t)) to
      JSONArray(call("https://api.github.com/user/repos?sort=updated&per_page=100", t)).objects().map { it.getString("full_name") }
  }) { (u, r) -> user = u; repos = r; token = t; store.edit().putString("gh", t).apply() }
  LaunchedEffect(Unit) { if (token.isNotEmpty()) login(token) }
  BackHandler(stack.size > 1) { stack.removeAt(stack.lastIndex) }

  Box(Modifier.fillMaxSize()) {
  Column(Modifier.fillMaxSize().drawWithContent { back.record { this@drawWithContent.drawContent() }; drawLayer(back) }.lights(dark).systemBarsPadding().imePadding().padding(horizontal = 20.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
      Heading("Cool Gits", "Your repo, like a file manager")
      IconButton({ go("key") }) { Icon(Icons.Rounded.Key, "AI key") }
    }
    if (error.isNotEmpty()) Text(error, color = Cornflower)
    AnimatedContent(stack.last(), Modifier.weight(1f).padding(top = 16.dp),
      transitionSpec = { if (motion) slideInHorizontally { it / 3 } + fadeIn() togetherWith fadeOut() else EnterTransition.None togetherWith ExitTransition.None }, label = "page") { page ->
      Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
        when {
          page == "home" && user == null -> if (busy) Skeleton() else {
            var t by remember { mutableStateOf("") }
            Text("Sign in with a GitHub fine-grained token that has Contents read and write access.")
            OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), label = { Text("GitHub token") }, visualTransformation = PasswordVisualTransformation())
            Jelly("Sign in") { login(t.trim()) }
          }
          page == "home" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var q by remember { mutableStateOf("") }
            SearchPill(q) { q = it }
            LazyColumn(contentPadding = PaddingValues(bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
              itemsIndexed(repos.orEmpty().filter { it.contains(q, true) }, key = { _, r -> r }) { i, r ->
                val light = i % 3 == 2
                val ink = if (light) Night else Color.White
                Box(Modifier.animateItem().pop(i).tilt().fillMaxWidth().height(112.dp).clip(Leaf)
                  .background(Brush.linearGradient(when (i % 3) { 0 -> listOf(Sapphire, Cornflower); 1 -> listOf(Cornflower, BabyBlue); else -> listOf(Periwinkle, Cyan) }))
                  .clickable { go("repo:$r") }.padding(horizontal = 22.dp)) {
                  Text(r.substringAfter('/').take(1).uppercase(), Modifier.align(Alignment.CenterEnd), ink.copy(0.3f), fontFamily = Script, fontSize = 84.sp)
                  Column(Modifier.align(Alignment.CenterStart).padding(end = 64.dp)) {
                    Text(r.substringAfter('/'), color = ink, fontFamily = Cool, fontSize = 28.sp, maxLines = 1)
                    Text(r.substringBefore('/'), color = ink, fontSize = 13.sp)
                  }
                }
              }
            }
          }
          page.startsWith("repo:") -> Files(Repo(token, page.drop(5)), (store.getString("ai", "")!!) to (store.getString("model", "")!!), busy, pending[page].orEmpty(), { pending[page] = it }) { w, d -> io(w, d) }
          page == "profile" -> user?.let {
            AsyncImage(it.getString("avatar_url"), "Profile photo", Modifier.size(96.dp).clip(CircleShape))
            Text(it.optString("name").takeUnless { n -> n == "null" || n.isBlank() } ?: it.getString("login"), fontFamily = Cool, fontSize = 26.sp)
            Text("@" + it.getString("login"))
            Jelly("Hold to sign out", holdMs = 1200) { store.edit().remove("gh").apply(); token = ""; user = null; repos = null }
          } ?: Text("Sign in from Home to see your profile.")
          page == "settings" -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Dark mode"); SquashToggle(dark, setDark)
          }.also {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text("Animations"); SquashToggle(motion, setMotion) }
          }
          page == "key" -> {
            var k by remember { mutableStateOf("") }
            var result by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
            Text("Paste a Google, NVIDIA, Groq or OpenRouter key. It is stored encrypted on this phone.")
            OutlinedTextField(k, { k = it }, Modifier.fillMaxWidth(), label = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
            Jelly("Fetch models", busy) { val key = k.trim(); io({ checkAiKey(key) }) { result = it; store.edit().putString("ai", key).remove("model").apply() } }
            if (busy) Skeleton()
            result?.let { (p, m) ->
              Text("$p: ${m.size} models", fontFamily = Cool, fontSize = 20.sp)
              var model by remember { mutableStateOf(store.getString("model", "")!!) }
              Text("Tap a model to use it for AI edit")
              LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
                items(m) { Text(it, Modifier.fillMaxWidth().clickable { model = it; store.edit().putString("model", it).apply() }.padding(vertical = 10.dp),
                  color = if (it == model) Cornflower else LocalContentColor.current) }
              }
            }
          }
        }
      }
    }
  }
    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp)) { Hotbar(stack.last(), back) { go(it) } }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable fun Files(repo: Repo, ai: Pair<String, String>, busy: Boolean, staged: List<Change>, stage: (List<Change>) -> Unit,
  io: (() -> List<String>, (List<String>) -> Unit) -> Unit) {
  var files by remember { mutableStateOf<List<String>?>(null) }
  var picked by remember { mutableStateOf(setOf<String>()) }
  var target by remember { mutableStateOf("") }
  var query by remember { mutableStateOf("") }
  var note by remember { mutableStateOf("") }
  var saved by remember { mutableStateOf(false) }
  var dir by remember { mutableStateOf("") }
  BackHandler(dir.isNotEmpty()) { dir = dir.substringBeforeLast('/', "") }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val latest by rememberUpdatedState(staged)
  fun inFolder(name: String) = listOf(target.ifBlank { dir }.trim().trim('/'), name).filter(String::isNotEmpty).joinToString("/")
  val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
    scope.launch {
      try {
        val added = withContext(Dispatchers.IO) {
          uris.map { uri ->
            val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
              ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: error("Could not read a file name")
            val data = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            check(data.size < 20_000_000) { "Upload files under 20 MB" }
            Change("upload", inFolder(name), data = data)
          }
        }
        stage(latest + added); note = ""; saved = false
      } catch (e: Exception) { note = e.message ?: "Upload failed" }
    }
  }
  fun add(c: List<Change>) { stage(staged + c); picked = emptySet(); saved = false }
  LaunchedEffect(Unit) { io({ repo.files() }) { files = it } }
  var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
  var text by remember { mutableStateOf("") }
  var ask by remember { mutableStateOf("") }
  var message by remember { mutableStateOf("") }
  var making by remember { mutableStateOf<String?>(null) }
  var working by remember { mutableStateOf(false) }
  fun <T> task(work: () -> T, done: (T) -> Unit) {
    scope.launch {
      working = true; note = ""
      try { done(withContext(Dispatchers.IO) { work() }) } catch (e: Exception) { note = e.message ?: "Failed" }
      working = false
    }
  }
  fun exists(p: String) = files.orEmpty().any { it == p || it.startsWith("$p/") } || staged.any { it.path == p }
  val saveApk = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri ->
    if (uri != null) task({
      val tmp = java.io.File.createTempFile("app", ".apk")
      try {
        repo.downloadApk(tmp)
        context.contentResolver.openOutputStream(uri)!!.use { out -> tmp.inputStream().use { it.copyTo(out) } }
      } finally { tmp.delete() }
    }) { note = "APK saved" }
  }
  fun open(p: String) {
    if (!working) task({
      val (sha, data) = repo.read(p)
      val body = data.decodeToString()
      check(data.size < 200_000 && 0.toByte() !in data && body.toByteArray().contentEquals(data)) { "Only text files under 200 KB can be opened. Hold to select." }
      sha to body
    }) { (sha, body) -> editing = p to sha; text = body }
  }
  fun expanded() = picked.flatMap { p -> if (p.endsWith("/")) files.orEmpty().filter { it.startsWith(p) } else listOf(p) }.distinct()
  val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
  making?.let { kind ->
    var name by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { making = null }, title = { Text("New $kind") },
      text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
      confirmButton = { Jelly("Create") {
        val n = name.trim().trim('/')
        val path = if (dir.isEmpty()) n else "$dir/$n"
        if (n.isEmpty() || ".." in n.split('/')) note = "Enter a valid name"
        else if (exists(path)) note = "$path already exists"
        else if (kind == "folder") add(listOf(Change("upload", "$path/.gitkeep", data = ByteArray(0))))
        else { editing = path to ""; text = "" }
        making = null
      } })
  }
  val opened = editing
  if (opened != null) {
    val (path, sha) = opened
    BackHandler { editing = null }
    Column(Modifier.fillMaxSize().padding(bottom = 90.dp), Arrangement.spacedBy(8.dp)) {
      Text(path, fontFamily = Cool, fontSize = 20.sp)
      OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().weight(1f), enabled = !working,
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp))
      OutlinedTextField(ask, { ask = it }, Modifier.fillMaxWidth(), label = { Text("Ask AI (sends this file to your provider)") })
      if (note.isNotEmpty()) Text(note, color = Cornflower)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Jelly("AI edit", working) { if (ask.isNotBlank()) task({ askAi(ai.first, ai.second, ask, text) }) { text = it } }
        Jelly("Stage") {
          if (!working) {
            add(listOf(Change(if (sha.isEmpty()) "upload" else "edit", path, sha, text.toByteArray())))
            editing = null; note = ""
          }
        }
        Jelly("Cancel") { editing = null; note = "" }
      }
    }
    return
  }
  Column(Modifier.fillMaxSize().padding(bottom = 90.dp), Arrangement.spacedBy(8.dp)) {
    SearchPill(query) { query = it }
    BackHandler(picked.isNotEmpty()) { picked = emptySet() }
    Text("/$dir", fontFamily = Cool, fontSize = 20.sp, color = Cornflower)
    val list = files
    val used = staged.flatMap { listOf(it.path) + it.from }.toSet()
    if (list == null || busy) Box(Modifier.weight(1f)) { Skeleton() }
    else {
      val prefix = if (dir.isEmpty()) "" else "$dir/"
      val shown = if (query.isNotEmpty()) list.filter { it.contains(query, true) }
        else list.filter { it.startsWith(prefix) }
          .map { val rest = it.removePrefix(prefix); if ('/' in rest) prefix + rest.substringBefore('/') + "/" else it }
          .distinct().sortedBy { !it.endsWith("/") }
      LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(shown, key = { _, f -> f }) { i, f ->
          val folder = f.endsWith("/")
          val chosen = f in picked
          val blocked = if (folder) used.any { it.startsWith(f) } else f in used
          Row(Modifier.animateItem().pop(i).fillMaxWidth().clip(Leaf)
            .background(if (chosen) Sapphire.copy(0.55f) else Cornflower.copy(0.16f))
            .combinedClickable(
              onLongClick = {
                if (!blocked) {
                  haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                  picked = picked + f
                }
              },
              onClick = {
                if (picked.isNotEmpty()) { if (!blocked) picked = if (chosen) picked - f else picked + f }
                else if (folder) { dir = f.dropLast(1) }
                else if (f.endsWith(".zip", true)) { if (!blocked) picked = setOf(f) }
                else if (!blocked) { open(f) }
              })
            .padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (chosen) Icons.Rounded.CheckCircle else if (folder) Icons.Rounded.Folder else Icons.Rounded.Description, null, tint = Cornflower)
            val name = if (query.isEmpty()) f.removeSuffix("/").substringAfterLast('/') else f
            Text(if (f in used) "$name (staged)" else name, Modifier.padding(start = 14.dp))
          }
        }
      }
    }
    if (picked.isNotEmpty()) OutlinedTextField(target, { target = it }, Modifier.fillMaxWidth(), label = { Text("Move: folder ( / = root). Zip: name") }, singleLine = true)
    if (note.isNotEmpty()) Text(note, color = Cornflower)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Jelly("Upload") { upload.launch(arrayOf("*/*")) }
      Jelly("New folder") { making = "folder" }
      Jelly("New file") { making = "file" }
      val one = picked.singleOrNull()
      if (one != null && one.endsWith(".zip", true)) Jelly("Extract") {
        add(listOf(Change("extract", one.substringBeforeLast('/', ""), one, from = listOf(one))))
        note = "On save, files with the same name will be replaced"
      }
      Jelly("Get latest APK", working) { saveApk.launch("app.apk") }
      if (picked.isNotEmpty()) {
        Jelly("Move") {
          add(picked.flatMap { p ->
            val parent = p.removeSuffix("/").substringBeforeLast('/', "")
            val inside = if (p.endsWith("/")) files.orEmpty().filter { it.startsWith(p) } else listOf(p)
            inside.map { Change("move", it, inFolder(if (parent.isEmpty()) it else it.removePrefix("$parent/"))) }
          }.distinctBy { it.path })
        }
        Jelly("Zip") { val zip = target.trim().trim('/').ifEmpty { "archive" }.removeSuffix(".zip") + ".zip"
          add(listOf(Change("zip", if (dir.isEmpty()) zip else "$dir/$zip", from = expanded()))) }
        Jelly("Delete") { add(expanded().map { Change("delete", it) }) }
        Jelly("Cancel (${picked.size})") { picked = emptySet() }
      }
    }
    if (staged.isNotEmpty()) {
      Text(staged.groupBy { it.type }.map { "${it.value.size} ${it.key}" }.joinToString(", "))
      OutlinedTextField(message, { message = it }, Modifier.fillMaxWidth(), label = { Text("Commit message (optional)") }, singleLine = true)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Jelly("Hold to save changes", busy, holdMs = 1200) {
          val c = staged
          io({ repo.save(c, message); repo.files() }) { files = it; stage(emptyList()); saved = true }
        }
        Jelly("Discard") { stage(emptyList()) }
      }
    } else if (saved) Jelly("Saved", done = true) { saved = false }
  }
}

@Composable fun Hotbar(page: String, back: GraphicsLayer, go: (String) -> Unit) {
  val tabs = listOf("home" to Icons.Rounded.Home, "settings" to Icons.Rounded.Settings, "profile" to Icons.Rounded.Person)
  val index = tabs.indexOfFirst { it.first == page }.coerceAtLeast(0)
  val nav by rememberUpdatedState(go)
  BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(60.dp).glass(back)) {
    val w = maxWidth / 3
    val x by animateDpAsState(w * index, if (LocalMotion.current) spring(0.55f, 350f) else snap(), label = "pill")
    Box(Modifier.offset(x = x).width(w).fillMaxHeight().padding(5.dp).clip(CircleShape).background(Sapphire))
    Row(Modifier.fillMaxSize()
      .pointerInput(Unit) { detectTapGestures { nav(tabs[(it.x * 3 / size.width).toInt().coerceIn(0, 2)].first) } }
      .pointerInput(Unit) {
        var last = 0f
        detectHorizontalDragGestures(onDragEnd = { nav(tabs[(last * 3 / size.width).toInt().coerceIn(0, 2)].first) }) { c, _ -> last = c.position.x }
      }) {
      tabs.forEachIndexed { i, t ->
        Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
          Icon(t.second, t.first, tint = if (i == index && page == t.first) Cyan else Cornflower)
        }
      }
    }
  }
}

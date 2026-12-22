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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.security.crypto.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*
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
        else lightColorScheme(primary = Sapphire, background = androidx.compose.ui.graphics.Color.White, onBackground = Night, onSurface = Night)
      MaterialTheme(colors) {
        Surface(Modifier.fillMaxSize()) {
          CompositionLocalProvider(LocalTextStyle provides TextStyle(fontWeight = FontWeight.Light, fontSize = 15.sp)) {
            App(store, dark) { dark = it; store.edit().putBoolean("dark", it).apply() }
          }
        }
      }
    }
  }
}

@Composable fun App(store: android.content.SharedPreferences, dark: Boolean, setDark: (Boolean) -> Unit) {
  val stack = remember { mutableStateListOf("home") }
  val scope = rememberCoroutineScope()
  var token by remember { mutableStateOf(store.getString("gh", "")!!) }
  var user by remember { mutableStateOf<JSONObject?>(null) }
  var repos by remember { mutableStateOf<List<String>?>(null) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }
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

  Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 20.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
      Heading("Cool Gits", "Your repo, like a file manager")
      IconButton({ go("key") }) { Icon(Icons.Rounded.Key, "AI key") }
    }
    if (error.isNotEmpty()) Text(error, color = Cornflower)
    AnimatedContent(stack.last(), Modifier.weight(1f).padding(top = 16.dp),
      transitionSpec = { slideInHorizontally { it / 3 } + fadeIn() togetherWith fadeOut() }, label = "page") { page ->
      Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
        when {
          page == "home" && user == null -> if (busy) Skeleton() else {
            var t by remember { mutableStateOf("") }
            Text("Sign in with a GitHub fine-grained token that has Contents read and write access.")
            OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), label = { Text("GitHub token") }, visualTransformation = PasswordVisualTransformation())
            Jelly("Sign in") { login(t.trim()) }
          }
          page == "home" -> LazyColumn {
            items(repos.orEmpty()) { r -> Text(r, Modifier.fillMaxWidth().clickable { go("repo:$r") }.padding(vertical = 16.dp)) }
          }
          page.startsWith("repo:") -> Files(Repo(token, page.drop(5)), busy) { w, d -> io(w, d) }
          page == "profile" -> user?.let {
            AsyncImage(it.getString("avatar_url"), "Profile photo", Modifier.size(96.dp).clip(CircleShape))
            Text(it.optString("name").takeUnless { n -> n == "null" || n.isBlank() } ?: it.getString("login"), fontFamily = Cool, fontSize = 26.sp)
            Text("@" + it.getString("login"))
            Jelly("Hold to sign out", holdMs = 1200) { store.edit().remove("gh").apply(); token = ""; user = null; repos = null }
          } ?: Text("Sign in from Home to see your profile.")
          page == "settings" -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Dark mode"); Switch(dark, setDark)
          }
          page == "key" -> {
            var k by remember { mutableStateOf("") }
            var result by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
            Text("Paste a Google, NVIDIA, Groq or OpenRouter key. It is stored encrypted on this phone.")
            OutlinedTextField(k, { k = it }, Modifier.fillMaxWidth(), label = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
            Jelly("Fetch models", busy) { val key = k.trim(); io({ checkAiKey(key) }) { result = it; store.edit().putString("ai", key).apply() } }
            if (busy) Skeleton()
            result?.let { (p, m) ->
              Text("$p: ${m.size} models", fontFamily = Cool, fontSize = 20.sp)
              LazyColumn { items(m) { Text(it, Modifier.padding(vertical = 8.dp)) } }
            }
          }
        }
      }
    }
    Hotbar(stack.last()) { go(it) }
  }
}

@Composable fun Files(repo: Repo, busy: Boolean, io: (() -> List<String>, (List<String>) -> Unit) -> Unit) {
  var files by remember { mutableStateOf<List<String>?>(null) }
  var picked by remember { mutableStateOf(setOf<String>()) }
  var target by remember { mutableStateOf("") }
  var query by remember { mutableStateOf("") }
  fun run(a: String) {
    val p = picked; val t = target
    io({ repo.apply(a, p, t); repo.files() }) { files = it; picked = emptySet() }
  }
  LaunchedEffect(Unit) { io({ repo.files() }) { files = it } }
  OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search files") }, singleLine = true)
  val list = files
  if (list == null || busy) Skeleton()
  else LazyColumn(Modifier.fillMaxHeight(if (picked.isEmpty()) 1f else 0.6f)) {
    items(list.filter { it.contains(query, true) }, key = { it }) { f ->
      Row(Modifier.fillMaxWidth().clickable { picked = if (f in picked) picked - f else picked + f }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(f in picked, null); Text(f, Modifier.padding(12.dp))
      }
    }
  }
  if (picked.isNotEmpty() && !busy) {
    OutlinedTextField(target, { target = it }, Modifier.fillMaxWidth(), label = { Text("Folder to move to, or zip name") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Jelly("Move") { run("move") }
      Jelly("Zip") { if (target.isNotBlank()) run("zip") }
      Jelly("Hold to delete", holdMs = 1200) { run("delete") }
    }
  }
}

@Composable fun Hotbar(page: String, go: (String) -> Unit) {
  val tabs = listOf("home" to Icons.Rounded.Home, "settings" to Icons.Rounded.Settings, "profile" to Icons.Rounded.Person)
  val index = tabs.indexOfFirst { it.first == page }.coerceAtLeast(0)
  val nav by rememberUpdatedState(go)
  BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(60.dp).clip(CircleShape).background(Periwinkle.copy(0.35f))) {
    val w = maxWidth / 3
    val x by animateDpAsState(w * index, spring(0.55f, 350f), label = "pill")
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

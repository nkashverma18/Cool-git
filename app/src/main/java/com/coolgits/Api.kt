package com.coolgits

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.util.Base64
import java.util.zip.*

private val http = OkHttpClient.Builder().readTimeout(120, java.util.concurrent.TimeUnit.SECONDS).build()

fun call(url: String, token: String, method: String = "GET", body: JSONObject? = null): String {
  val req = Request.Builder().url(url).header("Authorization", "Bearer $token")
    .method(method, body?.toString()?.toRequestBody("application/json".toMediaType())).build()
  http.newCall(req).execute().use {
    check(it.isSuccessful) { "Request failed (${it.code})" }
    return it.body!!.string()
  }
}

fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

class Repo(private val token: String, name: String) {
  private val base = "https://api.github.com/repos/$name"
  private fun get(p: String) = JSONObject(call(base + p, token))
  private fun post(p: String, b: JSONObject) = JSONObject(call(base + p, token, "POST", b))
  private val branch by lazy { get("").getString("default_branch") }

  private fun snapshot(): Triple<String, String, List<JSONObject>> {
    val head = get("/git/ref/heads/$branch").getJSONObject("object").getString("sha")
    val tree = get("/git/commits/$head").getJSONObject("tree").getString("sha")
    val all = get("/git/trees/$tree?recursive=1")
    check(!all.getBoolean("truncated")) { "Repo is too large for this version" }
    return Triple(head, tree, all.getJSONArray("tree").objects().filter { it.getString("type") == "blob" })
  }

  fun read(path: String): Pair<String, ByteArray> {
    val f = snapshot().third.first { it.getString("path") == path }
    check(f.optLong("size") < 20_000_000) { "File is over 20 MB" }
    val sha = f.getString("sha")
    return sha to Base64.getMimeDecoder().decode(get("/git/blobs/$sha").getString("content"))
  }

  fun files() = snapshot().third.map { it.getString("path") }

  private fun entry(path: String, mode: String, sha: Any) =
    JSONObject().put("path", path).put("mode", mode).put("type", "blob").put("sha", sha)

  /** All staged changes go into one commit, never forced. */
  fun save(changes: List<Change>, message: String) {
    val (head, tree, all) = snapshot()
    val old = all.associateBy { it.getString("path") }
    val taken = old.keys.toMutableSet()
    val out = JSONArray()
    fun src(p: String) = old[p] ?: error("$p changed on GitHub. Refresh first.")
    fun free(p: String) = check(taken.add(p)) { "$p already exists" }
    fun blob(b: ByteArray) = post("/git/blobs", JSONObject().put("encoding", "base64")
      .put("content", Base64.getEncoder().encodeToString(b))).getString("sha")
    changes.forEach { c ->
      when (c.type) {
        "delete" -> out.put(entry(c.path, src(c.path).getString("mode"), JSONObject.NULL))
        "move" -> {
          val f = src(c.path); free(c.to)
          out.put(entry(c.to, f.getString("mode"), f.getString("sha")))
          out.put(entry(c.path, f.getString("mode"), JSONObject.NULL))
        }
        "edit" -> {
          val f = src(c.path)
          check(f.getString("sha") == c.to) { "${c.path} changed on GitHub. Discard and edit again." }
          out.put(entry(c.path, f.getString("mode"), blob(c.data!!)))
        }
        "upload" -> { free(c.path); out.put(entry(c.path, "100644", blob(c.data!!))) }
        "zip" -> {
          free(c.path)
          check(c.from.sumOf { src(it).optLong("size") } < 20_000_000) { "Zip under 20 MB at a time" }
          val bytes = java.io.ByteArrayOutputStream()
          ZipOutputStream(bytes).use { zip ->
            c.from.forEach {
              zip.putNextEntry(ZipEntry(it))
              zip.write(Base64.getMimeDecoder().decode(get("/git/blobs/" + src(it).getString("sha")).getString("content")))
            }
          }
          out.put(entry(c.path, "100644", blob(bytes.toByteArray())))
        }
      }
    }
    val newTree = post("/git/trees", JSONObject().put("base_tree", tree).put("tree", out)).getString("sha")
    val commit = post("/git/commits", JSONObject().put("message", message.ifBlank { "Cool Gits: ${changes.size} change(s)" })
      .put("tree", newTree).put("parents", JSONArray().put(head))).getString("sha")
    call("$base/git/refs/heads/$branch", token, "PATCH", JSONObject().put("sha", commit))
  }
}

class Change(val type: String, val path: String, val to: String = "", val data: ByteArray? = null, val from: List<String> = emptyList())

private fun provider(key: String) = when {
  key.startsWith("AIza") || key.startsWith("AQ.") -> "Google" to "https://generativelanguage.googleapis.com/v1beta/openai"
  key.startsWith("nvapi-") -> "NVIDIA" to "https://integrate.api.nvidia.com/v1"
  key.startsWith("gsk_") -> "Groq" to "https://api.groq.com/openai/v1"
  key.startsWith("sk-or-") -> "OpenRouter" to "https://openrouter.ai/api/v1"
  else -> error("Add a Google, NVIDIA, Groq or OpenRouter key first")
}

/** Returns provider name and its models. */
fun checkAiKey(key: String): Pair<String, List<String>> {
  val (name, url) = provider(key)
  if (name == "OpenRouter") call("$url/key", key)
  return name to JSONObject(call("$url/models", key)).getJSONArray("data").objects().map { it.getString("id") }
}

fun askAi(key: String, model: String, instruction: String, file: String): String {
  val url = provider(key).second
  check(model.isNotEmpty()) { "Tap the key icon, fetch models and pick one" }
  fun msg(role: String, text: String) = JSONObject().put("role", role).put("content", text)
  val body = JSONObject().put("model", model.removePrefix("models/")).put("messages", JSONArray()
    .put(msg("system", "Edit the file as asked. Reply with the full new file only, no explanation, no code fences."))
    .put(msg("user", "Instruction: $instruction\n\nFile:\n$file")))
  val choice = JSONObject(call("$url/chat/completions", key, "POST", body)).getJSONArray("choices").getJSONObject(0)
  check(choice.optString("finish_reason") != "length") { "AI reply was cut off. Try a smaller file." }
  val out = choice.getJSONObject("message").getString("content")
  return if (out.startsWith("```")) out.substringAfter('\n').substringBeforeLast("```") else out
}

fun unzip(bytes: ByteArray): List<Pair<String, ByteArray>> {
  val out = mutableListOf<Pair<String, ByteArray>>()
  var total = 0
  ZipInputStream(bytes.inputStream()).use { zip ->
    val buf = ByteArray(8192)
    while (true) {
      val e = zip.nextEntry ?: break
      val parts = e.name.split('/')
      if (e.isDirectory || e.name.startsWith("/") || ".." in parts || ".git" in parts) continue
      val data = java.io.ByteArrayOutputStream()
      while (true) {
        val n = zip.read(buf)
        if (n < 0) break
        total += n
        check(total < 20_000_000) { "Zip is over 20 MB when opened" }
        data.write(buf, 0, n)
      }
      out.add(e.name to data.toByteArray())
      check(out.size <= 200) { "Zip has more than 200 files" }
    }
  }
  check(out.isNotEmpty()) { "No files found in this zip" }
  return out
}

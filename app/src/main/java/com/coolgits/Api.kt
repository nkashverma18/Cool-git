package com.coolgits

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.util.Base64
import java.util.zip.*

private val http = OkHttpClient()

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

  fun files() = snapshot().third.map { it.getString("path") }

  private fun entry(path: String, mode: String, sha: Any) =
    JSONObject().put("path", path).put("mode", mode).put("type", "blob").put("sha", sha)

  /** All staged changes go into one commit, never forced. */
  fun save(changes: List<Change>) {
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
    val commit = post("/git/commits", JSONObject().put("message", "Cool Gits: ${changes.size} change(s)")
      .put("tree", newTree).put("parents", JSONArray().put(head))).getString("sha")
    call("$base/git/refs/heads/$branch", token, "PATCH", JSONObject().put("sha", commit))
  }
}

class Change(val type: String, val path: String, val to: String = "", val data: ByteArray? = null, val from: List<String> = emptyList())

/** Returns provider name and its models. */
fun checkAiKey(key: String): Pair<String, List<String>> {
  val (name, url) = when {
    key.startsWith("AIza") || key.startsWith("AQ.") -> "Google" to "https://generativelanguage.googleapis.com/v1beta/openai/models"
    key.startsWith("nvapi-") -> "NVIDIA" to "https://integrate.api.nvidia.com/v1/models"
    key.startsWith("gsk_") -> "Groq" to "https://api.groq.com/openai/v1/models"
    key.startsWith("sk-or-") -> "OpenRouter" to "https://openrouter.ai/api/v1/models"
    else -> error("Only Google, NVIDIA, Groq or OpenRouter keys work")
  }
  if (name == "OpenRouter") call("https://openrouter.ai/api/v1/key", key)
  return name to JSONObject(call(url, key)).getJSONArray("data").objects().map { it.getString("id") }
}

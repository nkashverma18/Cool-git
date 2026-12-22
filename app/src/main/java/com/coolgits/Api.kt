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

  /** action: delete, move (target = folder) or zip (target = zip name). One commit, never forced. */
  fun apply(action: String, paths: Set<String>, target: String) {
    val (head, tree, all) = snapshot()
    val picked = all.filter { it.getString("path") in paths }
    check(picked.size == paths.size) { "Files changed on GitHub. Refresh first." }
    val taken = all.map { it.getString("path") }.toMutableSet()
    val out = JSONArray()
    fun free(p: String) = check(taken.add(p)) { "$p already exists" }
    when (action) {
      "delete" -> picked.forEach { out.put(entry(it.getString("path"), it.getString("mode"), JSONObject.NULL)) }
      "move" -> picked.forEach {
        val old = it.getString("path")
        val new = listOf(target.trim('/'), old.substringAfterLast('/')).filter(String::isNotEmpty).joinToString("/")
        free(new)
        out.put(entry(new, it.getString("mode"), it.getString("sha")))
        out.put(entry(old, it.getString("mode"), JSONObject.NULL))
      }
      "zip" -> {
        val name = target.trim('/').removeSuffix(".zip") + ".zip"
        free(name)
        check(picked.sumOf { it.optLong("size") } < 20_000_000) { "Select under 20 MB" }
        val bytes = java.io.ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
          picked.forEach {
            zip.putNextEntry(ZipEntry(it.getString("path")))
            zip.write(Base64.getMimeDecoder().decode(get("/git/blobs/" + it.getString("sha")).getString("content")))
          }
        }
        val blob = post("/git/blobs", JSONObject().put("encoding", "base64").put("content", Base64.getEncoder().encodeToString(bytes.toByteArray())))
        out.put(entry(name, "100644", blob.getString("sha")))
      }
    }
    val newTree = post("/git/trees", JSONObject().put("base_tree", tree).put("tree", out)).getString("sha")
    val commit = post("/git/commits", JSONObject().put("message", "Cool Gits: $action ${paths.size} file(s)")
      .put("tree", newTree).put("parents", JSONArray().put(head))).getString("sha")
    call("$base/git/refs/heads/$branch", token, "PATCH", JSONObject().put("sha", commit))
  }
}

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

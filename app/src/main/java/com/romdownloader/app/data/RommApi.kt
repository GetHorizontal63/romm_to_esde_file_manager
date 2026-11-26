package com.romdownloader.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class RommException(val code: Int, message: String) : IOException(message)

/** Connection details used to build an authenticated client. */
data class ServerConfig(
    val baseUrl: String,
    val authMode: AuthMode,
    val username: String,
    val password: String,
    val token: String,
    val trustAllCerts: Boolean,
) {
    companion object {
        fun from(s: AppSettings) = ServerConfig(normalizeUrl(s.serverUrl), s.authMode, s.username, s.password, s.token, s.trustAllCerts)

        /** Accepts "192.168.1.5:8080", "romm.lan", "https://x/api/" etc. */
        fun normalizeUrl(raw: String): String {
            var u = raw.trim().trimEnd('/')
            if (u.isEmpty()) return u
            if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "http://$u"
            if (u.endsWith("/api", true)) u = u.dropLast(4)
            return u.trimEnd('/')
        }
    }
}

/**
 * Thin client for the RomM REST API (tested against RomM 3.x – 5.x shapes).
 * Auth is sent on every request: HTTP Basic for username/password, Bearer for API client tokens.
 */
class RommApi(val config: ServerConfig) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val base: HttpUrl = config.baseUrl.toHttpUrl()

    private val authInterceptor = Interceptor { chain ->
        val req = chain.request()
        // Only attach credentials to our own server (cover art may be hosted elsewhere).
        if (req.url.host != base.host || req.header("Authorization") != null) return@Interceptor chain.proceed(req)
        val header = when (config.authMode) {
            AuthMode.PASSWORD -> if (config.username.isNotEmpty()) Credentials.basic(config.username, config.password, Charsets.UTF_8) else null
            AuthMode.TOKEN -> if (config.token.isNotEmpty()) "Bearer ${config.token}" else null
        }
        chain.proceed(if (header != null) req.newBuilder().header("Authorization", header).build() else req)
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(authInterceptor)
        .apply { if (config.trustAllCerts) trustAll(this) }
        .build()

    /** Same client with long read timeouts for multi-GB transfers. */
    val downloadClient: OkHttpClient = client.newBuilder()
        .readTimeout(10, TimeUnit.MINUTES)
        .retryOnConnectionFailure(true)
        .build()

    fun url(path: String): HttpUrl.Builder = base.newBuilder().addPathSegments(path.trimStart('/'))

    /** Turns a RomM resource path ("/assets/romm/resources/...") or absolute URL into a loadable URL. */
    fun resolveAsset(pathOrUrl: String?): String? {
        if (pathOrUrl.isNullOrBlank()) return null
        if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) return pathOrUrl
        val p = pathOrUrl.trimStart('/')
        // Newer RomM returns paths relative to the resources dir; older ones include /assets/romm/resources.
        val full = if (p.startsWith("assets/")) p else "assets/romm/resources/$p"
        return "${config.baseUrl}/$full"
    }

    private suspend fun call(req: Request): JsonElement = withContext(Dispatchers.IO) {
        client.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw RommException(r.code, errorText(r.code, body))
            if (body.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(body)
        }
    }

    private fun errorText(code: Int, body: String): String {
        val detail = runCatching { (json.parseToJsonElement(body) as JsonObject).str("detail") }.getOrNull()
        return when (code) {
            401 -> "Invalid credentials" + (detail?.let { " ($it)" } ?: "")
            403 -> "Permission denied" + (detail?.let { " ($it)" } ?: "")
            404 -> detail ?: "Not found"
            else -> "Server error $code" + (detail?.let { ": $it" } ?: "")
        }
    }

    private fun get(path: String, q: Map<String, Any?> = emptyMap()) =
        Request.Builder().url(url(path).apply {
            q.forEach { (k, v) ->
                when (v) {
                    null -> {}
                    is Iterable<*> -> v.forEach { if (it != null) addQueryParameter(k, it.toString()) } // repeated params
                    else -> addQueryParameter(k, v.toString())
                }
            }
        }.build()).get().build()

    // ------------------------------------------------------------------ endpoints

    /** Returns the server version string, or throws when the server isn't a RomM instance. */
    suspend fun heartbeat(): String {
        val o = call(get("api/heartbeat")) as? JsonObject ?: throw IOException("Unexpected heartbeat response")
        return o.obj("SYSTEM")?.str("VERSION") ?: o.str("VERSION") ?: "unknown"
    }

    suspend fun me(): RommUser {
        val o = call(get("api/users/me")) as? JsonObject
        if (o == null || o.int("id") == null) throw RommException(401, "Not signed in – check your credentials")
        return RommUser.parse(o)
    }

    suspend fun platforms(): List<RommPlatform> = call(get("api/platforms")).objects().map(RommPlatform::parse)

    suspend fun roms(
        platformId: Int? = null,
        search: String? = null,
        offset: Int = 0,
        limit: Int = 60,
        orderBy: String = "name",
        orderDir: String = "asc",
        extra: Map<String, Any?> = emptyMap(),
    ): RomPage {
        val q = linkedMapOf<String, Any?>(
            "platform_ids" to platformId, // RomM 4+
            "platform_id" to platformId,  // RomM 3.x
            "search_term" to search?.takeIf { it.isNotBlank() },
            "offset" to offset, "limit" to limit,
            "order_by" to orderBy, "order_dir" to orderDir,
            "with_char_index" to false, "with_filter_values" to false, "with_rom_id_index" to false,
        )
        q.putAll(extra)
        return when (val e = call(get("api/roms", q))) {
            is JsonArray -> RomPage(e.objects().map(Rom::parse), e.size) // pre-pagination servers
            is JsonObject -> {
                val items = e.arr("items")?.objects().orEmpty().map(Rom::parse)
                RomPage(items, e.int("total") ?: (offset + items.size))
            }
            else -> RomPage(emptyList(), 0)
        }
    }

    suspend fun rom(id: Int): Rom = Rom.parse(call(get("api/roms/$id")) as JsonObject)

    /** Updates the signed-in user's tracking data for a ROM. Only non-null fields are sent. */
    suspend fun updateRomUser(
        romId: Int,
        props: Map<String, Any?>,
        updateLastPlayed: Boolean = false,
    ): RomUserProps {
        val data = buildJsonObject {
            props.forEach { (k, v) ->
                when (v) {
                    is Boolean -> put(k, v)
                    is Number -> put(k, v)
                    is String -> put(k, v)
                    null -> put(k, kotlinx.serialization.json.JsonNull)
                }
            }
        }
        // RomM 4+/5 read the fields at the top level; RomM 3.x read them from "data". Send both.
        val body = JsonObject(data + ("data" to data))
        val u = url("api/roms/$romId/props").apply { if (updateLastPlayed) addQueryParameter("update_last_played", "true") }.build()
        val req = Request.Builder().url(u)
            .put(json.encodeToString(JsonElement.serializer(), body).toRequestBody("application/json".toMediaType()))
            .build()
        return RomUserProps.parse(call(req) as? JsonObject)
    }

    suspend fun setRaUsername(userId: Int, raUsername: String) {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("ra_username", raUsername).build()
        call(Request.Builder().url(url("api/users/$userId").build()).put(form).build())
    }

    /** Asks RomM to re-pull the user's RetroAchievements progression. */
    suspend fun refreshAchievements(userId: Int) {
        val body = """{"incremental": false}""".toRequestBody("application/json".toMediaType())
        call(Request.Builder().url(url("api/users/$userId/ra/refresh").build()).post(body).build())
    }

    /** Opens a streaming download of a ROM's content. Caller must close the response. */
    fun openContent(rom: Rom): Response {
        // Multi-file ROMs are served as an on-the-fly zip; the path segment names that zip.
        val name = if (rom.multiFile) "${rom.fsName}.zip" else rom.fsName
        val u = url("api/roms/${rom.id}/content").addPathSegment(name).build()
        val r = downloadClient.newCall(Request.Builder().url(u).get().build()).execute()
        if (!r.isSuccessful) {
            val code = r.code
            val body = r.body?.string().orEmpty()
            r.close()
            throw RommException(code, errorText(code, body))
        }
        return r
    }

    /**
     * Streams one file of a ROM by its file id. Unlike the ROM content route, this doesn't depend on
     * RomM's "file on disk" flag, which can be stale and makes the main route 404 for real files.
     */
    fun openFileContent(file: RomFile): Response {
        val u = url("api/roms/${file.id}/files/content").addPathSegment(file.name).build()
        val r = downloadClient.newCall(Request.Builder().url(u).get().build()).execute()
        if (!r.isSuccessful) {
            val code = r.code
            val body = r.body?.string().orEmpty()
            r.close()
            throw RommException(code, errorText(code, body))
        }
        return r
    }

    companion object {
        private fun trustAll(b: OkHttpClient.Builder) {
            val tm = object : X509TrustManager {
                override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) {}
                override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(tm), SecureRandom()) }
            b.sslSocketFactory(ctx.socketFactory, tm).hostnameVerifier { _, _ -> true }
        }
    }
}


package com.metrolist.shared.friends

import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.settings.Settings
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import kotlinx.serialization.json.*
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Fill in from your Firebase project (see docs/FRIENDS_SETUP.md). Neither value is a secret. */
object FriendsConfig {
    const val API_KEY = "AIzaSyBIK87v0RIJLGB6yW-SKZevbxrCQOBSupo"
    const val DATABASE_URL = "https://glyphtunes-7b7cb-default-rtdb.asia-southeast1.firebasedatabase.app"
    val ready get() = API_KEY.isNotBlank() && DATABASE_URL.isNotBlank()
}

data class Friend(val uid: String, val name: String, val now: SongItem?, val nowAt: Long, val recent: List<SongItem>, val photo: String? = null)

data class SharedAlbum(val id: String, val title: String, val artist: String, val art: String?)

data class ChatMessage(val id: String, val from: String, val text: String, val song: SongItem?, val album: SharedAlbum?)

object FriendsClient {
    private val http by lazy { createHttpClient() }
    private var token = ""
    private var tokenUntil = 0L

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private suspend fun send(method: HttpMethod, url: String, body: String? = null, type: String = "application/json"): JsonElement {
        val response =
            http.request(url) {
                this.method = method
                if (body != null) {
                    header("Content-Type", type)
                    setBody(body)
                }
            }
        check(response.status.isSuccess()) {
            val reason = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(response.bodyAsText())?.groupValues?.get(1)
            "Server refused the request (${reason ?: response.status.value})"
        }
        return Json.parseToJsonElement(response.bodyAsText())
    }

    private fun JsonElement?.text(key: String) = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull

    private suspend fun signIn() {
        if (now() < tokenUntil) return
        val saved = Settings.shared.friendsRefresh
        check(saved.isNotBlank()) { "Log in first" }
        val result =
            send(
                HttpMethod.Post,
                "https://securetoken.googleapis.com/v1/token?key=${FriendsConfig.API_KEY}",
                "grant_type=refresh_token&refresh_token=$saved",
                "application/x-www-form-urlencoded",
            )
        token = result.text("id_token")!!
        tokenUntil = now() + 50 * 60_000
    }

    private suspend fun db(method: HttpMethod, path: String, body: JsonElement? = null, query: String = ""): JsonElement {
        signIn()
        return send(method, "${FriendsConfig.DATABASE_URL.trimEnd('/')}/$path.json?auth=$token$query", body?.toString())
    }

    private val me get() = Settings.shared.friendsUid

    /** Logs in or registers. An older guest profile is upgraded, so its friends and chats stay. */
    suspend fun login(email: String, password: String, create: Boolean) {
        val oldUid = me
        val upgrade = create && Settings.shared.friendsEmail.isBlank() && Settings.shared.friendsRefresh.isNotBlank()
        if (upgrade) signIn()
        val action = if (create) "signUp" else "signInWithPassword"
        val body =
            buildJsonObject {
                put("email", email)
                put("password", password)
                put("returnSecureToken", true)
                if (upgrade) put("idToken", token)
            }
        val result =
            runCatching { send(HttpMethod.Post, "https://identitytoolkit.googleapis.com/v1/accounts:$action?key=${FriendsConfig.API_KEY}", body.toString()) }
                .getOrElse { error((if (create) "Couldn't create the account. " else "Couldn't log in. ") + it.message.orEmpty()) }
        token = result.text("idToken")!!
        tokenUntil = now() + 50 * 60_000
        Settings.shared.friendsRefresh = result.text("refreshToken")!!
        Settings.shared.friendsUid = result.text("localId")!!
        val user = db(HttpMethod.Get, "users/$me") as? JsonObject
        Settings.shared.friendsName = user.text("name").orEmpty()
        Settings.shared.friendsCode = user.text("code") ?: if (me == oldUid) Settings.shared.friendsCode else ""
        Settings.shared.friendsEmail = email
        if (Settings.shared.friendsName.isNotBlank()) syncProfile()
    }

    /** The photo is the one from the Google account signed in to YouTube Music. */
    suspend fun syncProfile() {
        db(
            HttpMethod.Patch,
            "users/$me",
            buildJsonObject {
                put("code", Settings.shared.friendsCode)
                put("photo", Settings.shared.accountThumbnail)
            },
        )
    }

    fun logout() {
        token = ""
        tokenUntil = 0
        Settings.shared.friendsRefresh = ""
        Settings.shared.friendsEmail = ""
        Settings.shared.friendsUid = ""
        Settings.shared.friendsName = ""
        Settings.shared.friendsCode = ""
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun claim(name: String) {
        signIn()
        val code = Uuid.random().toHexString().take(8).uppercase()
        runCatching { db(HttpMethod.Put, "names/$name", JsonPrimitive(me)) }.getOrElse { error("Couldn't claim that name. It may be taken.") }
        db(HttpMethod.Put, "codes/$code", JsonPrimitive(me))
        db(HttpMethod.Patch, "users/$me", buildJsonObject { put("name", name) })
        Settings.shared.friendsCode = code
        Settings.shared.friendsName = name
        syncProfile()
    }

    suspend fun addFriend(code: String) {
        signIn()
        val uid = (db(HttpMethod.Get, "codes/$code") as? JsonPrimitive)?.contentOrNull ?: error("No one has that code")
        check(uid != me) { "That's your own code" }
        db(HttpMethod.Put, "friends/$uid/$me", JsonPrimitive(code))
        db(HttpMethod.Put, "friends/$me/$uid", JsonPrimitive("1"))
    }

    suspend fun removeFriend(uid: String) {
        db(HttpMethod.Delete, "friends/$me/$uid")
        db(HttpMethod.Delete, "friends/$uid/$me")
    }

    private fun SongItem.toJson() =
        buildJsonObject {
            put("id", id)
            put("title", title)
            put("artist", artists.joinToString { it.name })
            put("art", thumbnail.orEmpty())
        }

    private fun song(json: JsonElement?): SongItem? {
        val id = json.text("id") ?: return null
        return SongItem(
            id = id,
            title = json.text("title").orEmpty(),
            thumbnail = json.text("art"),
            artists = listOf(ArtistTiny(null, json.text("artist").orEmpty())),
            album = null,
        )
    }

    suspend fun friends(): List<Friend> {
        signIn()
        val ids = (db(HttpMethod.Get, "friends/$me") as? JsonObject)?.keys.orEmpty()
        return ids.mapNotNull { uid ->
            // A friend who removed you is no longer readable, so skip them.
            val user = runCatching { db(HttpMethod.Get, "users/$uid") as? JsonObject }.getOrNull() ?: return@mapNotNull null
            Friend(
                uid = uid,
                name = user.text("name") ?: return@mapNotNull null,
                now = song(user["now"]),
                nowAt = user["now"].text("at")?.toLongOrNull() ?: 0,
                photo = user.text("photo"),
                recent = (user["recent"] as? JsonArray)?.mapNotNull(::song).orEmpty(),
            )
        }
    }

    fun isLive(friend: Friend) = friend.now != null && now() - friend.nowAt < 6 * 60_000

    suspend fun publish(current: SongItem) {
        if (!FriendsConfig.ready || Settings.shared.friendsEmail.isBlank() || Settings.shared.friendsName.isBlank() || !Settings.shared.friendsShareActivity) return
        signIn()
        val old = (db(HttpMethod.Get, "users/$me/recent") as? JsonArray).orEmpty()
        val entry = current.toJson()
        val recent = (listOf(entry) + old.filter { it.text("id") != current.id }).take(10)
        db(
            HttpMethod.Patch,
            "users/$me",
            buildJsonObject {
                put("now", JsonObject(entry + ("at" to JsonPrimitive(now()))))
                put("recent", JsonArray(recent))
            },
        )
    }

    suspend fun stopSharing() {
        signIn()
        db(HttpMethod.Delete, "users/$me/now")
        db(HttpMethod.Delete, "users/$me/recent")
    }

    private fun chat(friend: String) = "chats/" + listOf(me, friend).sorted().joinToString("_")

    suspend fun messages(friend: String, limit: Int = 60): List<ChatMessage> {
        signIn()
        val result = db(HttpMethod.Get, chat(friend), query = "&orderBy=%22%24key%22&limitToLast=$limit") as? JsonObject
        return result?.entries?.sortedBy { it.key }?.map { (id, value) ->
            val fields = value as JsonObject
            ChatMessage(id, value.text("from").orEmpty(), value.text("text").orEmpty(), song(fields["song"]), album(fields["album"]))
        }.orEmpty()
    }

    private fun album(json: JsonElement?): SharedAlbum? {
        val id = json.text("id") ?: return null
        return SharedAlbum(id, json.text("title").orEmpty(), json.text("artist").orEmpty(), json.text("art"))
    }

    suspend fun message(friend: String, text: String, song: SongItem? = null, album: SharedAlbum? = null) {
        signIn()
        db(
            HttpMethod.Post,
            chat(friend),
            buildJsonObject {
                put("from", me)
                put("text", text)
                if (song != null) put("song", song.toJson())
                if (album != null) {
                    put(
                        "album",
                        buildJsonObject {
                            put("id", album.id)
                            put("title", album.title)
                            put("artist", album.artist)
                            put("art", album.art.orEmpty())
                        },
                    )
                }
            },
        )
    }
}

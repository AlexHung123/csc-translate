package com.csc.translate.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

@Serializable
data class RelayPicture(
    val phase: String,
    val direction: String,
    val displayMode: String,
    val typeScale: String,
    val englishPace: String = "medium",
    val englishLetterMs: Int = 50,
    val sourceText: String,
    val targetText: String,
    val paused: Boolean,
    val status: String,
)

data class RelayRoom(
    val id: String,
    val watchUrl: String,
)

fun captionFork(old: String, new: String): Pair<Int, String> {
    val n = minOf(old.length, new.length)
    var i = 0
    while (i < n && old[i] == new[i]) i++
    if (i > 0 && i < new.length && new[i].isLowSurrogate() && new[i - 1].isHighSurrogate()) {
        i--
    }
    return i to new.substring(i)
}

fun captionFields(
    picture: RelayPicture,
    roomId: String? = null,
    passcode: String = "",
    lastSource: String? = null,
    lastTarget: String? = null,
    fullText: Boolean = true,
): MutableMap<String, JsonElement> {
    val fields = mutableMapOf<String, JsonElement>(
        "phase" to JsonPrimitive(picture.phase),
        "direction" to JsonPrimitive(picture.direction),
        "displayMode" to JsonPrimitive(picture.displayMode),
        "typeScale" to JsonPrimitive(picture.typeScale),
        "englishPace" to JsonPrimitive(picture.englishPace),
        "englishLetterMs" to JsonPrimitive(picture.englishLetterMs),
        "paused" to JsonPrimitive(picture.paused),
        "status" to JsonPrimitive(picture.status),
        "passcode" to JsonPrimitive(passcode),
    )
    if (!roomId.isNullOrBlank()) fields["id"] = JsonPrimitive(roomId)
    if (fullText) {
        fields["sourceText"] = JsonPrimitive(picture.sourceText)
        fields["targetText"] = JsonPrimitive(picture.targetText)
        return fields
    }
    addCaptionSide(fields, "source", "sourceText", lastSource, picture.sourceText)
    addCaptionSide(fields, "target", "targetText", lastTarget, picture.targetText)
    return fields
}

private fun addCaptionSide(
    fields: MutableMap<String, JsonElement>,
    forkKey: String,
    textKey: String,
    last: String?,
    next: String,
) {
    if (last == null) {
        fields[textKey] = JsonPrimitive(next)
        return
    }
    if (last == next) return
    val (at, text) = captionFork(last, next)
    fields[forkKey] = JsonObject(
        mapOf(
            "at" to JsonPrimitive(at),
            "text" to JsonPrimitive(text),
        ),
    )
}

class RelayClient(
    private val client: OkHttpClient,
    private val json: Json,
) {
    fun open(baseUrl: String, roomId: String, passcode: String, picture: RelayPicture): RelayRoom {
        val created = json.decodeFromString<RelayCreated>(
            post(sessionsUrl(baseUrl), captionFields(picture, roomId, passcode, fullText = true)),
        )
        val id = created.id.trim().ifBlank { roomId.trim() }
        if (id.isEmpty()) error("relay returned an empty room")
        val watch = created.watchUrl.trim().ifBlank { "${baseUrl.trimEnd('/')}/watch/$id" }
        return RelayRoom(id = id, watchUrl = watch)
    }

    fun update(
        baseUrl: String,
        room: String,
        passcode: String,
        picture: RelayPicture,
        lastSource: String? = null,
        lastTarget: String? = null,
    ) {
        post(
            "${sessionsUrl(baseUrl)}/$room",
            captionFields(
                picture,
                passcode = passcode,
                lastSource = lastSource,
                lastTarget = lastTarget,
                fullText = false,
            ),
        )
    }

    private fun post(url: String, fields: Map<String, JsonElement>): String {
        val body = JsonObject(fields).toString().toRequestBody(JSON)
        val request = Request.Builder().url(url).post(body).build()
        val call = client.newCall(request)
        call.timeout().timeout(4, TimeUnit.SECONDS)
        return call.execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("relay HTTP ${response.code}")
            text
        }
    }

    private fun sessionsUrl(baseUrl: String): String = "${baseUrl.trim().trimEnd('/')}/sessions"

    @Serializable
    private data class RelayCreated(
        val id: String = "",
        val watchUrl: String = "",
    )

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

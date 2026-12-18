package com.projectzest.site

import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Thin OkHttp WebSocket wrapper for the Worker's chat Durable Object. Callbacks arrive on OkHttp threads. */
class ChatClient(
    private val handleOpen: () -> Unit,
    private val handleFrame: (JSONObject) -> Unit,
    private val handleClosed: (code: Int) -> Unit,
) {
    private val client = Http.client.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
    @Volatile private var ws: WebSocket? = null
    @Volatile private var generation = 0

    val isOpen: Boolean get() = ws != null

    fun connect() {
        close()
        val gen = ++generation
        // The Worker rejects sockets without the site's Origin.
        val req = Request.Builder().url(BuildConfig.WS_URL).header("Origin", Cfg.SITE).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { if (gen == generation) handleOpen() }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != generation) return
                try { handleFrame(JSONObject(text)) } catch (_: Exception) { /* ignore bad frame */ }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (gen == generation) { ws = null; handleClosed(code) }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (gen == generation) { ws = null; handleClosed(-1) }
            }
        })
    }

    fun send(o: JSONObject): Boolean = ws?.send(o.toString()) ?: false

    fun close() {
        generation++
        ws?.close(1000, null)
        ws = null
    }
}

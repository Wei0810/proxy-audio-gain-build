package app.schwabtrader

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Schwab streamer (WebSocket): Level 1 equity quotes plus Level 2 books when the account is entitled. */
class Streamer(
    private val api: SchwabApi,
    private val scope: CoroutineScope,
    private val listener: Listener,
) {
    interface Listener {
        fun onL1(symbol: String, fields: JSONObject)
        fun onBook(symbol: String, bids: List<BookLevel>, asks: List<BookLevel>)
        fun onStatus(connected: Boolean)
    }

    private val http = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    private var ws: WebSocket? = null
    private var job: Job? = null
    private var info: StreamerInfo? = null
    @Volatile private var symbol = ""
    @Volatile private var loggedIn = false
    @Volatile private var lastMsg = 0L
    @Volatile private var backoff = 2000L
    private var reqId = 1

    fun start(sym: String) {
        symbol = sym
        if (job?.isActive == true) {
            if (loggedIn) subscribe()
            return
        }
        job = scope.launch { runLoop() }
    }

    fun setSymbol(sym: String) {
        symbol = sym
        if (loggedIn) subscribe()
    }

    fun stop() {
        job?.cancel()
        job = null
        ws?.cancel()
        ws = null
        loggedIn = false
        listener.onStatus(false)
    }

    private suspend fun runLoop() {
        while (scope.isActive) {
            try {
                val i = info ?: api.streamerInfo().also { info = it }
                val token = api.token()
                connect(i, token)
                lastMsg = System.currentTimeMillis()
                while (ws != null && System.currentTimeMillis() - lastMsg < 45_000L) delay(5_000L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthExpired) {
                listener.onStatus(false)
                return
            } catch (e: Exception) {
                // fall through to reconnect
            }
            ws?.cancel()
            ws = null
            loggedIn = false
            listener.onStatus(false)
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(30_000L)
        }
    }

    private fun connect(i: StreamerInfo, token: String) {
        val req = Request.Builder().url(i.url).build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val p = JSONObject()
                    .put("Authorization", token)
                    .put("SchwabClientChannel", i.channel)
                    .put("SchwabClientFunctionId", i.functionId)
                send(webSocket, "ADMIN", "LOGIN", p)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handle(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (ws === webSocket) ws = null
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (ws === webSocket) ws = null
            }
        })
    }

    private fun send(w: WebSocket, service: String, command: String, params: JSONObject) {
        val i = info ?: return
        val r = JSONObject()
            .put("service", service)
            .put("requestid", (reqId++).toString())
            .put("command", command)
            .put("SchwabClientCustomerId", i.customerId)
            .put("SchwabClientCorrelId", i.correlId)
            .put("parameters", params)
        w.send(JSONObject().put("requests", JSONArray().put(r)).toString())
    }

    private fun subscribe() {
        val w = ws ?: return
        val s = symbol
        if (s.isEmpty()) return
        send(w, "LEVELONE_EQUITIES", "SUBS", JSONObject().put("keys", s).put("fields", "0,1,2,3,4,5,8,10,11,12,17,18,42"))
        for (svc in listOf("NASDAQ_BOOK", "NYSE_BOOK")) {
            send(w, svc, "SUBS", JSONObject().put("keys", s).put("fields", "0,1,2,3"))
        }
    }

    private fun handle(text: String) {
        lastMsg = System.currentTimeMillis()
        val j = try { JSONObject(text) } catch (e: Exception) { return }

        j.optJSONArray("response")?.let { arr ->
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                if (r.optString("service") == "ADMIN" && r.optString("command") == "LOGIN") {
                    if (r.optJSONObject("content")?.optInt("code", -1) == 0) {
                        loggedIn = true
                        backoff = 2000L
                        listener.onStatus(true)
                        subscribe()
                    } else {
                        ws?.cancel()
                    }
                }
            }
        }

        j.optJSONArray("data")?.let { arr ->
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                val service = d.optString("service")
                val content = d.optJSONArray("content") ?: continue
                for (k in 0 until content.length()) {
                    val c = content.optJSONObject(k) ?: continue
                    val key = c.optString("key")
                    when (service) {
                        "LEVELONE_EQUITIES" -> listener.onL1(key, c)
                        "NASDAQ_BOOK", "NYSE_BOOK" -> {
                            val bids = parseBook(c.optJSONArray("2"))
                            val asks = parseBook(c.optJSONArray("3"))
                            if (bids.isNotEmpty() || asks.isNotEmpty()) listener.onBook(key, bids, asks)
                        }
                    }
                }
            }
        }
    }

    private fun parseBook(a: JSONArray?): List<BookLevel> {
        if (a == null) return emptyList()
        val out = ArrayList<BookLevel>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val p = o.d("0")
            if (p > 0) out += BookLevel(p, o.d("1"))
        }
        return out
    }
}

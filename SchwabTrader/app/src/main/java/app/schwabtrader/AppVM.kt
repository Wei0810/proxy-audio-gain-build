package app.schwabtrader

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class AppVM(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    val api = SchwabApi(store)

    // ---- session / navigation ----
    var loggedIn by mutableStateOf(store.refreshToken != null)
    var inWebLogin by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var online by mutableStateOf(true)
    var tab by mutableStateOf(Tab.TRADE)
    var tradeSub by mutableStateOf(TradeSub.ORDER)
    var showSettings by mutableStateOf(false)

    // ---- settings ----
    var tradingEnabled by mutableStateOf(store.tradingEnabled)
    var redUp by mutableStateOf(store.redUp)

    // ---- market data ----
    var symbol by mutableStateOf(store.lastSymbol)
    var quote by mutableStateOf<Quote?>(null)
    var candles by mutableStateOf<List<Candle>>(emptyList())
    var tf by mutableStateOf(TF.M5)
    var bids by mutableStateOf<List<BookLevel>>(emptyList())
    var asks by mutableStateOf<List<BookLevel>>(emptyList())
    var streamOn by mutableStateOf(false)
    val watchlist = mutableStateListOf<String>().apply { addAll(store.watchlist.split(",").filter { it.isNotBlank() }) }
    var watchQuotes by mutableStateOf<Map<String, Quote>>(emptyMap())
    val indexSymbols = listOf("\$SPX", "\$DJI", "\$COMPX")

    // ---- market tab ----
    var moverIndex by mutableStateOf("\$SPX")
    var moverUp by mutableStateOf(true)
    var movers by mutableStateOf<List<Quote>>(emptyList())

    // ---- account ----
    var accounts by mutableStateOf<List<Acct>>(emptyList())
    var balances by mutableStateOf<Balances?>(null)
    var positions by mutableStateOf<List<Position>>(emptyList())
    var orders by mutableStateOf<List<OrderInfo>>(emptyList())

    private var fg = false
    private var loopJob: Job? = null
    private var flushJob: Job? = null
    private val pend = ConcurrentHashMap<String, Double>()
    @Volatile private var pendBook: Pair<List<BookLevel>, List<BookLevel>>? = null

    private val streamer = Streamer(api, viewModelScope, object : Streamer.Listener {
        override fun onL1(symbol: String, fields: JSONObject) {
            if (symbol != this@AppVM.symbol) return
            for (k in fields.keys()) {
                if (k.length <= 2 && k[0].isDigit()) {
                    val v = fields.optDouble(k, Double.NaN)
                    if (!v.isNaN()) pend[k] = v
                }
            }
        }

        override fun onBook(symbol: String, bids: List<BookLevel>, asks: List<BookLevel>) {
            if (symbol == this@AppVM.symbol) pendBook = bids to asks
        }

        override fun onStatus(connected: Boolean) {
            viewModelScope.launch { streamOn = connected }
        }
    })

    init {
        if (loggedIn) viewModelScope.launch { guarded { bootstrap() } }
    }

    // =============== lifecycle ===============

    fun setForeground(f: Boolean) {
        fg = f
        if (f && loggedIn) startLoop() else loopJob?.cancel()
        updateStreaming()
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            var n = 0
            while (isActive) {
                guarded(show = false) { tick(n) }
                n++
                delay(1000)
            }
        }
    }

    private suspend fun tick(n: Int) {
        when (tab) {
            Tab.HOME -> if (n % 5 == 0) refreshWatch()
            Tab.MARKET -> if (n % 30 == 0) refreshMovers()
            Tab.TRADE -> {
                if (!streamOn && n % 3 == 0) refreshQuote()
                if (n % 10 == 0) refreshCandles()
                if (n % 20 == 0) refreshAccount()
            }
            Tab.PORTFOLIO -> if (n % 10 == 0) refreshAccount()
        }
    }

    /** Streaming only runs while the Trade tab is visible, to save battery and API quota. */
    private fun updateStreaming() {
        val should = fg && loggedIn && tab == Tab.TRADE
        if (should) {
            streamer.start(symbol)
            if (flushJob?.isActive != true) {
                flushJob = viewModelScope.launch {
                    while (isActive) {
                        delay(300)
                        flush()
                    }
                }
            }
        } else {
            streamer.stop()
            flushJob?.cancel()
            pend.clear()
            pendBook = null
        }
    }

    private fun flush() {
        pendBook?.let { (b, a) ->
            pendBook = null
            bids = b
            asks = a
        }
        if (pend.isEmpty()) return
        val q = quote ?: run { pend.clear(); return }
        val p = HashMap(pend)
        pend.clear()
        fun g(k: String, d: Double) = p[k] ?: d
        val last = g("3", q.last)
        quote = q.copy(
            bid = g("1", q.bid), ask = g("2", q.ask), last = last,
            bidSize = g("4", q.bidSize), askSize = g("5", q.askSize),
            volume = g("8", q.volume), high = g("10", q.high), low = g("11", q.low),
            close = g("12", q.close), open = g("17", q.open),
            change = g("18", q.change), changePct = g("42", q.changePct),
        )
        mergeLive(last)
    }

    private fun mergeLive(price: Double) {
        val c = candles
        if (c.isEmpty() || price <= 0) return
        val l = c.last()
        if (l.c == price && price <= l.h && price >= l.lo) return
        candles = c.dropLast(1) + l.copy(c = price, h = maxOf(l.h, price), lo = minOf(l.lo, price))
    }

    private suspend fun <T> guarded(show: Boolean = true, block: suspend () -> T): T? = try {
        val r = block()
        online = true
        r
    } catch (e: CancellationException) {
        throw e
    } catch (e: AuthExpired) {
        loggedIn = false
        loopJob?.cancel()
        updateStreaming()
        message = "授權已過期，請重新登入"
        null
    } catch (e: ApiError) {
        if (show) message = e.message
        null
    } catch (e: Exception) {
        online = false
        if (show) message = "網路錯誤：${e.message ?: e.javaClass.simpleName}"
        null
    }

    // =============== login ===============

    fun startWebLogin(key: String, secret: String, callback: String) {
        store.appKey = key.trim()
        store.appSecret = secret.trim()
        store.callback = callback.trim().ifEmpty { "https://127.0.0.1" }
        inWebLogin = true
    }

    fun completeLogin(input: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.exchangeCode(input)
                loggedIn = true
                inWebLogin = false
                message = "登入成功"
                guarded { bootstrap() }
                if (fg) startLoop()
                updateStreaming()
            } catch (e: Exception) {
                inWebLogin = false
                message = "登入失敗：${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun logout() {
        store.clearLogin()
        loggedIn = false
        loopJob?.cancel()
        updateStreaming()
        balances = null; positions = emptyList(); orders = emptyList()
        showSettings = false
    }

    val refreshDaysLeft: Double
        get() = if (store.refreshAt == 0L) 0.0 else 7.0 - (System.currentTimeMillis() - store.refreshAt) / 86_400_000.0

    // =============== data ===============

    private suspend fun bootstrap() {
        val accts = api.accountNumbers()
        accounts = accts
        if (accts.none { it.hash == store.accountHash }) store.accountHash = accts.firstOrNull()?.hash
        refreshWatch()
        refreshQuote()
        refreshCandles()
        refreshAccount()
    }

    private suspend fun refreshWatch() {
        watchQuotes = api.quotes(watchlist.toList() + indexSymbols)
    }

    private suspend fun refreshQuote() {
        api.quotes(listOf(symbol))[symbol]?.let {
            quote = it
            mergeLive(it.last)
        }
    }

    private suspend fun refreshCandles() {
        val s = symbol
        val t = tf
        val list = api.history(s, t)
        if (s == symbol && t == tf && list.isNotEmpty()) {
            candles = list
            quote?.let { mergeLive(it.last) }
        }
    }

    private suspend fun refreshAccount() {
        val hash = store.accountHash ?: return
        val (b, p) = api.account(hash)
        balances = b
        positions = p
        orders = api.orders(hash)
    }

    private suspend fun refreshMovers() {
        val syms = api.movers(moverIndex, if (moverUp) "PERCENT_CHANGE_UP" else "PERCENT_CHANGE_DOWN")
        val qs = api.quotes(syms.take(10))
        movers = syms.take(10).mapNotNull { qs[it] }
    }

    fun selectTab(t: Tab) {
        tab = t
        updateStreaming()
        viewModelScope.launch {
            guarded {
                when (t) {
                    Tab.HOME -> refreshWatch()
                    Tab.MARKET -> refreshMovers()
                    Tab.TRADE -> { refreshQuote(); refreshCandles(); refreshAccount() }
                    Tab.PORTFOLIO -> refreshAccount()
                }
            }
        }
    }

    fun openSymbol(s: String) {
        setSymbol(s, goTrade = true)
    }

    fun setSymbol(raw: String, goTrade: Boolean = false) {
        val u = raw.trim().uppercase()
        if (u.isEmpty()) return
        viewModelScope.launch {
            guarded {
                val q = api.quotes(listOf(u))[u]
                if (q == null) {
                    message = "找不到代號 $u"
                    return@guarded
                }
                symbol = u
                store.lastSymbol = u
                quote = q
                candles = emptyList()
                bids = emptyList(); asks = emptyList()
                pend.clear(); pendBook = null
                if (goTrade) { tab = Tab.TRADE; tradeSub = TradeSub.ORDER }
                updateStreaming()
                streamer.setSymbol(u)
                refreshCandles()
            }
        }
    }

    fun setTf(t: TF) {
        tf = t
        candles = emptyList()
        viewModelScope.launch { guarded { refreshCandles() } }
    }

    fun setMover(index: String, up: Boolean) {
        moverIndex = index
        moverUp = up
        movers = emptyList()
        viewModelScope.launch { guarded { refreshMovers() } }
    }

    fun addWatch(raw: String) {
        val u = raw.trim().uppercase()
        if (u.isEmpty() || u in watchlist) return
        viewModelScope.launch {
            guarded {
                if (api.quotes(listOf(u))[u] == null) { message = "找不到代號 $u"; return@guarded }
                watchlist.add(u)
                store.watchlist = watchlist.joinToString(",")
                refreshWatch()
            }
        }
    }

    fun removeWatch(s: String) {
        watchlist.remove(s)
        store.watchlist = watchlist.joinToString(",")
    }

    // =============== settings ===============

    fun updateTradingEnabled(v: Boolean) { tradingEnabled = v; store.tradingEnabled = v }
    fun updateRedUp(v: Boolean) { redUp = v; store.redUp = v }
    fun chooseAccount(hash: String) {
        store.accountHash = hash
        viewModelScope.launch { guarded { refreshAccount() } }
    }
    val accountHash: String? get() = store.accountHash

    // =============== orders ===============

    fun submitOrder(buy: Boolean, qty: Int, limit: Double?, extended: Boolean, tp: Double?, sl: Double?) {
        val hash = store.accountHash
        if (hash == null) { message = "尚未取得帳戶"; return }
        if (!tradingEnabled) { message = "下單功能未啟用"; return }
        val json = OrderBuilder.build(symbol, buy, qty, limit, extended, tp, sl)
        viewModelScope.launch {
            busy = true
            guarded {
                val id = api.placeOrder(hash, json)
                message = "委託已送出（#$id）"
                refreshAccount()
            }
            busy = false
        }
    }

    fun cancelOrder(id: Long) {
        val hash = store.accountHash ?: return
        viewModelScope.launch {
            guarded {
                api.cancelOrder(hash, id)
                message = "已送出取消 #$id"
                refreshAccount()
            }
        }
    }

    fun refreshOrdersNow() {
        viewModelScope.launch { guarded { refreshAccount() } }
    }
}

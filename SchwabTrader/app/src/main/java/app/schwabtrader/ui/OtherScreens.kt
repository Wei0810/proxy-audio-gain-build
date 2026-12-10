package app.schwabtrader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.schwabtrader.AppVM
import app.schwabtrader.Quote
import app.schwabtrader.fmtMoney
import app.schwabtrader.fmtPct
import app.schwabtrader.fmtPrice
import app.schwabtrader.fmtQty
import app.schwabtrader.fmtSigned
import app.schwabtrader.fmtVol
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuoteRow(q: Quote, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
    val ud = LocalUpDown.current
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(q.symbol, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(q.desc, color = C.sub, fontSize = 12.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(fmtPrice(q.last), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(
                fmtPct(q.changePct), color = Color.White, fontSize = 12.sp,
                modifier = Modifier.background(pnlColor(q.changePct, ud).let { if (q.changePct == 0.0) C.card2 else it }, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun HomeScreen(vm: AppVM) {
    var add by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("大盤", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in vm.indexSymbols) {
                val q = vm.watchQuotes[s]
                val ud = LocalUpDown.current
                CardBox(Modifier.weight(1f)) {
                    Text(s.removePrefix("$"), color = C.sub, fontSize = 12.sp)
                    Text(if (q != null) fmtMoney(q.last) else "--", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(if (q != null) fmtPct(q.changePct) else "", color = pnlColor(q?.changePct ?: 0.0, ud), fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 8.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("自選", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { add = true }) { Text("＋ 新增") }
        }
        Text("點選進入交易，長按移除", color = C.sub, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp))
        for (s in vm.watchlist) {
            val q = vm.watchQuotes[s] ?: Quote(s)
            QuoteRow(q, onClick = { vm.openSymbol(s) }, onLong = { remove = s })
        }
        Spacer(Modifier.height(24.dp))
    }
    if (add) SymbolDialog("新增自選", "例如 TSLA", onDismiss = { add = false }) { vm.addWatch(it); add = false }
    remove?.let { s ->
        AlertDialog(
            onDismissRequest = { remove = null }, containerColor = C.card,
            title = { Text("移除 $s？") },
            confirmButton = { TextButton(onClick = { vm.removeWatch(s); remove = null }) { Text("移除") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("取消") } },
        )
    }
}

@Composable
fun MarketScreen(vm: AppVM) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("市場排行", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(horizontal = 6.dp)) {
            for ((label, sym) in listOf("S&P 500" to "\$SPX", "道瓊" to "\$DJI", "那斯達克" to "\$COMPX")) Pill(label, vm.moverIndex == sym) { vm.setMover(sym, vm.moverUp) }
        }
        Row(Modifier.padding(horizontal = 6.dp)) {
            Pill("漲幅榜", vm.moverUp) { vm.setMover(vm.moverIndex, true) }
            Pill("跌幅榜", !vm.moverUp) { vm.setMover(vm.moverIndex, false) }
        }
        if (vm.movers.isEmpty()) Text("載入中…（盤後可能無資料）", color = C.sub, modifier = Modifier.padding(16.dp))
        for (q in vm.movers) QuoteRow(q, onClick = { vm.openSymbol(q.symbol) })
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun PortfolioScreen(vm: AppVM) {
    val ud = LocalUpDown.current
    val b = vm.balances
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("投資組合", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Settings, "設定", tint = C.sub, modifier = Modifier.clickable { vm.showSettings = true }.padding(8.dp))
        }
        CardBox(Modifier.fillMaxWidth()) {
            Text("帳戶淨值 USD", color = C.sub, fontSize = 12.sp)
            Text(if (b != null) fmtMoney(b.liquidation) else "--", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) { Text("可用資金", color = C.sub, fontSize = 12.sp); Text(if (b != null) fmtMoney(b.available) else "--") }
                Column(Modifier.weight(1f)) { Text("現金", color = C.sub, fontSize = 12.sp); Text(if (b != null) fmtMoney(b.cash) else "--") }
                val dayTotal = vm.positions.sumOf { it.dayPl }
                Column(Modifier.weight(1f)) { Text("今日損益", color = C.sub, fontSize = 12.sp); Text(fmtSigned(dayTotal), color = pnlColor(dayTotal, ud)) }
            }
        }
        Text("持倉", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (vm.positions.isEmpty()) Text("沒有持倉", color = C.sub)
        for (p in vm.positions) {
            CardBox(Modifier.fillMaxWidth().clickable { vm.openSymbol(p.symbol) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.symbol, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("${fmtQty(p.qty)} 股 ・ 均價 ${fmtPrice(p.avg)}", color = C.sub, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(fmtMoney(p.value), fontWeight = FontWeight.Medium)
                        Text("${fmtSigned(p.pl)}", color = pnlColor(p.pl, ud), fontSize = 13.sp)
                        Text("今日 ${String.format(Locale.US, "%+.2f%%", p.dayPlPct)}", color = pnlColor(p.dayPl, ud), fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun SettingsScreen(vm: AppVM) {
    var confirmTrade by remember { mutableStateOf(false) }
    val days = vm.refreshDaysLeft
    Column(Modifier.fillMaxSize().background(C.bg).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("設定", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.showSettings = false }) { Text("完成") }
        }
        CardBox(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("啟用下單功能", fontWeight = FontWeight.Medium)
                    Text("預設關閉（僅看盤）。開啟後每筆委託仍需二次確認。", color = C.sub, fontSize = 12.sp)
                }
                Switch(vm.tradingEnabled, { if (it) confirmTrade = true else vm.updateTradingEnabled(false) }, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
            }
        }
        CardBox(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("紅漲綠跌", fontWeight = FontWeight.Medium)
                    Text("關閉為綠漲紅跌（與參考截圖相同）", color = C.sub, fontSize = 12.sp)
                }
                Switch(vm.redUp, { vm.updateRedUp(it) }, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
            }
        }
        if (vm.accounts.size > 1) CardBox(Modifier.fillMaxWidth()) {
            Text("交易帳戶", fontWeight = FontWeight.Medium)
            for (a in vm.accounts) {
                Row(Modifier.fillMaxWidth().clickable { vm.chooseAccount(a.hash) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("****" + a.number.takeLast(4), modifier = Modifier.weight(1f))
                    if (a.hash == vm.accountHash) Text("使用中", color = C.green, fontSize = 12.sp)
                }
            }
        }
        CardBox(Modifier.fillMaxWidth()) {
            Text("授權狀態", fontWeight = FontWeight.Medium)
            Text(
                if (days > 0) "Refresh token 約剩 ${String.format(Locale.US, "%.1f", days)} 天，到期後需重新登入。" else "授權已到期或尚未登入。",
                color = if (days in 0.0..1.0) C.red else C.sub, fontSize = 13.sp,
            )
        }
        OutlinedButton(onClick = { vm.logout() }, Modifier.fillMaxWidth()) { Text("登出並清除授權", color = C.red) }
    }
    if (confirmTrade) {
        AlertDialog(
            onDismissRequest = { confirmTrade = false }, containerColor = C.card,
            title = { Text("啟用下單？") },
            text = { Text("啟用後，這個 App 可以用你的嘉信帳戶送出真實委託。請確認你了解風險，並自行對每筆委託負責。") },
            confirmButton = { TextButton(onClick = { vm.updateTradingEnabled(true); confirmTrade = false }) { Text("我了解，啟用") } },
            dismissButton = { TextButton(onClick = { confirmTrade = false }) { Text("取消") } },
        )
    }
}

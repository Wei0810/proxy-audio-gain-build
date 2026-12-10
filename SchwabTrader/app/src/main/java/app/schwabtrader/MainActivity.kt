package app.schwabtrader

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.schwabtrader.ui.AppTheme
import app.schwabtrader.ui.C
import app.schwabtrader.ui.HomeScreen
import app.schwabtrader.ui.LocalUpDown
import app.schwabtrader.ui.LoginScreen
import app.schwabtrader.ui.MarketScreen
import app.schwabtrader.ui.PortfolioScreen
import app.schwabtrader.ui.SettingsScreen
import app.schwabtrader.ui.TradeScreen
import app.schwabtrader.ui.WebLoginScreen

class MainActivity : ComponentActivity() {
    private val vm: AppVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        setContent { AppRoot(vm) }
    }

    override fun onStart() { super.onStart(); vm.setForeground(true) }
    override fun onStop() { super.onStop(); vm.setForeground(false) }
}

@Composable
private fun AppRoot(vm: AppVM) {
    val ud = if (vm.redUp) Pair(C.red, C.green) else Pair(C.green, C.red)
    AppTheme {
        CompositionLocalProvider(LocalUpDown provides ud) {
            val snack = remember { SnackbarHostState() }
            LaunchedEffect(vm.message) {
                vm.message?.let { snack.showSnackbar(it); vm.message = null }
            }
            Box(Modifier.fillMaxSize().background(C.bg)) {
                when {
                    !vm.loggedIn && vm.inWebLogin -> WebLoginScreen(vm)
                    !vm.loggedIn -> LoginScreen(vm)
                    vm.showSettings -> SettingsScreen(vm)
                    else -> MainScaffold(vm)
                }
                SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp))
            }
        }
    }
}

@Composable
private fun MainScaffold(vm: AppVM) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
            when (vm.tab) {
                Tab.HOME -> HomeScreen(vm)
                Tab.MARKET -> MarketScreen(vm)
                Tab.TRADE -> TradeScreen(vm)
                Tab.PORTFOLIO -> PortfolioScreen(vm)
            }
        }
        Row(Modifier.fillMaxWidth().background(C.card).navigationBarsPadding()) {
            for (t in Tab.entries) {
                val sel = vm.tab == t
                Column(
                    Modifier.weight(1f).clickable { vm.selectTab(t) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        t.label, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel) C.text else C.sub,
                        modifier = Modifier.background(if (sel) C.card2 else C.card, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

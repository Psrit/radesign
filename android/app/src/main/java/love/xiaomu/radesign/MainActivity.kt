package love.xiaomu.radesign

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import love.xiaomu.radesign.ui.RadesignDrawer
import love.xiaomu.radesign.ui.screens.AntennaScreen
import love.xiaomu.radesign.ui.screens.RadarScreen
import love.xiaomu.radesign.ui.screens.WaveformScreen
import love.xiaomu.radesign.ui.theme.RadesignTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RadesignTheme {
                MainScreen()
            }
        }
    }
}

private data class TabSpec(val label: String, val icon: ImageVector)

@Composable
fun MainScreen() {
    val tabs = listOf(
        TabSpec("Waveform", Icons.Rounded.GraphicEq),
        TabSpec("Radar", Icons.Rounded.Radar),
        TabSpec("Antenna", Icons.Rounded.CellTower),
    )
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    // Give the drawer's edge-swipe gesture priority over the system back
    // gesture along the left edge (the system keeps >=200dp somewhere).
    val view = LocalView.current
    DisposableEffect(view) {
        val dpi = view.resources.displayMetrics.density
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            view.systemGestureExclusionRects = listOf(
                android.graphics.Rect(0, 0, (28 * dpi).toInt(), view.height),
            )
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = { RadesignDrawer() },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                RadesignBottomBar(tabs, selected) { selected = it }
            },
        ) { padding ->
            val focusManager = LocalFocusManager.current
            val interaction = remember { MutableInteractionSource() }
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
                    // Tapping any empty area commits & unfocuses the active input.
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                    ) { focusManager.clearFocus() },
                color = MaterialTheme.colorScheme.background,
            ) {
                when (selected) {
                    0 -> WaveformScreen()
                    1 -> RadarScreen()
                    2 -> AntennaScreen()
                }
            }
        }
    }
}

@Composable
private fun RadesignBottomBar(
    tabs: List<TabSpec>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(56.dp),
            ) {
                tabs.forEachIndexed { i, tab ->
                    val isActive = i == selected
                    val tint = if (isActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(22.dp), tint = tint)
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}

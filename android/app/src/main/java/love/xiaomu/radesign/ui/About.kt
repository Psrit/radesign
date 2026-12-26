package love.xiaomu.radesign.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.IOException

/** Third-party component notice. */
data class LicenseEntry(
    val name: String,
    val version: String?,
    val author: String?,
    val source: String,
    /** SPDX simple expressions; OR choices are resolved to one, AND fully listed. */
    val licenses: List<String>,
    val asset: String,
    val declaredLicense: String? = null,
)

private val licenseEntries = listOf(
    LicenseEntry(
        "UniFFI", "0.32.2", "Mozilla",
        "https://github.com/mozilla/uniffi-rs",
        listOf("MPL-2.0"), "licenses/mpl-2.0.txt",
    ),
    LicenseEntry(
        "Java Native Access (JNA)", "5.18.1", null,
        "https://github.com/java-native-access/jna",
        listOf("Apache-2.0"), "licenses/jna.txt",
        declaredLicense = "Apache-2.0 OR LGPL-2.1-or-later",
    ),
    LicenseEntry(
        "libffi", null, null,
        "https://github.com/libffi/libffi",
        listOf("MIT"), "licenses/libffi.txt",
    ),
    LicenseEntry(
        "Jetpack Compose & AndroidX", null, "The Android Open Source Project",
        "https://android.googlesource.com/platform/frameworks/support/",
        listOf("Apache-2.0"), "licenses/apache-2.0.txt",
    ),
    LicenseEntry(
        "Kotlin Standard Library", null, "JetBrains",
        "https://github.com/JetBrains/kotlin",
        listOf("Apache-2.0"), "licenses/apache-2.0.txt",
    ),
    LicenseEntry(
        "Inter", null, "The Inter Project Authors",
        "https://github.com/rsms/inter",
        listOf("OFL-1.1"), "licenses/inter.txt",
    ),
    LicenseEntry(
        "JLaTeXMath (jlatexmath-android)", "0.1.0", "Dimitry Ivanov (noties); Calixte Denizet et al. (JLaTeXMath)",
        "https://github.com/noties/jlatexmath-android",
        listOf("GPL-2.0-classpath"), "licenses/gpl-2.0.txt",
        declaredLicense = "Wrapper POM: GNU GPL v2. Upstream JLaTeXMath: GNU GPL v2 (or later) with the Classpath Exception, which permits bundling in this app.",
    ),
)

private fun badgeColor(license: String): Color = when {
    license == "MIT" -> Color(0xff398473)
    license.startsWith("Apache-2.0") -> Color(0xff955da4)
    license.startsWith("BSD") -> Color(0xff447ba5)
    license.startsWith("MPL") -> Color(0xffb86b36)
    license.startsWith("OFL") -> Color(0xffa6537d)
    license.startsWith("LGPL") -> Color(0xff5a7aa6)
    license.startsWith("GPL") -> Color(0xffb05656)
    else -> Color(0xff657487)
}

private fun badgeLabel(license: String): String = when (license) {
    "MIT" -> "MIT License"
    "Apache-2.0" -> "Apache License 2.0"
    "MPL-2.0" -> "Mozilla Public License 2.0"
    "OFL-1.1" -> "SIL Open Font License 1.1"
    "GPL-2.0-classpath" -> "GPL-2.0 + Classpath Exception"
    else -> license
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun LicenseBadges(licenses: List<String>) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (license in licenses) {
            val tone = badgeColor(license)
            Surface(
                shape = RoundedCornerShape(50),
                color = tone.copy(alpha = if (dark) 0.3f else 0.13f),
                contentColor = if (dark) Color.White.copy(alpha = 0.9f) else tone,
            ) {
                Text(
                    badgeLabel(license),
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/** Left navigation drawer (edge swipe to open): app identity, GitHub link,
 *  license list entry, and the copyright block pinned to the bottom. */
@Composable
fun RadesignDrawer() {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    var showList by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LicenseEntry?>(null) }
    val version = remember {
        val pm = context.packageManager
        val info = pm.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${info.longVersionCode})"
    }

    ModalDrawerSheet(
        modifier = Modifier.width(300.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerShape = RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 20.dp),
        ) {
            Text("radesign", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(26.dp))

            DrawerRow(
                icon = {
                    Icon(
                        androidx.compose.ui.res.painterResource(love.xiaomu.radesign.R.drawable.ic_github),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(22.dp).height(22.dp),
                    )
                },
                label = "GitHub project page",
            ) {
                uriHandler.openUri("https://github.com/Psrit/radesign")
            }
            Spacer(Modifier.height(10.dp))
            DrawerRow(
                icon = { Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.onSurface) },
                label = "Open-source licenses",
            ) {
                showList = true
            }

            Spacer(Modifier.weight(1f))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Spacer(Modifier.height(14.dp))
            Text("radesign", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                version,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Copyright © Junxiang Xiao",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }

    if (showList) {
        LicenseListDialog(
            onClose = { showList = false },
            onSelect = { selected = it },
        )
    }

    selected?.let { entry ->
        LicenseTextDialog(entry) { selected = null }
    }
}

/** Menu row of the drawer: leading icon + label. */
@Composable
private fun DrawerRow(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        icon()
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Full-screen license list styled after the app: parchment canvas, white
 *  hairline cards, no shadows. */
@Composable
private fun LicenseListDialog(
    onClose: () -> Unit,
    onSelect: (LicenseEntry) -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        "Open-source licenses",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    licenseEntries.forEach { entry ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(entry) },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            entry.name,
                                            Modifier.weight(1f),
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        entry.version?.let {
                                            Text(
                                                it,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    entry.author?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    LicenseBadges(entry.licenses)
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Full license text page, same canvas and card language as the list. */
@Composable
private fun LicenseTextDialog(entry: LicenseEntry, onClose: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        entry.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                    )
                    TextButton(onClick = { uriHandler.openUri(entry.source) }) {
                        Text("Source", color = MaterialTheme.colorScheme.primary)
                    }
                }
                val text = remember(entry) {
                    runCatching {
                        context.assets.open(entry.asset).bufferedReader().use { it.readText() }
                    }.getOrElse { e ->
                        when (e) {
                            is IOException -> "Could not read the license text."
                            else -> throw e
                        }
                    }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 24.dp),
                ) {
                    entry.declaredLicense?.let {
                        Text(
                            "This distribution applies ${entry.licenses.joinToString(" AND ")}. " +
                                "The upstream declaration is: $it",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SelectionContainer {
                            Text(
                                text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

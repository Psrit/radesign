package love.xiaomu.radesign.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import love.xiaomu.radesign.core.AntennaParams
import love.xiaomu.radesign.core.Taper
import love.xiaomu.radesign.core.antennaGrid
import love.xiaomu.radesign.core.antennaPattern
import love.xiaomu.radesign.ui.AppState
import love.xiaomu.radesign.ui.components.InfoBadge
import love.xiaomu.radesign.ui.components.MetricInfo
import love.xiaomu.radesign.ui.components.MetricInfoDialog
import love.xiaomu.radesign.ui.components.Pattern3DCard
import love.xiaomu.radesign.ui.components.PatternPlot
import love.xiaomu.radesign.ui.components.PlainRow
import love.xiaomu.radesign.ui.components.PickerRow
import love.xiaomu.radesign.ui.components.ReadoutRow
import love.xiaomu.radesign.ui.components.ResultHighlight
import love.xiaomu.radesign.ui.components.SectionCard
import love.xiaomu.radesign.ui.components.Symbol
import love.xiaomu.radesign.ui.formatNumber

private val COORD_INFO = MetricInfo(
    title = "3D pattern coordinates",
    latex = """\hat{d} = (\sin\mathrm{az}\cos\mathrm{el},\ \cos\mathrm{az}\cos\mathrm{el},\ \sin\mathrm{el})""",
    description = "The array face lies in the x–z plane: +x is the array's " +
        "right direction (red arrow), +z is up along the face (blue arrow), " +
        "and +y is the broadside normal (green arrow). Azimuth is measured " +
        "from +y (boresight) in the horizontal x–y plane — the bearing of " +
        "the direction vector projected onto x–y; elevation is measured " +
        "from the horizontal plane, positive toward +z. Color encodes " +
        "gain: red = peak (0 dB), blue = floor (−40 dB). Drag horizontally " +
        "to rotate; pinch to zoom; double-tap resets the view; vertical " +
        "drags scroll the page. Axis tips pointing toward the viewer are " +
        "bright, away dimmed.",
    symbols = listOf(
        Symbol("\\hat{d}", "unit direction vector (components along x, y, z)"),
        Symbol("\\mathrm{az}", "azimuth, from +y toward +x"),
        Symbol("\\mathrm{el}", "elevation, from the x–y plane toward +z"),
    ),
)

private val DIRECTIVITY_INFO = MetricInfo(
    title = "Directivity",
    latex = """D_0 = \frac{4\pi U_{\mathrm{max}}}{P_{\mathrm{rad}}} = \frac{4\pi}{\Omega_{\mathrm{A}}}""",
    description = "Ratio of the radiation intensity in the peak direction to " +
        "the average over the sphere (forward hemisphere assumed, as for a " +
        "reflector-backed aperture); computed by numerically integrating " +
        "the pattern.",
    symbols = listOf(
        Symbol("D_0", "directivity in dBi (dB relative to an isotropic radiator)"),
        Symbol("U_{\\mathrm{max}}", "peak radiation intensity"),
        Symbol("P_{\\mathrm{rad}}", "total radiated power"),
        Symbol("\\Omega_{\\mathrm{A}}", "beam solid angle"),
    ),
)

private fun hpbwInfo(cut: String) = MetricInfo(
    title = "HPBW ($cut)",
    latex = """|F(\mathrm{az}, \mathrm{el})|^2 = \tfrac{1}{2}|F|_{\mathrm{max}}^2""",
    description = "Half-power beamwidth: the full angular width between the " +
        "two points of the $cut principal-plane cut where the normalized " +
        "power pattern drops 3 dB below its peak. Computed numerically " +
        "from the array factor.",
    symbols = listOf(
        Symbol("F(\\mathrm{az}, \\mathrm{el})", "array field pattern"),
        Symbol("|F|_{\\mathrm{max}}", "peak field amplitude"),
    ),
)

private fun sllInfo(cut: String) = MetricInfo(
    title = "SLL ($cut)",
    latex = """\mathrm{SLL} = 20\log_{10}\frac{|F|_{\mathrm{SLL}}}{|F|_{\mathrm{max}}}""",
    description = "Side-lobe level of the $cut principal-plane cut: the " +
        "highest side lobe relative to the main-beam peak (negative dB).",
    symbols = listOf(
        Symbol("\\mathrm{SLL}", "side-lobe level (dB)"),
        Symbol("|F|_{\\mathrm{SLL}}", "peak side-lobe amplitude"),
        Symbol("|F|_{\\mathrm{max}}", "main-beam peak amplitude"),
    ),
)

private val TAPER_INFO = MetricInfo(
    title = "Amplitude taper",
    latex = """w_n""",
    description = "Amplitude weighting applied across the elements. Uniform " +
        "gives every element equal weight: the narrowest main beam but the " +
        "highest sidelobes (about −13.3 dB for large arrays). Taylor shapes " +
        "the weights to suppress the sidelobes down to the design level, at " +
        "a small cost in main-beam width.",
    symbols = listOf(
        Symbol("w_n", "amplitude weight of the n-th element"),
    ),
)

private val SLL_DESIGN_INFO = MetricInfo(
    title = "Design SLL (Taylor)",
    latex = """R = 10^{\mathrm{SLL}_{\mathrm{design}}/20}""",
    description = "Target peak-sidelobe level of the Taylor design, entered " +
        "as a positive number (e.g. 30 for −30 dB). The aperture weights " +
        "are synthesized so the highest sidelobes approach the design " +
        "level; a larger value means deeper suppression and a slightly " +
        "wider main beam.",
    symbols = listOf(
        Symbol("R", "required main-lobe-to-sidelobe amplitude ratio (linear)"),
        Symbol("\\mathrm{SLL}_{\\mathrm{design}}", "design sidelobe level (dB, positive)"),
    ),
)

private val NBAR_INFO = MetricInfo(
    title = "n̄ (Taylor n̄)",
    latex = """\bar{n}""",
    description = "Taylor n̄ parameter: the number of sidelobes adjacent to " +
        "the main lobe that stay at approximately the design level; beyond " +
        "them the sidelobes fall off rapidly. A larger n̄ improves aperture " +
        "efficiency (narrower main beam) but lets the near-in sidelobes " +
        "creep above the design level. 4 is the usual default.",
    symbols = listOf(
        Symbol("\\bar{n}", "number of equal-level near-in sidelobes"),
    ),
)

@Composable
fun AntennaScreen() {
    val form = AppState.antenna.value
    var info by remember { mutableStateOf<MetricInfo?>(null) }

    fun update(edit: (love.xiaomu.radesign.ui.AntennaForm) -> love.xiaomu.radesign.ui.AntennaForm) {
        AppState.antenna.value = edit(AppState.antenna.value)
    }

    val result = remember(form) {
        runCatching {
            antennaPattern(
                AntennaParams(
                    cols = form.cols.toInt().toUInt(),
                    rows = form.rows.toInt().toUInt(),
                    dxLambda = form.dxLambda,
                    dyLambda = form.dyLambda,
                    taper = if (form.taperIdx == 1) {
                        Taper.Taylor(sllDb = form.sllDb, nbar = form.nbar.toInt().coerceIn(2, 20).toUInt())
                    } else {
                        Taper.Uniform
                    },
                    steerAzDeg = form.steerAz,
                    steerElDeg = form.steerEl,
                ),
            )
        }.getOrNull()
    }

    // Fine grid for display, coarse grid for smooth rotation while dragging.
    val gridParams = remember(form) {
        AntennaParams(
            cols = form.cols.toInt().toUInt(),
            rows = form.rows.toInt().toUInt(),
            dxLambda = form.dxLambda,
            dyLambda = form.dyLambda,
            taper = if (form.taperIdx == 1) {
                Taper.Taylor(sllDb = form.sllDb, nbar = form.nbar.toInt().coerceIn(2, 20).toUInt())
            } else {
                Taper.Uniform
            },
            steerAzDeg = form.steerAz,
            steerElDeg = form.steerEl,
        )
    }
    val grid = remember(gridParams) {
        runCatching { antennaGrid(gridParams, 2.0) }.getOrNull()
    }
    val coarseGrid = remember(gridParams) {
        runCatching { antennaGrid(gridParams, 4.0) }.getOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            "Antenna",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(start = 4.dp),
        )

        SectionCard(title = "Array") {
            PlainRow(
                label = "Elements X",
                value = form.cols.toInt().toString(),
                onValidated = { v -> update { it.copy(cols = v) } },
                validate = { v -> if (v in 1.0..512.0) round(v) else null },
            )
            PlainRow(
                label = "Elements Y",
                value = form.rows.toInt().toString(),
                onValidated = { v -> update { it.copy(rows = v) } },
                validate = { v -> if (v in 1.0..512.0) round(v) else null },
            )
            PlainRow(
                label = "Spacing X",
                value = formatNumber(form.dxLambda),
                onValidated = { v -> update { it.copy(dxLambda = v) } },
                validate = { v -> if (v > 0) v else null },
                unit = "×λ",
            )
            PlainRow(
                label = "Spacing Y",
                value = formatNumber(form.dyLambda),
                onValidated = { v -> update { it.copy(dyLambda = v) } },
                validate = { v -> if (v > 0) v else null },
                unit = "×λ",
            )
            PickerRow(
                label = "Amplitude taper",
                options = listOf("Uniform", "Taylor"),
                selectedIndex = form.taperIdx,
                onSelect = { i -> update { it.copy(taperIdx = i) } },
                info = TAPER_INFO,
                onInfoClick = { info = TAPER_INFO },
            )
            if (form.taperIdx == 1) {
                PlainRow(
                    label = "Design SLL",
                    value = formatNumber(form.sllDb),
                    onValidated = { v -> update { it.copy(sllDb = v) } },
                    validate = { v -> if (v > 0) v else null },
                    unit = "dB",
                    info = SLL_DESIGN_INFO,
                    onInfoClick = { info = SLL_DESIGN_INFO },
                )
                PlainRow(
                    label = "n̄ (nbar)",
                    value = form.nbar.toInt().toString(),
                    onValidated = { v -> update { it.copy(nbar = v) } },
                    validate = { v -> if (v in 2.0..20.0) round(v) else null },
                    info = NBAR_INFO,
                    onInfoClick = { info = NBAR_INFO },
                )
            }
        }

        SectionCard(title = "Steering") {
            PlainRow(
                label = "Azimuth",
                value = formatNumber(form.steerAz),
                onValidated = { v -> update { it.copy(steerAz = v) } },
                validate = { v -> if (v in -89.0..89.0) v else null },
                unit = "°",
            )
            PlainRow(
                label = "Elevation",
                value = formatNumber(form.steerEl),
                onValidated = { v -> update { it.copy(steerEl = v) } },
                validate = { v -> if (v in -89.0..89.0) v else null },
                unit = "°",
            )
        }

        SectionCard(title = "Performance") {
            if (result == null) {
                Text(
                    "Invalid parameters",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                )
            } else {
                ResultHighlight(
                    label = "Directivity",
                    value = formatNumber(result.directivityDbi),
                    unit = "dBi",
                    info = DIRECTIVITY_INFO,
                    onInfoClick = { info = DIRECTIVITY_INFO },
                )
                ReadoutRow(
                    label = "HPBW azimuth",
                    value = result.hpbwAzDeg?.let { formatNumber(it) } ?: "—",
                    unit = "°",
                    info = hpbwInfo("azimuth"),
                    onInfoClick = { info = hpbwInfo("azimuth") },
                )
                ReadoutRow(
                    label = "HPBW elevation",
                    value = result.hpbwElDeg?.let { formatNumber(it) } ?: "—",
                    unit = "°",
                    info = hpbwInfo("elevation"),
                    onInfoClick = { info = hpbwInfo("elevation") },
                )
                ReadoutRow(
                    label = "SLL azimuth",
                    value = result.sllAzDb?.let { formatNumber(it) } ?: "—",
                    unit = "dB",
                    info = sllInfo("azimuth"),
                    onInfoClick = { info = sllInfo("azimuth") },
                )
                ReadoutRow(
                    label = "SLL elevation",
                    value = result.sllElDb?.let { formatNumber(it) } ?: "—",
                    unit = "dB",
                    info = sllInfo("elevation"),
                    onInfoClick = { info = sllInfo("elevation") },
                )
            }
        }

        if (result != null) {
            if (grid != null) {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "3D pattern",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        InfoBadge { info = COORD_INFO }
                    }
                    Pattern3DCard(
                        params = gridParams,
                        grid = grid,
                        coarseGrid = coarseGrid,
                        cols = form.cols.toInt(),
                        rows = form.rows.toInt(),
                        dxLambda = form.dxLambda,
                        dyLambda = form.dyLambda,
                    )
                }
            }
            SectionCard(title = "Elevation cut (az = ${formatNumber(form.steerAz)}°)") {
                PatternPlot(angles = result.elAnglesDeg, gainsDb = result.elGainsDb)
            }
            SectionCard(title = "Azimuth cut (el = ${formatNumber(form.steerEl)}°)") {
                PatternPlot(angles = result.azAnglesDeg, gainsDb = result.azGainsDb)
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    info?.let { MetricInfoDialog(info = it, onDismiss = { info = null }) }
}

private fun round(v: Double): Double = kotlin.math.round(v)

package love.xiaomu.radesign.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import love.xiaomu.radesign.core.RadarParams
import love.xiaomu.radesign.core.detect
import love.xiaomu.radesign.ui.AppState
import love.xiaomu.radesign.ui.components.MetricInfo
import love.xiaomu.radesign.ui.components.MetricInfoDialog
import love.xiaomu.radesign.ui.components.PlainRow
import love.xiaomu.radesign.ui.components.QuantityRow
import love.xiaomu.radesign.ui.components.ReadoutRow
import love.xiaomu.radesign.ui.components.ResultHighlight
import love.xiaomu.radesign.ui.components.SectionCard
import love.xiaomu.radesign.ui.components.Symbol
import love.xiaomu.radesign.ui.freqFrom
import love.xiaomu.radesign.ui.freqLabels
import love.xiaomu.radesign.ui.freqTo
import love.xiaomu.radesign.ui.formatNumber
import love.xiaomu.radesign.ui.formatSci
import love.xiaomu.radesign.ui.powerFrom
import love.xiaomu.radesign.ui.powerLabels
import love.xiaomu.radesign.ui.powerTo
import love.xiaomu.radesign.ui.rangeFrom
import love.xiaomu.radesign.ui.rangeLabels
import love.xiaomu.radesign.ui.rangeTo

private val RMAX_INFO = MetricInfo(
    title = "Max detection range",
    latex = """R_{\mathrm{max}} = \left[\frac{P_{\mathrm{t}} G^2 \lambda^2 \sigma}{(4\pi)^3 S_{\mathrm{min}}}\right]^{1/4}""",
    description = "Range at which the received echo from the target equals " +
        "the minimum detectable signal (monostatic radar equation); the " +
        "\$(4\\pi)^3\$ factor comes from two-way spherical spreading.",
    symbols = listOf(
        Symbol("R_{\\mathrm{max}}", "maximum detection range"),
        Symbol("P_{\\mathrm{t}}", "peak transmit power"),
        Symbol("G", "antenna gain (linear, assumed equal on transmit and receive)"),
        Symbol("\\lambda", "wavelength"),
        Symbol("\\sigma", "target radar cross-section"),
        Symbol("S_{\\mathrm{min}}", "minimum detectable signal"),
    ),
)

private val SNRREQ_INFO = MetricInfo(
    title = "Required SNR (single pulse)",
    latex = """\begin{aligned} A &= \ln\frac{0.62}{P_{\mathrm{fa}}}, \qquad B = \ln\frac{P_{\mathrm{d}}}{1-P_{\mathrm{d}}} \\ \mathrm{SNR} &= -5\log_{10}N + \left(6.2 + \tfrac{4.54}{\sqrt{N+0.44}}\right) \\ &\quad \times \log_{10}(A + 0.12AB + 1.7B) \end{aligned}""",
    description = "Albersheim's empirical equation: the single-pulse SNR " +
        "needed to reach the requested detection probability at the given " +
        "false-alarm probability with non-coherent integration of N pulses " +
        "(linear detector). Accurate to ~0.2 dB for 0.1 ≤ \$P_d\$ ≤ 0.9 " +
        "and 10⁻⁷ ≤ \$P_{fa}\$ ≤ 10⁻³.",
    symbols = listOf(
        Symbol("\\mathrm{SNR}", "required single-pulse signal-to-noise ratio (dB)"),
        Symbol("N", "number of non-coherently integrated pulses"),
        Symbol("P_{\\mathrm{d}}", "detection probability"),
        Symbol("P_{\\mathrm{fa}}", "false-alarm probability"),
        Symbol("A", "intermediate term built from \$P_{\\mathrm{fa}}\$"),
        Symbol("B", "intermediate term built from \$P_{\\mathrm{d}}\$ and \$P_{\\mathrm{fa}}\$"),
    ),
)

private val SMIN_INFO = MetricInfo(
    title = "Min. detectable signal",
    latex = """S_{\mathrm{min}} = k T_0 B F \cdot (\mathrm{SNR})_{\mathrm{req}} \cdot L""",
    description = "Minimum echo power at the receiver input that still meets " +
        "the detection threshold: the thermal noise floor multiplied by the " +
        "required SNR and the loss factor.",
    symbols = listOf(
        Symbol("S_{\\mathrm{min}}", "minimum detectable signal"),
        Symbol("k", "Boltzmann constant"),
        Symbol("T_0", "290 K reference temperature"),
        Symbol("B", "receiver noise bandwidth"),
        Symbol("F", "noise figure (linear)"),
        Symbol("(\\mathrm{SNR})_{\\mathrm{req}}", "required single-pulse SNR (linear)"),
        Symbol("L", "system losses (linear)"),
    ),
)

private val SNRREF_INFO = MetricInfo(
    title = "SNR at reference range",
    latex = """\mathrm{SNR}(R) = \frac{P_{\mathrm{t}} G^2 \lambda^2 \sigma}{(4\pi)^3 R^4 \, k T_0 B F L}""",
    description = "Single-pulse SNR achieved at the reference range, " +
        "falling off as the fourth power of distance. Compare with the " +
        "required SNR: positive difference = margin, negative = shortfall.",
    symbols = listOf(
        Symbol("\\mathrm{SNR}(R)", "signal-to-noise ratio at range \$R\$"),
        Symbol("R", "reference range"),
        Symbol("P_{\\mathrm{t}}", "peak transmit power"),
        Symbol("G", "antenna gain (linear)"),
        Symbol("\\lambda", "wavelength"),
        Symbol("\\sigma", "radar cross-section"),
        Symbol("k T_0 B F", "noise power (\$k\$ Boltzmann, \$T_0\$ 290 K, \$B\$ bandwidth, \$F\$ noise figure)"),
        Symbol("L", "system losses (linear)"),
    ),
)

@Composable
fun RadarScreen() {
    val form = AppState.radar.value
    val units = AppState.radarUnits.value
    var info by remember { mutableStateOf<MetricInfo?>(null) }

    fun update(edit: (love.xiaomu.radesign.ui.RadarForm) -> love.xiaomu.radesign.ui.RadarForm) {
        AppState.radar.value = edit(AppState.radar.value)
    }

    val result = remember(form) {
        runCatching {
            detect(
                RadarParams(
                    peakPowerW = form.ptW,
                    antennaGainDb = form.gainDb,
                    carrierFreqHz = form.fHz,
                    rcsM2 = form.rcsM2,
                    systemLossesDb = form.lossesDb,
                    noiseFigureDb = form.nfDb,
                    bandwidthHz = form.bwHz,
                    pfa = form.pfa,
                    pd = form.pd,
                    numPulsesNoncoherent = form.nPulses.toInt().toUInt(),
                    referenceRangeM = form.refM,
                ),
            )
        }.getOrNull()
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
            "Radar",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(start = 4.dp),
        )

        SectionCard(title = "Radar & Target") {
            QuantityRow(
                label = "Peak power",
                valueSi = form.ptW,
                onValidated = { v -> update { it.copy(ptW = v) } },
                unitIndex = units.pt,
                onUnitChange = { i -> AppState.radarUnits.value = units.copy(pt = i) },
                unitLabels = powerLabels,
                toUnit = ::powerTo,
                fromUnit = ::powerFrom,
                validate = { if (it > 0) it else null },
            )
            PlainRow(
                label = "Antenna gain",
                value = formatNumber(form.gainDb),
                onValidated = { v -> update { it.copy(gainDb = v) } },
                unit = "dB",
            )
            QuantityRow(
                label = "Carrier frequency",
                valueSi = form.fHz,
                onValidated = { v -> update { it.copy(fHz = v) } },
                unitIndex = units.f,
                onUnitChange = { i -> AppState.radarUnits.value = units.copy(f = i) },
                unitLabels = freqLabels,
                toUnit = ::freqTo,
                fromUnit = ::freqFrom,
                validate = { if (it > 0) it else null },
            )
            PlainRow(
                label = "Target RCS",
                value = formatNumber(form.rcsM2),
                onValidated = { v -> update { it.copy(rcsM2 = v) } },
                validate = { if (it > 0) it else null },
                unit = "m²",
            )
            PlainRow(
                label = "System losses",
                value = formatNumber(form.lossesDb),
                onValidated = { v -> update { it.copy(lossesDb = v) } },
                unit = "dB",
            )
            PlainRow(
                label = "Noise figure",
                value = formatNumber(form.nfDb),
                onValidated = { v -> update { it.copy(nfDb = v) } },
                unit = "dB",
            )
            QuantityRow(
                label = "Bandwidth",
                valueSi = form.bwHz,
                onValidated = { v -> update { it.copy(bwHz = v) } },
                unitIndex = units.bw,
                onUnitChange = { i -> AppState.radarUnits.value = units.copy(bw = i) },
                unitLabels = freqLabels,
                toUnit = ::freqTo,
                fromUnit = ::freqFrom,
                validate = { if (it > 0) it else null },
            )
        }

        SectionCard(title = "Detection Requirements") {
            PlainRow(
                label = "False alarm prob.",
                value = formatSci(form.pfa),
                onValidated = { v -> update { it.copy(pfa = v) } },
                validate = { if (it in 0.0..1.0 && it > 0) it else null },
                keyboardType = KeyboardType.Text,
            )
            PlainRow(
                label = "Detection prob.",
                value = formatNumber(form.pd),
                onValidated = { v -> update { it.copy(pd = v) } },
                validate = { if (it > 0 && it < 1) it else null },
                keyboardType = KeyboardType.Text,
            )
            PlainRow(
                label = "Integrated pulses",
                value = form.nPulses.toInt().toString(),
                onValidated = { v -> update { it.copy(nPulses = v) } },
                validate = { v -> if (v >= 1) round(v) else null },
                keyboardType = KeyboardType.Text,
            )
            QuantityRow(
                label = "Reference range",
                valueSi = form.refM,
                onValidated = { v -> update { it.copy(refM = v) } },
                unitIndex = units.ref,
                onUnitChange = { i -> AppState.radarUnits.value = units.copy(ref = i) },
                unitLabels = rangeLabels,
                toUnit = ::rangeTo,
                fromUnit = ::rangeFrom,
                validate = { if (it >= 0) it else null },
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
                    label = "Max detection range",
                    value = formatNumber(rangeTo(result.maxRangeM, units.ref), 5),
                    unit = rangeLabels[units.ref],
                    info = RMAX_INFO,
                    onInfoClick = { info = RMAX_INFO },
                )
                ReadoutRow(
                    label = "Required SNR (single pulse)",
                    value = formatNumber(result.snrRequiredDb),
                    unit = "dB",
                    info = SNRREQ_INFO,
                    onInfoClick = { info = SNRREQ_INFO },
                )
                ReadoutRow(
                    label = "Min. detectable signal",
                    value = formatSci(result.minDetectableSignalW),
                    unit = "W",
                    info = SMIN_INFO,
                    onInfoClick = { info = SMIN_INFO },
                )
                ReadoutRow(
                    label = "Noise power",
                    value = formatSci(result.noisePowerW),
                    unit = "W",
                )
                ReadoutRow(
                    label = "Wavelength",
                    value = formatNumber(result.wavelengthM),
                    unit = "m",
                )
                ReadoutRow(
                    label = "SNR at reference range",
                    value = result.snrAtReferenceDb?.let { formatNumber(it) } ?: "—",
                    unit = "dB",
                    info = SNRREF_INFO,
                    onInfoClick = { info = SNRREF_INFO },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    info?.let { MetricInfoDialog(info = it, onDismiss = { info = null }) }
}

private fun round(v: Double): Double = kotlin.math.round(v)

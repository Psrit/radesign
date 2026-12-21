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
import androidx.compose.ui.unit.dp
import love.xiaomu.radesign.core.Modulation
import love.xiaomu.radesign.core.Waveform
import love.xiaomu.radesign.core.waveformMetrics
import love.xiaomu.radesign.ui.AppState
import love.xiaomu.radesign.ui.components.MetricInfo
import love.xiaomu.radesign.ui.components.MetricInfoDialog
import love.xiaomu.radesign.ui.components.MetricRow
import love.xiaomu.radesign.ui.components.PickerRow
import love.xiaomu.radesign.ui.components.PlainRow
import love.xiaomu.radesign.ui.components.QuantityRow
import love.xiaomu.radesign.ui.components.ReadoutRow
import love.xiaomu.radesign.ui.components.SectionCard
import love.xiaomu.radesign.ui.components.Symbol
import love.xiaomu.radesign.ui.freqFrom
import love.xiaomu.radesign.ui.freqLabels
import love.xiaomu.radesign.ui.freqTo
import love.xiaomu.radesign.ui.formatNumber
import love.xiaomu.radesign.ui.rangeFrom
import love.xiaomu.radesign.ui.rangeLabels
import love.xiaomu.radesign.ui.rangeTo
import love.xiaomu.radesign.ui.speedFrom
import love.xiaomu.radesign.ui.speedLabels
import love.xiaomu.radesign.ui.speedTo
import love.xiaomu.radesign.ui.timeFrom
import love.xiaomu.radesign.ui.timeLabels
import love.xiaomu.radesign.ui.timeTo
import kotlin.math.round

private val RANGE_RES_INFO = MetricInfo(
    title = "Range resolution",
    latex = """\begin{aligned} \Delta R &= \frac{c}{2B} \quad (\text{LFM}) \\ \Delta R &= \frac{c\,\tau}{2} \quad (\text{simple pulse}) \end{aligned}""",
    description = "Minimum separation at which two equal targets at the same " +
        "azimuth are still distinguishable in range. For the chirp it is " +
        "set by the bandwidth via pulse compression; for the unmodulated " +
        "pulse it equals half the spatial pulse length.",
    symbols = listOf(
        Symbol("\\Delta R", "range resolution"),
        Symbol("c", "speed of light"),
        Symbol("B", "swept bandwidth (LFM chirp)"),
        Symbol("\\tau", "pulse width (simple pulse)"),
    ),
)

private val GATE_INFO = MetricInfo(
    title = "Range gate spacing",
    latex = """\Delta R_{\mathrm{gate}} = \frac{c\,\tau}{2 f_{\mathrm{s}}}""",
    description = "Range cell size of the sampled echo: the pulse occupies " +
        "\$c\\,\\tau/2\$ of range, divided into \$f_{\\mathrm{s}}\\tau\$ samples " +
        "at sampling rate \$f_{\\mathrm{s}}\$, so each sample spans this much " +
        "range. Finer than the resolution when \$f_{\\mathrm{s}} > B\$.",
    symbols = listOf(
        Symbol("\\Delta R_{\\mathrm{gate}}", "range-cell spacing"),
        Symbol("c", "speed of light"),
        Symbol("\\tau", "pulse width"),
        Symbol("f_{\\mathrm{s}}", "sampling rate"),
        Symbol("B", "bandwidth"),
    ),
)

private val RUNAMB_INFO = MetricInfo(
    title = "Unambiguous range",
    latex = """R_{\mathrm{ua}} = \frac{c}{2 \cdot \mathrm{PRF}} = \frac{c \cdot \mathrm{PRI}}{2}""",
    description = "Maximum range at which an echo returns before the next " +
        "pulse is transmitted; beyond it, echoes from earlier pulses fold " +
        "into later intervals (range ambiguity).",
    symbols = listOf(
        Symbol("R_{\\mathrm{ua}}", "unambiguous range"),
        Symbol("c", "speed of light"),
        Symbol("\\mathrm{PRF}", "pulse repetition frequency"),
        Symbol("\\mathrm{PRI}", "pulse repetition interval"),
    ),
)

private val SPEED_RES_INFO = MetricInfo(
    title = "Speed resolution",
    latex = """\Delta v = \frac{\lambda}{2 N \cdot \mathrm{PRI}} = \frac{v_{\mathrm{ua}}}{N}""",
    description = "Minimum radial-velocity separation distinguishable by the " +
        "Doppler FFT over a coherent processing interval: the Doppler bin " +
        "width is \$1/(N \\cdot \\mathrm{PRI})\$, mapped to radial speed " +
        "through \$v = \\lambda f_d / 2\$.",
    symbols = listOf(
        Symbol("\\Delta v", "radial-speed resolution"),
        Symbol("\\lambda", "wavelength"),
        Symbol("N", "number of pulses in the coherent processing interval"),
        Symbol("\\mathrm{PRI}", "pulse repetition interval"),
        Symbol("v_{\\mathrm{ua}}", "unambiguous speed"),
        Symbol("f_d", "Doppler frequency"),
    ),
)

private val VUNAMB_INFO = MetricInfo(
    title = "Unambiguous speed",
    latex = """v_{\mathrm{ua}} = \frac{\lambda \cdot \mathrm{PRF}}{2}""",
    description = "Half the width of the unambiguous Doppler interval " +
        "(radial speeds beyond \$v_{\\mathrm{ua}}\$ alias to other " +
        "velocities). Higher PRF widens the velocity window but shrinks " +
        "the unambiguous range.",
    symbols = listOf(
        Symbol("v_{\\mathrm{ua}}", "unambiguous speed"),
        Symbol("\\lambda", "wavelength"),
        Symbol("\\mathrm{PRF}", "pulse repetition frequency"),
    ),
)

@Composable
fun WaveformScreen() {
    val wf = AppState.waveform.value
    val units = AppState.wfUnits.value
    val metrics = remember(wf) { runCatching { waveformMetrics(wf) }.getOrNull() }
    var info by remember { mutableStateOf<MetricInfo?>(null) }

    fun update(edit: (Waveform) -> Waveform) {
        AppState.waveform.value = edit(AppState.waveform.value)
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
            "Waveform",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(start = 4.dp),
        )

        SectionCard(title = "Parameters") {
            PickerRow(
                label = "Modulation",
                options = listOf("Simple", "LFM"),
                selectedIndex = if (wf.modulation == Modulation.LFM) 1 else 0,
                onSelect = { i ->
                    update { it.copy(modulation = if (i == 1) Modulation.LFM else Modulation.SIMPLE) }
                },
            )
            QuantityRow(
                label = "Carrier frequency",
                valueSi = wf.carrierFreq,
                onValidated = { v -> update { it.copy(carrierFreq = v) } },
                unitIndex = units.carrier,
                onUnitChange = { i -> AppState.wfUnits.value = units.copy(carrier = i) },
                unitLabels = freqLabels,
                toUnit = ::freqTo,
                fromUnit = ::freqFrom,
                validate = { if (it > 0) it else null },
            )
            QuantityRow(
                label = "Pulse width",
                valueSi = wf.pulseWidth,
                onValidated = { v -> update { it.copy(pulseWidth = v) } },
                unitIndex = units.pulse,
                onUnitChange = { i -> AppState.wfUnits.value = units.copy(pulse = i) },
                unitLabels = timeLabels,
                toUnit = ::timeTo,
                fromUnit = ::timeFrom,
                validate = { v ->
                    if (v <= 0) null else {
                        val pri = 1.0 / wf.prf
                        if (v > pri) pri else v // cannot exceed PRI
                    }
                },
            )
            QuantityRow(
                label = "Band width",
                valueSi = wf.bandwidth,
                onValidated = { v -> update { it.copy(bandwidth = v) } },
                unitIndex = units.band,
                onUnitChange = { i -> AppState.wfUnits.value = units.copy(band = i) },
                unitLabels = freqLabels,
                toUnit = ::freqTo,
                fromUnit = ::freqFrom,
                enabled = wf.modulation != Modulation.SIMPLE,
                validate = { if (it > 0) it else null },
            )
            QuantityRow(
                label = "PRF",
                valueSi = wf.prf,
                onValidated = { v -> update { it.copy(prf = v) } },
                unitIndex = units.prf,
                onUnitChange = { i -> AppState.wfUnits.value = units.copy(prf = i) },
                unitLabels = freqLabels,
                toUnit = ::freqTo,
                fromUnit = ::freqFrom,
                validate = { v ->
                    if (v <= 0) null else {
                        val max = 1.0 / wf.pulseWidth
                        if (v > max) max else v // cannot exceed 1 / pulse width
                    }
                },
            )
            PlainRow(
                label = "Number of pulses",
                value = wf.numPulses.toString(),
                onValidated = { v -> update { it.copy(numPulses = round(v).toUInt()) } },
                validate = { v ->
                    if (v <= 0) null else {
                        val r = round(v)
                        if (r != v) r else v
                    }
                },
            )
            QuantityRow(
                label = "Sampling rate",
                valueSi = wf.sampleRate,
                onValidated = { v -> update { it.copy(sampleRate = v) } },
                unitIndex = units.fSample,
                onUnitChange = { i -> AppState.wfUnits.value = units.copy(fSample = i) },
                unitLabels = freqLabels,
                toUnit = ::freqTo,
                fromUnit = ::freqFrom,
                validate = { if (it > 0) it else null },
            )
        }

        SectionCard(title = "Derived metrics") {
            if (metrics == null) {
                Text(
                    "Invalid parameters",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                )
            } else {
                MetricRow(
                    label = "Wavelength",
                    valueSi = metrics.wavelength,
                    unitIndex = units.wavelength,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(wavelength = i) },
                    unitLabels = rangeLabels,
                    toUnit = ::rangeTo,
                )
                MetricRow(
                    label = "PRI",
                    valueSi = metrics.pri,
                    unitIndex = units.pri,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(pri = i) },
                    unitLabels = timeLabels,
                    toUnit = ::timeTo,
                )
                MetricRow(
                    label = "Range resolution",
                    valueSi = metrics.rangeRes,
                    unitIndex = units.rangeRes,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(rangeRes = i) },
                    unitLabels = rangeLabels,
                    toUnit = ::rangeTo,
                    info = RANGE_RES_INFO,
                    onInfoClick = { info = RANGE_RES_INFO },
                )
                MetricRow(
                    label = "Range gate spacing",
                    valueSi = metrics.rangeGateSpacing,
                    unitIndex = units.gate,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(gate = i) },
                    unitLabels = rangeLabels,
                    toUnit = ::rangeTo,
                    info = GATE_INFO,
                    onInfoClick = { info = GATE_INFO },
                )
                MetricRow(
                    label = "Unambiguous range",
                    valueSi = metrics.rangeUnambiguous,
                    unitIndex = units.unamb,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(unamb = i) },
                    unitLabels = rangeLabels,
                    toUnit = ::rangeTo,
                    info = RUNAMB_INFO,
                    onInfoClick = { info = RUNAMB_INFO },
                )
                MetricRow(
                    label = "Speed resolution",
                    valueSi = metrics.speedRes,
                    unitIndex = units.speedRes,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(speedRes = i) },
                    unitLabels = speedLabels,
                    toUnit = ::speedTo,
                    info = SPEED_RES_INFO,
                    onInfoClick = { info = SPEED_RES_INFO },
                )
                MetricRow(
                    label = "Unambiguous speed",
                    valueSi = metrics.speedUnambiguous,
                    unitIndex = units.speedUnamb,
                    onUnitChange = { i -> AppState.wfUnits.value = units.copy(speedUnamb = i) },
                    unitLabels = speedLabels,
                    toUnit = ::speedTo,
                    info = VUNAMB_INFO,
                    onInfoClick = { info = VUNAMB_INFO },
                )
                ReadoutRow(
                    label = "Duty rate",
                    value = formatNumber(metrics.dutyRate * 100, 4),
                    unit = "%",
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    info?.let { MetricInfoDialog(info = it, onDismiss = { info = null }) }
}

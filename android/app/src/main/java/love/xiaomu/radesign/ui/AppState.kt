package love.xiaomu.radesign.ui

import androidx.compose.runtime.mutableStateOf
import love.xiaomu.radesign.core.Modulation
import love.xiaomu.radesign.core.Waveform

/**
 * App-wide screen state held outside the composition so that switching
 * bottom tabs does not lose user input.
 */
object AppState {
    // Waveform page
    var waveform = mutableStateOf(
        Waveform(
            modulation = Modulation.LFM,
            bandwidth = 5e6,
            pulseWidth = 10e-6,
            numPulses = 128u,
            prf = 10e3,
            carrierFreq = 10e9,
            sampleRate = 10e6,
        ),
    )
    var wfUnits = mutableStateOf(WfUnits())

    // Radar page
    var radar = mutableStateOf(RadarForm())
    var radarUnits = mutableStateOf(RadarUnits())

    // Antenna page
    var antenna = mutableStateOf(AntennaForm())

    // About sheet visibility (opened from the title-bar info button)
    var showAbout = mutableStateOf(false)
}

/** Unit index selection for each waveform row (defaults chosen for readability). */
data class WfUnits(
    val carrier: Int = 3, // GHz
    val pulse: Int = 2, // µs
    val band: Int = 2, // MHz
    val prf: Int = 1, // kHz
    val fSample: Int = 2, // MHz
    val wavelength: Int = 0, // m
    val pri: Int = 2, // µs
    val rangeRes: Int = 0, // m
    val gate: Int = 0, // m
    val unamb: Int = 0, // m
    val speedRes: Int = 0, // m/s
    val speedUnamb: Int = 0, // m/s
)

data class RadarForm(
    val ptW: Double = 1e6,
    val gainDb: Double = 30.0,
    val fHz: Double = 3e9,
    val rcsM2: Double = 5.0,
    val lossesDb: Double = 6.0,
    val nfDb: Double = 3.0,
    val bwHz: Double = 1e6,
    val pfa: Double = 1e-6,
    val pd: Double = 0.9,
    val nPulses: Double = 1.0,
    val refM: Double = 100e3,
)

data class RadarUnits(
    val pt: Int = 1, // kW
    val f: Int = 3, // GHz
    val bw: Int = 2, // MHz
    val ref: Int = 1, // km
)

data class AntennaForm(
    val cols: Double = 16.0,
    val rows: Double = 16.0,
    val dxLambda: Double = 0.5,
    val dyLambda: Double = 0.5,
    val taperIdx: Int = 0, // 0 Uniform, 1 Taylor
    val sllDb: Double = 30.0,
    val nbar: Double = 4.0,
    val steerAz: Double = 0.0,
    val steerEl: Double = 0.0,
)

package love.xiaomu.radesign.ui

import love.xiaomu.radesign.core.FreqUnit
import love.xiaomu.radesign.core.PowerUnit
import love.xiaomu.radesign.core.RangeUnit
import love.xiaomu.radesign.core.SpeedUnit
import love.xiaomu.radesign.core.TimeUnit
import love.xiaomu.radesign.core.freqFromUnit
import love.xiaomu.radesign.core.freqToUnit
import love.xiaomu.radesign.core.powerFromUnit
import love.xiaomu.radesign.core.powerToUnit
import love.xiaomu.radesign.core.rangeFromUnit
import love.xiaomu.radesign.core.rangeToUnit
import love.xiaomu.radesign.core.speedFromUnit
import love.xiaomu.radesign.core.speedToUnit
import love.xiaomu.radesign.core.timeFromUnit
import love.xiaomu.radesign.core.timeToUnit

/** Unit tables shared by all screens. Index-based to keep state simple. */
val freqLabels = listOf("Hz", "kHz", "MHz", "GHz", "THz")
val timeLabels = listOf("s", "ms", "µs", "ns")
val rangeLabels = listOf("m", "km")
val speedLabels = listOf("m/s", "km/s", "km/h")
val powerLabels = listOf("W", "kW", "MW")

private val freqUnits = listOf(FreqUnit.HZ, FreqUnit.KHZ, FreqUnit.MHZ, FreqUnit.GHZ, FreqUnit.THZ)
private val timeUnits = listOf(TimeUnit.S, TimeUnit.MS, TimeUnit.US, TimeUnit.NS)
private val rangeUnits = listOf(RangeUnit.M, RangeUnit.KM)
private val speedUnits = listOf(SpeedUnit.MPS, SpeedUnit.KMPS, SpeedUnit.KMPH)
private val powerUnits = listOf(PowerUnit.W, PowerUnit.KW, PowerUnit.MW)

fun freqTo(v: Double, i: Int): Double = freqToUnit(v, freqUnits[i])
fun freqFrom(v: Double, i: Int): Double = freqFromUnit(v, freqUnits[i])
fun timeTo(v: Double, i: Int): Double = timeToUnit(v, timeUnits[i])
fun timeFrom(v: Double, i: Int): Double = timeFromUnit(v, timeUnits[i])
fun rangeTo(v: Double, i: Int): Double = rangeToUnit(v, rangeUnits[i])
fun rangeFrom(v: Double, i: Int): Double = rangeFromUnit(v, rangeUnits[i])
fun speedTo(v: Double, i: Int): Double = speedToUnit(v, speedUnits[i])
fun speedFrom(v: Double, i: Int): Double = speedFromUnit(v, speedUnits[i])
fun powerTo(v: Double, i: Int): Double = powerToUnit(v, powerUnits[i])
fun powerFrom(v: Double, i: Int): Double = powerFromUnit(v, powerUnits[i])

/// Format a number with `sig` significant digits, trimming trailing zeros,
/// in plain (non-scientific) notation. Falls back to em dash for NaN/Inf.
fun formatNumber(v: Double, sig: Int = 6): String {
    if (!v.isFinite()) return "—"
    if (v == 0.0) return "0"
    val rounded = java.math.BigDecimal(v).round(java.math.MathContext(sig)).stripTrailingZeros()
    var s = rounded.toPlainString()
    if (s.length > 13) {
        // Very large/small magnitudes: fall back to scientific notation.
        s = java.math.BigDecimal(v).round(java.math.MathContext(sig)).toString()
    }
    return s
}

/// Scientific-friendly formatting for tiny/large magnitudes (e.g. 1e-6).
fun formatSci(v: Double, sig: Int = 4): String {
    if (!v.isFinite()) return "—"
    if (v == 0.0) return "0"
    val a = kotlin.math.abs(v)
    if (a in 1e-4..1e7) return formatNumber(v, sig)
    var s = String.format(java.util.Locale.US, "%.${sig - 1}e", v)
    s = s.replace("e-0", "e-").replace("e+0", "e+")
    if (s.contains(".")) s = s.trimEnd('0').trimEnd('.')
    return s.replace(".e", "e")
}

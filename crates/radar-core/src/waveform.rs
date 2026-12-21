//! Waveform definition and derived metrics.
//!
//! Ported from the original TypeScript `utils/waveform.tsx`, keeping the
//! identical conventions (SI units in, SI metrics out).

use crate::physics::SPEED_OF_LIGHT;

/// Waveform modulation type.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum Modulation {
    /// Unmodulated (simple) pulse.
    Simple,
    /// Linear frequency modulation (chirp).
    Lfm,
}

/// Waveform parameters. All fields use SI units:
/// bandwidth / PRF / carrier / sample rate in Hz, pulse width in s.
#[derive(Debug, Clone, uniffi::Record)]
pub struct Waveform {
    pub modulation: Modulation,
    pub bandwidth: f64,
    pub pulse_width: f64,
    pub num_pulses: u32,
    pub prf: f64,
    pub carrier_freq: f64,
    pub sample_rate: f64,
}

/// Derived waveform metrics (all SI units; `duty_rate` is dimensionless).
#[derive(Debug, Clone, uniffi::Record)]
pub struct WaveformMetrics {
    pub wavelength: f64,
    pub pri: f64,
    pub range_res: f64,
    pub range_gate_spacing: f64,
    pub range_unambiguous: f64,
    pub speed_res: f64,
    pub speed_unambiguous: f64,
    pub duty_rate: f64,
}

/// Domain validation / computation error surfaced through the FFI layer.
#[derive(Debug, Clone, PartialEq, uniffi::Error)]
pub enum RadarError {
    InvalidParameter { reason: String },
}

impl std::fmt::Display for RadarError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            RadarError::InvalidParameter { reason } => write!(f, "invalid parameter: {reason}"),
        }
    }
}

impl std::error::Error for RadarError {}

fn require_positive(name: &str, value: f64) -> Result<(), RadarError> {
    if value > 0.0 {
        Ok(())
    } else {
        Err(RadarError::InvalidParameter {
            reason: format!("{name} must be > 0, got {value}"),
        })
    }
}

/// Compute all derived metrics of a waveform.
///
/// Returns an error when a required parameter is non-positive.
#[uniffi::export]
pub fn waveform_metrics(wf: &Waveform) -> Result<WaveformMetrics, RadarError> {
    require_positive("pulse_width", wf.pulse_width)?;
    require_positive("prf", wf.prf)?;
    require_positive("carrier_freq", wf.carrier_freq)?;

    let wavelength = SPEED_OF_LIGHT / wf.carrier_freq;
    let pri = 1.0 / wf.prf;

    let range_res = match wf.modulation {
        Modulation::Simple => SPEED_OF_LIGHT * wf.pulse_width / 2.0,
        Modulation::Lfm => SPEED_OF_LIGHT / 2.0 / wf.bandwidth,
    };
    // For LFM the range resolution is not governed by pulse width, but the
    // range gate spacing still is.
    require_positive("sample_rate", wf.sample_rate)?;
    let range_gate_spacing = SPEED_OF_LIGHT * wf.pulse_width / 2.0 / wf.sample_rate;

    if wf.modulation == Modulation::Lfm {
        require_positive("bandwidth", wf.bandwidth)?;
    }

    let range_unambiguous = SPEED_OF_LIGHT / 2.0 / wf.prf;
    let speed_unambiguous = wf.prf * wavelength / 2.0;
    let speed_res = speed_unambiguous / wf.num_pulses as f64;
    let duty_rate = wf.pulse_width * wf.prf;

    Ok(WaveformMetrics {
        wavelength,
        pri,
        range_res,
        range_gate_spacing,
        range_unambiguous,
        speed_res,
        speed_unambiguous,
        duty_rate,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Golden values ported from the original TS implementation with its
    /// default waveform: LFM, B=5 MHz, tau=10 us, N=128, PRF=10 kHz,
    /// fc=10 GHz, fs=10 MHz.
    fn default_lfm() -> Waveform {
        Waveform {
            modulation: Modulation::Lfm,
            bandwidth: 5e6,
            pulse_width: 10e-6,
            num_pulses: 128,
            prf: 10e3,
            carrier_freq: 10e9,
            sample_rate: 10e6,
        }
    }

    #[test]
    fn lfm_metrics_match_ts_reference() {
        let m = waveform_metrics(&default_lfm()).unwrap();
        let c = 299_792_458.0;
        assert!((m.range_res - c / 2.0 / 5e6).abs() < 1e-9); // c / 2B ~ 29.98 m
        assert!((m.wavelength - c / 10e9).abs() < 1e-12); // ~0.03 m
        assert!((m.pri - 1e-4).abs() < 1e-12);
        assert!((m.range_unambiguous - c / 2.0 / 10e3).abs() < 1e-6);
        // Kept identical to the original TS formula (c*tau/2/fs) for parity.
        assert!((m.range_gate_spacing - c * 10e-6 / 2.0 / 10e6).abs() < 1e-12);
        assert!((m.speed_unambiguous - 10e3 * (c / 10e9) / 2.0).abs() < 1e-9);
        assert!((m.speed_res - 10e3 * (c / 10e9) / 2.0 / 128.0).abs() < 1e-12);
        assert!((m.duty_rate - 0.1).abs() < 1e-12);
    }

    #[test]
    fn simple_pulse_range_res() {
        let wf = Waveform {
            modulation: Modulation::Simple,
            bandwidth: 5e6,
            pulse_width: 10e-6,
            num_pulses: 128,
            prf: 10e3,
            carrier_freq: 10e9,
            sample_rate: 10e6,
        };
        let m = waveform_metrics(&wf).unwrap();
        assert!((m.range_res - 299_792_458.0 * 10e-6 / 2.0).abs() < 1e-6); // c*tau/2
    }

    #[test]
    fn rejects_non_positive() {
        let mut wf = default_lfm();
        wf.prf = 0.0;
        assert!(matches!(
            waveform_metrics(&wf),
            Err(RadarError::InvalidParameter { .. })
        ));
        wf.prf = 10e3;
        wf.bandwidth = -1.0;
        assert!(waveform_metrics(&wf).is_err());
    }
}

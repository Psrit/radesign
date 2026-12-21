//! Radar range equation and detection-threshold calculations.
//!
//! SNR requirements are estimated with Albersheim's empirical equation
//! (non-coherent integration of `N` identical pulses, linear detector).
//! The approximation is accurate to about ±0.2 dB for
//! 0.1 ≤ Pd ≤ 0.9, 1e-7 ≤ Pfa ≤ 1e-3 and N ≤ ~80; outside that range the
//! result is still computed but should be treated as indicative.

use crate::physics::{BOLTZMANN, REF_TEMPERATURE, SPEED_OF_LIGHT};
use crate::waveform::RadarError;

/// Monostatic radar system parameters (SI units; dB values in dB).
#[derive(Debug, Clone, uniffi::Record)]
pub struct RadarParams {
    /// Peak transmit power (W).
    pub peak_power_w: f64,
    /// Antenna gain (dB, transmit = receive assumed).
    pub antenna_gain_db: f64,
    /// Carrier frequency (Hz).
    pub carrier_freq_hz: f64,
    /// Target radar cross-section (m²).
    pub rcs_m2: f64,
    /// Total system losses (dB).
    pub system_losses_db: f64,
    /// Receiver noise figure (dB).
    pub noise_figure_db: f64,
    /// Receiver noise bandwidth (Hz).
    pub bandwidth_hz: f64,
    /// Probability of false alarm per detection cell.
    pub pfa: f64,
    /// Required probability of detection.
    pub pd: f64,
    /// Number of non-coherently integrated pulses.
    pub num_pulses_noncoherent: u32,
    /// Reference range for the SNR readout (m). 0 disables the readout.
    pub reference_range_m: f64,
}

/// Detection performance results (SI units, dB values in dB).
#[derive(Debug, Clone, uniffi::Record)]
pub struct DetectionResult {
    pub wavelength_m: f64,
    /// Integrated receiver noise power over the bandwidth (W).
    pub noise_power_w: f64,
    /// Single-pulse SNR required to reach (Pd, Pfa) after integration (dB).
    pub snr_required_db: f64,
    /// Minimum detectable signal power (W).
    pub min_detectable_signal_w: f64,
    /// Maximum detection range (m).
    pub max_range_m: f64,
    /// SNR achieved at the reference range, if enabled (dB).
    pub snr_at_reference_db: Option<f64>,
}

/// Albersheim's equation: required single-pulse SNR (dB) for a given
/// (Pfa, Pd) with non-coherent integration of `n` pulses.
#[uniffi::export]
pub fn albersheim_snr_db(pfa: f64, pd: f64, n: u32) -> Result<f64, RadarError> {
    if !(pfa > 0.0 && pfa < 1.0) {
        return Err(RadarError::InvalidParameter {
            reason: format!("pfa must be in (0, 1), got {pfa}"),
        });
    }
    if !(pd > 0.0 && pd < 1.0) {
        return Err(RadarError::InvalidParameter {
            reason: format!("pd must be in (0, 1), got {pd}"),
        });
    }
    if n == 0 {
        return Err(RadarError::InvalidParameter {
            reason: "number of pulses must be >= 1".into(),
        });
    }

    let a = (0.62 / pfa).ln();
    let b = (pd / (1.0 - pd)).ln();
    let nf = n as f64;
    let snr_db =
        -5.0 * nf.log10() + (6.2 + 4.54 / (nf + 0.44).sqrt()) * (a + 0.12 * a * b + 1.7 * b).log10();
    Ok(snr_db)
}

fn db_to_lin(db: f64) -> f64 {
    10f64.powf(db / 10.0)
}

/// Solve the radar range equation for the given parameters.
#[uniffi::export]
pub fn detect(params: &RadarParams) -> Result<DetectionResult, RadarError> {
    for (name, v) in [
        ("peak_power_w", params.peak_power_w),
        ("antenna_gain_db", params.antenna_gain_db),
        ("carrier_freq_hz", params.carrier_freq_hz),
        ("rcs_m2", params.rcs_m2),
        ("bandwidth_hz", params.bandwidth_hz),
    ] {
        if v <= 0.0 {
            return Err(RadarError::InvalidParameter {
                reason: format!("{name} must be > 0, got {v}"),
            });
        }
    }
    let snr_required_db = albersheim_snr_db(params.pfa, params.pd, params.num_pulses_noncoherent)?;

    let lambda = SPEED_OF_LIGHT / params.carrier_freq_hz;
    let noise_power_w = BOLTZMANN * REF_TEMPERATURE * params.bandwidth_hz
        * db_to_lin(params.noise_figure_db);
    // SNR_required is per single pulse; losses apply to the whole budget.
    let smin = noise_power_w * db_to_lin(snr_required_db) * db_to_lin(params.system_losses_db);

    let gain = db_to_lin(params.antenna_gain_db);
    // Rmax^4 = Pt * G^2 * lambda^2 * sigma / ((4*pi)^3 * Smin)
    let rmax4 = params.peak_power_w * gain * gain * lambda * lambda * params.rcs_m2
        / ((4.0 * std::f64::consts::PI).powi(3) * smin);
    let rmax = rmax4.powf(0.25);

    let snr_at_reference_db = if params.reference_range_m > 0.0 {
        let r = params.reference_range_m;
        let snr = params.peak_power_w * gain * gain * lambda * lambda * params.rcs_m2
            / ((4.0 * std::f64::consts::PI).powi(3) * r.powi(4) * noise_power_w * db_to_lin(params.system_losses_db));
        Some(10.0 * snr.log10())
    } else {
        None
    };

    Ok(DetectionResult {
        wavelength_m: lambda,
        noise_power_w,
        snr_required_db,
        min_detectable_signal_w: smin,
        max_range_m: rmax,
        snr_at_reference_db,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn albersheim_single_pulse_reference_point() {
        // Classic reference: single pulse, Pd = 0.9, Pfa = 1e-6
        // => ~13.1 dB (Albersheim's own example; detection doctrine value).
        let snr = albersheim_snr_db(1e-6, 0.9, 1).unwrap();
        assert!((snr - 13.14).abs() < 0.35, "got {snr}");
    }

    #[test]
    fn albersheim_monotonicity() {
        // More integrated pulses -> less per-pulse SNR needed.
        assert!(albersheim_snr_db(1e-6, 0.9, 10).unwrap() < albersheim_snr_db(1e-6, 0.9, 1).unwrap());
        // Higher Pd -> more SNR needed.
        assert!(albersheim_snr_db(1e-6, 0.99, 1).unwrap() > albersheim_snr_db(1e-6, 0.9, 1).unwrap());
        // Looser Pfa -> less SNR needed.
        assert!(albersheim_snr_db(1e-4, 0.9, 1).unwrap() < albersheim_snr_db(1e-6, 0.9, 1).unwrap());
    }

    #[test]
    fn detect_range_golden() {
        // Hand-checked configuration: 1 MW peak, 30 dB gain, X-band-ish 3 GHz,
        // 5 m2 RCS, 6 dB losses, 3 dB NF, 1 MHz bandwidth, Pd=.9, Pfa=1e-6.
        let params = RadarParams {
            peak_power_w: 1e6,
            antenna_gain_db: 30.0,
            carrier_freq_hz: 3e9,
            rcs_m2: 5.0,
            system_losses_db: 6.0,
            noise_figure_db: 3.0,
            bandwidth_hz: 1e6,
            pfa: 1e-6,
            pd: 0.9,
            num_pulses_noncoherent: 1,
            reference_range_m: 100e3,
        };
        let r = detect(&params).unwrap();
        // Analytic walk-through: SNR_req(Albersheim) = 13.115 dB,
        // Smin = k*T0*B*F*SNR*L = 8.005e-15 * 20.46 * 4 = 6.55e-13 W,
        // Rmax = (Pt*G^2*l^2*sigma / ((4pi)^3*Smin))^(1/4) ~= 78.7 km.
        assert!((r.max_range_m - 78.7e3).abs() < 5e3, "got {} m", r.max_range_m);
        assert!((r.wavelength_m - 0.0999).abs() < 1e-3);
        let snr_ref = r.snr_at_reference_db.unwrap();
        // Rmax is where SNR equals the required threshold (13.1 dB here).
        // At 100 km the inverse-fourth-power falloff costs
        // 40*log10(100/78.7) ~ 4.2 dB => SNR ~ 8.9 dB.
        assert!(snr_ref > 8.0 && snr_ref < 10.0, "snr@100km = {snr_ref}");
        assert!(snr_ref < r.snr_required_db);
    }

    #[test]
    fn rejects_bad_probabilities() {
        let base = RadarParams {
            peak_power_w: 1e6,
            antenna_gain_db: 30.0,
            carrier_freq_hz: 3e9,
            rcs_m2: 5.0,
            system_losses_db: 6.0,
            noise_figure_db: 3.0,
            bandwidth_hz: 1e6,
            pfa: 1e-6,
            pd: 0.9,
            num_pulses_noncoherent: 1,
            reference_range_m: 0.0,
        };
        let mut p = base.clone();
        p.pd = 1.5;
        assert!(detect(&p).is_err());
        let mut p = base;
        p.pfa = 0.0;
        assert!(detect(&p).is_err());
    }
}

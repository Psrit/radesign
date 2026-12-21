//! Uniform planar array (UPA) pattern computation.
//!
//! The array factor is evaluated in direction-cosine space (u, v). Because
//! the amplitude taper is separable (outer product of the x and y line-array
//! weights), the full UPA factor factorizes: AF(u, v) = AFx(u) * AFy(v),
//! which keeps the numeric directivity integral cheap.
//!
//! HPBW/SLL are measured on the principal planes through the steered
//! boresight: the -3 dB width is steering-invariant in direction-cosine
//! space, so it is converted through asin about the steered center — the
//! reported angular width broadens by ~1/cos(theta0) off broadside.

use crate::waveform::RadarError;

/// Amplitude taper across both array axes.
#[derive(Debug, Clone, uniffi::Enum)]
pub enum Taper {
    Uniform,
    /// Taylor n-bar taper with the given design sidelobe level (dB, positive
    /// number, e.g. 30 for -30 dB) and nbar parameter (use 4 if unsure).
    Taylor { sll_db: f64, nbar: u32 },
}

/// Antenna array parameters.
///
/// Geometry: the array face lies in the x–z plane — cols along +x (right),
/// rows along +z (up), +y is the broadside normal. Azimuth is measured from
/// +y (boresight) in the horizontal x–y plane (the bearing of the direction
/// vector projected onto x–y); elevation is measured from the horizontal
/// plane, positive toward +z.
#[derive(Debug, Clone, uniffi::Record)]
pub struct AntennaParams {
    /// Number of elements along x.
    pub cols: u32,
    /// Number of elements along z (array rows).
    pub rows: u32,
    /// Element spacing along x, in wavelengths.
    pub dx_lambda: f64,
    /// Element spacing along z, in wavelengths.
    pub dy_lambda: f64,
    pub taper: Taper,
    /// Beam steering azimuth (deg, 0 = boresight +y, positive toward +x).
    pub steer_az_deg: f64,
    /// Beam steering elevation (deg, 0 = horizontal plane, positive up / +z).
    pub steer_el_deg: f64,
}

/// Computed antenna pattern and metrics.
#[derive(Debug, Clone, uniffi::Record)]
pub struct AntennaResult {
    /// Azimuth cut angles (deg, -180..180).
    pub az_angles_deg: Vec<f64>,
    /// Azimuth cut gain, normalized to 0 dB at peak (dB).
    pub az_gains_db: Vec<f64>,
    /// Elevation cut angles (deg, -90..90; negative angles mirror phi+180).
    pub el_angles_deg: Vec<f64>,
    /// Elevation cut gain, normalized to 0 dB at peak (dB).
    pub el_gains_db: Vec<f64>,
    pub hpbw_az_deg: Option<f64>,
    pub hpbw_el_deg: Option<f64>,
    /// Peak sidelobe level in the azimuth cut (dB, negative).
    pub sll_az_db: Option<f64>,
    /// Peak sidelobe level in the elevation cut (dB, negative).
    pub sll_el_db: Option<f64>,
    pub directivity_dbi: f64,
}

const AZ_STEP_DEG: f64 = 0.5;
const EL_STEP_DEG: f64 = 0.5;

/// Full pattern grid for 3-D rendering: gains_db[row-major] over elevation
/// (−90..90, rows) × azimuth (−180..180, cols), both sampled at `step_deg`
/// (clamped to 1..10). Peak-normalized to 0 dB. az = 180 duplicates az =
/// −180 and is excluded.
#[derive(Debug, Clone, uniffi::Record)]
pub struct AntennaGridResult {
    pub el_deg: Vec<f64>,
    pub az_deg: Vec<f64>,
    pub gains_db: Vec<f64>,
}

#[uniffi::export]
pub fn antenna_grid(params: &AntennaParams, step_deg: f64) -> Result<AntennaGridResult, RadarError> {
    let upa = Upa::new(params)?;
    let step = step_deg.clamp(0.5, 10.0);

    let mut el = Vec::new();
    let mut e = -90.0;
    while e <= 90.0 {
        el.push(e);
        e += step;
    }
    let mut az = Vec::new();
    let mut a = -180.0;
    while a < 180.0 {
        az.push(a);
        a += step;
    }

    let mut gains = Vec::with_capacity(el.len() * az.len());
    for e in &el {
        for a in &az {
            let g = 10.0 * upa.gain(*a, *e).log10();
            gains.push(g);
        }
    }
    Ok(AntennaGridResult {
        el_deg: el,
        az_deg: az,
        gains_db: gains,
    })
}

/// Taylor n-bar line-source weights (MATLAB `taylorwin` formulation).
/// Returns N weights for element positions n = 0..N-1.
fn taylor_weights(n: usize, sll_db: f64, nbar: usize) -> Vec<f64> {
    let nbar = nbar.max(1).min(n / 2 + 1);
    let a = (10f64.powf(sll_db / 20.0)).acosh() / std::f64::consts::PI;
    let sigma = nbar as f64 / (a * a + (nbar as f64 - 0.5).powi(2)).sqrt();

    // Squared zero locations zbar_k^2 = sigma^2 * (A^2 + (k-0.5)^2)
    let z2: Vec<f64> = (1..nbar)
        .map(|k| sigma * sigma * (a * a + (k as f64 - 0.5).powi(2)))
        .collect();

    // Coefficients F_m, m = 1..nbar-1.
    // Numerator runs over ALL k (including k == m); only the denominator
    // skips k == m (see Carrara/Goodman/Majewski, Spotlight SAR, or the
    // scipy.signal.windows.taylor reference implementation).
    let mut fm: Vec<f64> = Vec::with_capacity(nbar.saturating_sub(1));
    for m in 1..nbar {
        let mf = m as f64;
        let mut prod_num = 1.0;
        for k in 1..nbar {
            prod_num *= 1.0 - mf * mf / z2[k - 1];
        }
        let mut prod_den = 1.0;
        for k in 1..nbar {
            if k == m {
                continue;
            }
            let kf = k as f64;
            prod_den *= 1.0 - mf * mf / (kf * kf);
        }
        let sign = if m % 2 == 1 { 1.0 } else { -1.0 };
        fm.push(sign * prod_num / (2.0 * prod_den));
    }

    let n_f = n as f64;
    let center = (n_f - 1.0) / 2.0;
    (0..n)
        .map(|i| {
            let x = i as f64 - center;
            let mut w = 1.0;
            for (m, f) in fm.iter().enumerate() {
                let m = m as f64 + 1.0;
                w += 2.0 * f * (2.0 * std::f64::consts::PI * m * x / n_f).cos();
            }
            w
        })
        .collect()
}

fn line_weights(n: usize, taper: &Taper) -> Result<Vec<f64>, RadarError> {
    if n == 0 {
        return Err(RadarError::InvalidParameter {
            reason: "array size must be >= 1".into(),
        });
    }
    match taper {
        Taper::Uniform => Ok(vec![1.0; n]),
        Taper::Taylor { sll_db, nbar } => {
            if *sll_db <= 0.0 {
                return Err(RadarError::InvalidParameter {
                    reason: format!("Taylor sll_db must be > 0, got {sll_db}"),
                });
            }
            if n < 4 {
                return Ok(vec![1.0; n]); // taper meaningless on tiny arrays
            }
            Ok(taylor_weights(n, *sll_db, *nbar as usize))
        }
    }
}

/// One axis of the array. `af(s)` evaluates |AF| at direction cosine `s`
/// relative to the steered position (s - s0).
struct LineArray {
    n: i32,
    d_lambda: f64,
    weights: Vec<f64>,
}

impl LineArray {
    /// |AF| at direction cosine `s` (absolute, not relative).
    fn af(&self, s: f64) -> f64 {
        let n_f = self.n as f64;
        let center = (n_f - 1.0) / 2.0;
        let two_pi = 2.0 * std::f64::consts::PI;
        let mut re = 0.0;
        let mut im = 0.0;
        for (i, w) in self.weights.iter().enumerate() {
            let phase = two_pi * self.d_lambda * (i as f64 - center) * s;
            re += w * phase.cos();
            im += w * phase.sin();
        }
        (re * re + im * im).sqrt()
    }
}

struct Upa {
    x: LineArray,
    y: LineArray,
    /// Direction cosine along x at the steered boresight.
    l0: f64,
    /// Direction cosine along z at the steered boresight.
    n0: f64,
    /// |AF| at the steered boresight (normalization), computed once.
    af_max: f64,
}

impl Upa {
    fn new(params: &AntennaParams) -> Result<Self, RadarError> {
        for (name, v) in [
            ("dx_lambda", params.dx_lambda),
            ("dy_lambda", params.dy_lambda),
        ] {
            if v <= 0.0 {
                return Err(RadarError::InvalidParameter {
                    reason: format!("{name} must be > 0, got {v}"),
                });
            }
        }
        let rows = params.rows.clamp(1, 512) as usize;
        let cols = params.cols.clamp(1, 512) as usize;
        let wx = line_weights(cols, &params.taper)?;
        let wy = line_weights(rows, &params.taper)?;

        let az = params.steer_az_deg.to_radians();
        let el = params.steer_el_deg.clamp(-89.9, 89.9).to_radians();
        let l0 = az.sin() * el.cos();
        let n0 = el.sin();

        let x = LineArray {
            n: cols as i32,
            d_lambda: params.dx_lambda,
            weights: wx,
        };
        let y = LineArray {
            n: rows as i32,
            d_lambda: params.dy_lambda,
            weights: wy,
        };
        let af_max = x.af(0.0) * y.af(0.0);

        Ok(Upa { x, y, l0, n0, af_max })
    }

    /// Normalized power gain (linear, peak = 1) at (azimuth, elevation).
    ///
    /// Steering is applied by evaluating the static array factor at the
    /// *relative* direction cosines (l - l0, n - n0), which is equivalent
    /// to feeding the phases exp(-j 2 pi d m s0). The broadside factor
    /// AF(0) = sum(weights) is the maximum, so it normalizes the gain.
    fn gain(&self, az_deg: f64, el_deg: f64) -> f64 {
        let az = az_deg.to_radians();
        let el = el_deg.clamp(-89.9, 89.9).to_radians();
        let l = az.sin() * el.cos();
        let n = el.sin();
        let af = self.x.af(l - self.l0) * self.y.af(n - self.n0);
        (af / self.af_max).powi(2)
    }
}

/// Find peak, -3 dB width and first-sidelobe level of a cut.
/// Angles are the axis values, gains are dB (peak = 0).
fn analyze_cut(angles: &[f64], gains: &[f64]) -> (Option<f64>, Option<f64>) {
    let peak = match gains.iter().cloned().fold(f64::MIN, f64::max) {
        p if p > f64::MIN => p,
        _ => return (None, None),
    };
    let i_peak = gains
        .iter()
        .position(|g| *g == peak)
        .unwrap_or(0);

    // HPBW: interpolate the -3 dB crossings on both sides of the peak.
    let level = peak - 3.0;
    let mut left = None;
    let mut right = None;
    for i in (1..=i_peak).rev() {
        if gains[i - 1] <= level && gains[i] > level {
            let t = (level - gains[i - 1]) / (gains[i] - gains[i - 1]);
            left = Some(angles[i - 1] + t * (angles[i] - angles[i - 1]));
            break;
        }
    }
    for i in i_peak..gains.len() - 1 {
        if gains[i + 1] <= level && gains[i] > level {
            let t = (gains[i] - level) / (gains[i] - gains[i + 1]);
            right = Some(angles[i] + t * (angles[i + 1] - angles[i]));
            break;
        }
    }
    let hpbw = match (left, right) {
        (Some(l), Some(r)) => Some(r - l),
        // Peak clamped to one border: double the single-sided width.
        (None, Some(r)) => Some(2.0 * (r - angles[i_peak])),
        (Some(l), None) => Some(2.0 * (angles[i_peak] - l)),
        (None, None) => None,
    };

    // First sidelobe: past the -3 dB crossing, walk down to the first null
    // (local minimum), then up to the next local maximum.
    let first_sidelobe = |start: i64, step: i64| -> Option<f64> {
        let len = gains.len() as i64;
        let mut i = start;
        // 1. leave the main lobe
        while i >= 0 && i < len && gains[i as usize] >= level {
            i += step;
        }
        if i < 0 || i >= len {
            return None;
        }
        // 2. descend to the first local minimum
        while i + step >= 0 && i + step < len && gains[(i + step) as usize] <= gains[i as usize] {
            i += step;
        }
        if i + step < 0 || i + step >= len {
            return None;
        }
        // 3. rise to the next local maximum = sidelobe peak
        i += step;
        while i + step >= 0 && i + step < len && gains[(i + step) as usize] >= gains[i as usize] {
            i += step;
        }
        Some(gains[i as usize] - peak)
    };
    let right = first_sidelobe(i_peak as i64 + 1, 1);
    let left = first_sidelobe(i_peak as i64 - 1, -1);
    let sll = match (left, right) {
        (Some(l), Some(r)) => Some(l.max(r)),
        (Some(l), None) => Some(l),
        (None, Some(r)) => Some(r),
        (None, None) => None,
    };

    (hpbw, sll)
}

/// Principal-plane beamwidth (deg) and first-sidelobe level (dB) of a
/// line array, evaluated in direction-cosine space about the steered
/// boresight `s0`. The −3 dB width is steering-invariant in cosine space;
/// mapping its endpoints through asin yields the true angular width, which
/// broadens by ~1/cos(θ0) as the beam scans off broadside. (The cut plots
/// use the cone/plane sweeps, these use the main planes so the metrics are
/// always defined.)
fn line_metrics(la: &LineArray, s0: f64) -> (Option<f64>, Option<f64>) {
    let n = 4001usize;
    let peak = la.af(s0);
    if !(peak > 0.0) {
        return (None, None);
    }
    let mut s_axis = Vec::with_capacity(n);
    let mut gains_db = Vec::with_capacity(n);
    for i in 0..n {
        let s = -1.0 + 2.0 * i as f64 / (n - 1) as f64;
        s_axis.push(s);
        gains_db.push(20.0 * (la.af(s) / peak).log10());
    }
    let (hpbw_s, sll) = analyze_cut(&s_axis, &gains_db);
    // Angular span between the two -3 dB direction cosines.
    let hpbw_deg = hpbw_s.map(|w| {
        let lo = (s0 - w / 2.0).clamp(-0.999, 0.999);
        let hi = (s0 + w / 2.0).clamp(-0.999, 0.999);
        (hi.asin() - lo.asin()).to_degrees()
    });
    (hpbw_deg, sll)
}

/// Compute the azimuth/elevation cuts and integral metrics of the array.
#[uniffi::export]
pub fn antenna_pattern(params: &AntennaParams) -> Result<AntennaResult, RadarError> {
    let upa = Upa::new(params)?;

    // Azimuth cut: sweep az at el = steer_el (the horizontal-plane bearing).
    let mut az_angles = Vec::with_capacity(720);
    let mut az_gains = Vec::with_capacity(720);
    let mut a = -180.0;
    while a < 180.0 {
        let g = 10.0 * upa.gain(a, params.steer_el_deg.clamp(-89.9, 89.9)).log10();
        az_angles.push(a);
        az_gains.push(g);
        a += AZ_STEP_DEG;
    }

    // Elevation cut: sweep el at az = steer_az (the vertical plane cut).
    let mut el_angles = Vec::with_capacity(361);
    let mut el_gains = Vec::with_capacity(361);
    let mut e = -90.0;
    while e <= 90.0 {
        let g = 10.0 * upa.gain(params.steer_az_deg, e).log10();
        el_angles.push(e);
        el_gains.push(g);
        e += EL_STEP_DEG;
    }

    // Directivity: D = 4*pi*F(max)^2 / int int F^2 cos(el) d_el d_az,
    // integrated over the FORWARD hemisphere only (az in [-90, 90]) — the
    // textbook reflector-backed aperture value. (Isotropic elements make
    // the raw AF front/back-symmetric; a back lobe would halve D.)
    // 1-degree midpoint grid; F^2 = afx^2 * afy^2 keeps this fast.
    let mut integral = 0.0;
    let mut el: f64 = -89.5;
    while el < 90.0 {
        let w = el.to_radians().cos();
        let mut row = 0.0;
        let mut a: f64 = -89.5;
        while a < 90.0 {
            let f = upa.gain(a, el); // normalized gain == F^2/F0^2
            row += f;
            a += 1.0;
        }
        integral += row * w;
        el += 1.0;
    }
    integral *= 1.0f64.to_radians().powi(2); // (d_el * d_az)
    let d = 4.0 * std::f64::consts::PI / integral;

    let (hpbw_az, sll_az) = line_metrics(&upa.x, upa.l0);
    let (hpbw_el, sll_el) = line_metrics(&upa.y, upa.n0);

    Ok(AntennaResult {
        az_angles_deg: az_angles,
        az_gains_db: az_gains,
        el_angles_deg: el_angles,
        el_gains_db: el_gains,
        hpbw_az_deg: hpbw_az,
        hpbw_el_deg: hpbw_el,
        sll_az_db: sll_az,
        sll_el_db: sll_el,
        directivity_dbi: 10.0 * d.log10(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn uniform_16x16() -> AntennaParams {
        AntennaParams {
            cols: 16,
            rows: 16,
            dx_lambda: 0.5,
            dy_lambda: 0.5,
            taper: Taper::Uniform,
            steer_az_deg: 0.0,
            steer_el_deg: 0.0,
        }
    }

    #[test]
    fn uniform_broadside_el_cut_and_directivity() {
        let r = antenna_pattern(&uniform_16x16()).unwrap();
        // Physical aperture D ~ 4*pi*16*16*0.25 = 804 => 29.05 dBi (numerically
        // a bit below the ideal large-aperture value for a small array).
        assert!(
            r.directivity_dbi > 28.0 && r.directivity_dbi < 30.0,
            "directivity {} dBi",
            r.directivity_dbi
        );
        // HPBW of a 16-element uniform line, 0.5 lambda spacing:
        // 0.886 * lambda / (N*d) = 6.35 deg, from the principal-plane
        // (direction-cosine) spectra — always defined, broadside included.
        let hpbw_el = r.hpbw_el_deg.unwrap();
        assert!((hpbw_el - 6.35).abs() < 0.6, "hpbw_el {hpbw_el}");
        let hpbw_az = r.hpbw_az_deg.unwrap();
        assert!((hpbw_az - 6.35).abs() < 0.6, "hpbw_az {hpbw_az}");
        // Uniform line array first sidelobe ~ -13.2 dB.
        let sll = r.sll_el_db.unwrap();
        assert!(sll < -12.0 && sll > -15.0, "sll_el {sll}");
    }

    #[test]
    fn principal_plane_metrics_robust_under_steering() {
        let mut p = uniform_16x16();
        p.steer_el_deg = 20.0;
        let r = antenna_pattern(&p).unwrap();
        // Principal-plane beamwidths do not change with steering.
        let hpbw_az = r.hpbw_az_deg.unwrap();
        assert!((hpbw_az - 6.35).abs() < 0.7, "hpbw_az {hpbw_az}");
        let hpbw_el = r.hpbw_el_deg.unwrap();
        assert!((hpbw_el - 6.35).abs() < 0.7, "hpbw_el {hpbw_el}");
        // Sidelobe levels unchanged (-13.2 dB for uniform).
        let sll = r.sll_az_db.unwrap();
        assert!(sll < -12.0 && sll > -15.5, "sll_az {sll}");
    }

    #[test]
    fn taylor_taper_reaches_design_sll() {
        let mut p = uniform_16x16();
        p.taper = Taper::Taylor {
            sll_db: 30.0,
            nbar: 4,
        };
        let r = antenna_pattern(&p).unwrap();
        // The taper suppresses sidelobes near the design level (a 16x16 array
        // is short, so allow generous tolerance around -30 dB).
        let sll = r.sll_el_db.unwrap();
        assert!(sll < -20.0, "taylor sll should be well below uniform, got {sll}");
        // And it broadens the beam noticeably (1.15x+ vs uniform 6.35 deg).
        let hpbw = r.hpbw_el_deg.unwrap();
        assert!(hpbw > 6.6, "taylor hpbw {hpbw}");
    }

    #[test]
    fn steered_beam_moves_the_peak() {
        let mut p = uniform_16x16();
        p.steer_az_deg = 30.0;
        p.steer_el_deg = 20.0;
        let r = antenna_pattern(&p).unwrap();
        // Az cut is taken at el = 20; the beam should peak near az = 30.
        // Isotropic elements also produce a mirror peak at az = 210, so the
        // search is restricted to the forward sector |az| <= 90.
        let (peak_idx, _) = r
            .az_gains_db
            .iter()
            .enumerate()
            .filter(|(i, _)| r.az_angles_deg[*i].abs() <= 90.0)
            .max_by(|a, b| a.1.partial_cmp(b.1).unwrap())
            .unwrap();
        let peak_angle = r.az_angles_deg[peak_idx];
        assert!((peak_angle - 30.0).abs() <= 1.0, "az peak at {peak_angle}");
        // El cut peaks near el = 20.
        let (peak_idx, _) = r
            .el_gains_db
            .iter()
            .enumerate()
            .max_by(|a, b| a.1.partial_cmp(b.1).unwrap())
            .unwrap();
        let peak_angle = r.el_angles_deg[peak_idx];
        assert!((peak_angle - 20.0).abs() <= 1.0, "el peak at {peak_angle}");
    }

    #[test]
    fn steered_az_beam_broadens_in_angle_space() {
        let mut p = uniform_16x16();
        let bore = antenna_pattern(&p).unwrap();
        let b_az = bore.hpbw_az_deg.unwrap();
        let b_el = bore.hpbw_el_deg.unwrap();

        p.steer_az_deg = 60.0;
        let r = antenna_pattern(&p).unwrap();
        let s_az = r.hpbw_az_deg.unwrap();
        // Scanning to 60° roughly doubles the azimuth HPBW (~1/cos 60°).
        assert!(s_az > b_az * 1.8, "steered az hpbw {s_az} vs boresight {b_az}");
        // Azimuth steering must leave the elevation HPBW untouched.
        let s_el = r.hpbw_el_deg.unwrap();
        assert!(
            (s_el - b_el).abs() < 0.05,
            "el hpbw changed under az steering: {b_el} vs {s_el}"
        );
    }

    #[test]
    fn rejects_bad_input() {
        let mut p = uniform_16x16();
        p.dx_lambda = 0.0;
        assert!(antenna_pattern(&p).is_err());
    }

    #[test]
    fn grid_shape_and_peak() {
        let r = antenna_pattern(&uniform_16x16()).unwrap();
        let g = antenna_grid(&uniform_16x16(), 3.0).unwrap();
        // el -90..90 step 3 => 61 rows, az -180..177 step 3 => 120 cols.
        assert_eq!(g.el_deg.len(), 61);
        assert_eq!(g.az_deg.len(), 120);
        assert_eq!(g.gains_db.len(), 61 * 120);
        // Peak (0 dB) must sit at el=0, az=0 for broadside.
        let peak = g.gains_db.iter().cloned().fold(f64::MIN, f64::max);
        assert!((peak - r.az_gains_db.iter().cloned().fold(f64::MIN, f64::max)).abs() < 1e-6);
        let i0 = (0.0 - (-90.0)) / 3.0; // el = 0 row
        let j0 = (0.0 - (-180.0)) / 3.0; // az = 0 col
        let idx = (i0 as usize) * g.az_deg.len() + (j0 as usize);
        assert!(g.gains_db[idx] > -0.01, "grid[el=0,az=0] = {}", g.gains_db[idx]);
        // Symmetry: el=+x and el=−x rows are identical for broadside steering.
        let i_plus = (33.0 - (-90.0)) / 3.0;
        let i_minus = (-33.0 - (-90.0)) / 3.0;
        let idx_plus = (i_plus as usize) * g.az_deg.len() + (j0 as usize);
        let idx_minus = (i_minus as usize) * g.az_deg.len() + (j0 as usize);
        assert!((g.gains_db[idx_plus] - g.gains_db[idx_minus]).abs() < 1e-9);
    }
}


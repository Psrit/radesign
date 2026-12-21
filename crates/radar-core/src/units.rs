//! Unit conversion helpers.
//!
//! The core computes everything in SI units. Display units are converted
//! with the functions in this module so that both platforms (Kotlin /
//! Swift) share one implementation.

/// Frequency units. Named `Khz`/`Mhz`… (not `KHz`) so that UniFFI maps
/// them to clean Kotlin `KHZ`/`MHZ`… variants without underscores.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum FreqUnit {
    Hz,
    Khz,
    Mhz,
    Ghz,
    Thz,
}

/// Time units.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum TimeUnit {
    S,
    Ms,
    Us,
    Ns,
}

/// Length units.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum RangeUnit {
    M,
    Km,
}

/// Velocity units.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum SpeedUnit {
    Mps,
    Kmps,
    Kmph,
}

/// Power units.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum PowerUnit {
    W,
    Kw,
    Mw,
}

fn freq_factor(unit: FreqUnit) -> f64 {
    match unit {
        FreqUnit::Hz => 1.0,
        FreqUnit::Khz => 1e3,
        FreqUnit::Mhz => 1e6,
        FreqUnit::Ghz => 1e9,
        FreqUnit::Thz => 1e12,
    }
}

fn time_factor(unit: TimeUnit) -> f64 {
    match unit {
        TimeUnit::S => 1.0,
        TimeUnit::Ms => 1e-3,
        TimeUnit::Us => 1e-6,
        TimeUnit::Ns => 1e-9,
    }
}

fn range_factor(unit: RangeUnit) -> f64 {
    match unit {
        RangeUnit::M => 1.0,
        RangeUnit::Km => 1e3,
    }
}

fn speed_factor(unit: SpeedUnit) -> f64 {
    match unit {
        SpeedUnit::Mps => 1.0,
        SpeedUnit::Kmps => 1e3,
        SpeedUnit::Kmph => 1e3 / 3600.0,
    }
}

fn power_factor(unit: PowerUnit) -> f64 {
    match unit {
        PowerUnit::W => 1.0,
        PowerUnit::Kw => 1e3,
        PowerUnit::Mw => 1e6,
    }
}

macro_rules! conversion_fns {
    ($to:ident, $from:ident, $unit:ty, $factor:expr) => {
        /// Convert an SI value into the display unit.
        #[uniffi::export]
        pub fn $to(value: f64, unit: $unit) -> f64 {
            value / $factor(unit)
        }

        /// Convert a value in the display unit back into SI.
        #[uniffi::export]
        pub fn $from(value: f64, unit: $unit) -> f64 {
            value * $factor(unit)
        }
    };
}

conversion_fns!(freq_to_unit, freq_from_unit, FreqUnit, freq_factor);
conversion_fns!(time_to_unit, time_from_unit, TimeUnit, time_factor);
conversion_fns!(range_to_unit, range_from_unit, RangeUnit, range_factor);
conversion_fns!(speed_to_unit, speed_from_unit, SpeedUnit, speed_factor);
conversion_fns!(power_to_unit, power_from_unit, PowerUnit, power_factor);

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn freq_round_trip() {
        for u in [FreqUnit::Hz, FreqUnit::Khz, FreqUnit::Mhz, FreqUnit::Ghz, FreqUnit::Thz] {
            let v = 1.234e8;
            assert!((freq_from_unit(freq_to_unit(v, u), u) - v).abs() < 1e-6);
        }
        assert!((freq_to_unit(10e9, FreqUnit::Ghz) - 10.0).abs() < 1e-9);
        assert!((freq_to_unit(10e3, FreqUnit::Khz) - 10.0).abs() < 1e-9);
    }

    #[test]
    fn time_round_trip() {
        assert!((time_to_unit(10e-6, TimeUnit::Us) - 10.0).abs() < 1e-9);
        assert!((time_to_unit(1e-3, TimeUnit::Ms) - 1.0).abs() < 1e-9);
        let v = 3.5e-4;
        for u in [TimeUnit::S, TimeUnit::Ms, TimeUnit::Us, TimeUnit::Ns] {
            assert!((time_from_unit(time_to_unit(v, u), u) - v).abs() < 1e-12);
        }
    }

    #[test]
    fn speed_and_range() {
        assert!((range_to_unit(15e3, RangeUnit::Km) - 15.0).abs() < 1e-9);
        assert!((speed_to_unit(150.0, SpeedUnit::Kmph) - 540.0).abs() < 1e-9);
        assert!((speed_from_unit(0.15, SpeedUnit::Kmps) - 150.0).abs() < 1e-9);
    }

    #[test]
    fn power() {
        assert!((power_to_unit(1e6, PowerUnit::Mw) - 1.0).abs() < 1e-12);
        assert!((power_from_unit(500.0, PowerUnit::Kw) - 5e5).abs() < 1e-6);
    }
}

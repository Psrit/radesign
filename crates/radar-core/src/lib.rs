//! radar-core: radar waveform / detection / antenna calculations shared by
//! the Android (Compose) and iOS (SwiftUI) apps. Exported to both platforms
//! through UniFFI.

mod antenna;
mod physics;
mod radar_equation;
mod units;
mod waveform;

uniffi::setup_scaffolding!();

import { SpeedOfLight } from "@/constants/Physics";

export default class Waveform {
    constructor(
        public modulation: "simple" | "lfm",
        public bandWidth: number,
        public pulseWidth: number,
        public numPulses: number,
        public prf: number,
        public fCarrier: number,
        public fSample: number
    ) {}

    public get rangeRes() {
        switch (this.modulation) {
            case "simple":
                return (SpeedOfLight * this.pulseWidth) / 2;
            case "lfm":
                return SpeedOfLight / 2 / this.bandWidth;
            default:
                throw new Error("Invalid waveform type");
        }
    }

    public get waveLength() {
        return SpeedOfLight / this.fCarrier;
    }

    public get rangeGateSpacing() {
        return (SpeedOfLight * this.pulseWidth) / 2 / this.fSample;
    }

    public get rangeUnambiguous() {
        return SpeedOfLight / 2 / this.prf;
    }

    public get speedRes() {
        return this.speedUnambiguous / this.numPulses;
    }

    public get speedUnambiguous() {
        return (this.prf * this.waveLength) / 2;
    }

    public get dutyRate() {
        return this.pulseWidth * this.prf;
    }

    public get modulationName() {
        switch (this.modulation) {
            case "simple":
                return "Simple";
            case "lfm":
                return "LFM";
            default:
                throw new Error("Invalid waveform type");
        }
    }

    public get pri() {
        return 1 / this.prf;
    }

    public copy() {
        return new Waveform(
            this.modulation,
            this.bandWidth,
            this.pulseWidth,
            this.numPulses,
            this.prf,
            this.fCarrier,
            this.fSample
        );
    }
}

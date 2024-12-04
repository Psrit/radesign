export const SpeedUnitList = ["m/s", "km/s", "km/h"] as const;
export const RangeUnitList = ["m", "km"] as const;
export const TimeUnitList = ["s", "ms", "us", "ns"] as const;
export const FreqUnitList = ["Hz", "kHz", "MHz", "GHz", "THz"] as const;
export type SpeedUnit = (typeof SpeedUnitList)[number];
export type RangeUnit = (typeof RangeUnitList)[number];
export type TimeUnit = (typeof TimeUnitList)[number];
export type FreqUnit = (typeof FreqUnitList)[number];
export type Unit = SpeedUnit | RangeUnit | TimeUnit | FreqUnit;

export function isSpeedUnit(unit: string): unit is SpeedUnit {
    return SpeedUnitList.includes(unit as SpeedUnit);
}

export function isRangeUnit(unit: string): unit is RangeUnit {
    return RangeUnitList.includes(unit as RangeUnit);
}

export function isTimeUnit(unit: string): unit is TimeUnit {
    return TimeUnitList.includes(unit as TimeUnit);
}

export function isFreqUnit(unit: string): unit is FreqUnit {
    return FreqUnitList.includes(unit as FreqUnit);
}

export function speedToUnit(speed: number, unit: SpeedUnit) {
    switch (unit) {
        case "m/s":
            return speed;
        case "km/s":
            return speed / 1000;
        case "km/h":
            return (speed / 1000) * 3600;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function speedFromUnit(value: number, unit: SpeedUnit) {
    switch (unit) {
        case "m/s":
            return value;
        case "km/s":
            return value * 1000;
        case "km/h":
            return (value * 1000) / 3600;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function rangeToUnit(range: number, unit: RangeUnit) {
    switch (unit) {
        case "m":
            return range;
        case "km":
            return range / 1000;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function rangeFromUnit(value: number, unit: RangeUnit) {
    switch (unit) {
        case "m":
            return value;
        case "km":
            return value * 1000;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function timeToUnit(time: number, unit: TimeUnit) {
    switch (unit) {
        case "s":
            return time;
        case "ms":
            return time * 1e3;
        case "us":
            return time * 1e6;
        case "ns":
            return time * 1e9;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function timeFromUnit(value: number, unit: TimeUnit) {
    switch (unit) {
        case "s":
            return value;
        case "ms":
            return value / 1e3;
        case "us":
            return value / 1e6;
        case "ns":
            return value / 1e9;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function freqToUnit(freq: number, unit: FreqUnit) {
    switch (unit) {
        case "Hz":
            return freq;
        case "kHz":
            return freq / 1e3;
        case "MHz":
            return freq / 1e6;
        case "GHz":
            return freq / 1e9;
        case "THz":
            return freq / 1e12;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function freqFromUnit(value: number, unit: FreqUnit) {
    switch (unit) {
        case "Hz":
            return value;
        case "kHz":
            return value * 1e3;
        case "MHz":
            return value * 1e6;
        case "GHz":
            return value * 1e9;
        case "THz":
            return value * 1e12;
        default:
            throw new Error(`Invalid unit: ${unit}`);
    }
}

export function getUnitConverter(unit: Unit) {
    if (isSpeedUnit(unit)) {
        return { toUnit: speedToUnit, fromUnit: speedFromUnit };
    } else if (isRangeUnit(unit)) {
        return { toUnit: rangeToUnit, fromUnit: rangeFromUnit };
    } else if (isTimeUnit(unit)) {
        return { toUnit: timeToUnit, fromUnit: timeFromUnit };
    } else if (isFreqUnit(unit)) {
        return { toUnit: freqToUnit, fromUnit: freqFromUnit };
    } else {
        return { toUnit: undefined, fromUnit: undefined };
    }
}

export type SpeedUnit = "m/s" | "km/s" | "km/h";
export type RangeUnit = "m" | "km";
export const SpeedUnitList: SpeedUnit[] = ["m/s", "km/s", "km/h"];
export const RangeUnitList: RangeUnit[] = ["m", "km"];

export function speedToUnit(speed: number, unit: SpeedUnit) {
    switch (unit) {
        case "m/s":
            return speed;
        case "km/s":
            return speed / 1000;
        case "km/h":
            return (speed / 1000) * 3600;
    }
}

export function rangeToUnit(range: number, unit: RangeUnit) {
    switch (unit) {
        case "m":
            return range;
        case "km":
            return range / 1000;
    }
}

import { ThemedText } from "@/components/ThemedText";
import {
    rangeToUnit,
    RangeUnit,
    RangeUnitList,
    speedToUnit,
    SpeedUnit,
    SpeedUnitList
} from "@/utils/units";
import Waveform from "@/utils/waveform";
import { Picker } from "@react-native-picker/picker";
import { useEffect, useState } from "react";
import { StyleSheet, View } from "react-native";

export default function WaveformPropertiesDisp({
    waveform
}: {
    waveform: Waveform;
}) {
    const [rangeResRepr, setRangeResRepr] = useState<[number, RangeUnit]>([
        waveform.rangeRes,
        "m"
    ]);
    const [rangeGateSpacingRepr, setRangeGateSpacingRepr] = useState<
        [number, RangeUnit]
    >([waveform.rangeGateSpacing, "m"]);
    const [rangeUnambiguousRepr, setRangeUnambiguousRepr] = useState<
        [number, RangeUnit]
    >([waveform.rangeUnambiguous, "m"]);
    const [speedResRepr, setSpeedResRepr] = useState<[number, SpeedUnit]>([
        waveform.speedRes,
        "m/s"
    ]);
    const [speedUnambiguousRepr, setSpeedUnambiguousRepr] = useState<
        [number, SpeedUnit]
    >([waveform.speedUnambiguous, "m/s"]);

    const reprs: Array<
        [
            string,
            string,
            [number, RangeUnit | SpeedUnit | ""],
            (val: [number, any]) => void,
            "range" | "speed" | ""
        ]
    > = [
        [
            "Range resolution",
            "rangeRes",
            rangeResRepr,
            setRangeResRepr,
            "range"
        ],
        [
            "Range gate spacing",
            "rangeGateSpacing",
            rangeGateSpacingRepr,
            setRangeGateSpacingRepr,
            "range"
        ],
        [
            "Unambiguous range",
            "rangeUnambiguous",
            rangeUnambiguousRepr,
            setRangeUnambiguousRepr,
            "range"
        ],
        [
            "Speed resolution",
            "speedRes",
            speedResRepr,
            setSpeedResRepr,
            "speed"
        ],
        [
            "Unambiguous speed",
            "speedUnambiguous",
            speedUnambiguousRepr,
            setSpeedUnambiguousRepr,
            "speed"
        ],
        ["Duty rate", "dutyRate", [waveform.dutyRate, ""], () => {}, ""]
    ];

    useEffect(() => {
        for (let i = 0; i < reprs.length; i++) {
            const [_, propName, state, setState, unitType] = reprs[i];
            const unitConverter: (val: number, unit: any) => number =
                unitType == "range" ? rangeToUnit : speedToUnit;
            (setState as (val: [number, RangeUnit | SpeedUnit | ""]) => void)([
                unitConverter(
                    Reflect.get(waveform, propName as string),
                    state[1] as string
                ),
                state[1] as RangeUnit | SpeedUnit
            ]);
        }
    }, [waveform]);

    return (
        <View style={styles.container}>
            {(
                reprs as Array<
                    [
                        string,
                        string,
                        [number, RangeUnit | SpeedUnit | ""],
                        (val: [number, RangeUnit | SpeedUnit | ""]) => void,
                        "range" | "speed" | ""
                    ]
                >
            ).map(([label, propName, val, updater, unitType], index) => {
                let unitItems: Array<{
                    label: RangeUnit | SpeedUnit;
                    value: RangeUnit | SpeedUnit;
                }> = [];
                let unitConverter: (val: number, unit: any) => number;
                if (unitType == "range") {
                    unitItems = RangeUnitList.map((unit) => ({
                        label: unit,
                        value: unit
                    }));
                    unitConverter = rangeToUnit;
                } else if (unitType == "speed") {
                    unitItems = SpeedUnitList.map((unit) => ({
                        label: unit,
                        value: unit
                    }));
                    unitConverter = speedToUnit;
                }
                return (
                    <View style={styles.row} key={propName}>
                        <View style={styles.label}>
                            <ThemedText type="defaultSemiBold">
                                {label}
                            </ThemedText>
                        </View>
                        <View style={styles.item}>
                            <View style={styles.itemValueView}>
                                <ThemedText style={styles.itemValue}>
                                    {val[0].toFixed(3)}
                                </ThemedText>
                            </View>
                            {unitType != "" && (
                                <View style={styles.itemPickerView}>
                                    <Picker
                                        selectedValue={unitItems[0].label}
                                        onValueChange={(
                                            newUnit: RangeUnit | SpeedUnit
                                        ) => {
                                            updater([
                                                unitConverter(
                                                    Reflect.get(
                                                        waveform,
                                                        propName
                                                    ),
                                                    newUnit
                                                ),
                                                newUnit
                                            ]);
                                        }}
                                    >
                                        {unitItems.map((item) => (
                                            <Picker.Item
                                                label={item.label}
                                                value={item.value}
                                                key={item.label}
                                            />
                                        ))}
                                    </Picker>
                                </View>
                            )}
                        </View>
                    </View>
                );
            })}
        </View>
    );
}

const styles = StyleSheet.create({
    container: {
        flexDirection: "column",
        justifyContent: "space-around"
    },
    row: {
        flexDirection: "row",
        alignItems: "center",
        marginBottom: 10
    },
    label: {
        flex: 1.2
    },
    item: {
        flex: 2,
        flexDirection: "row",
        alignItems: "center"
    },
    itemValueView: {
        flex: 1.2,
        marginRight: 16
    },
    itemValue: {
        textAlign: "right"
    },
    itemPickerView: {
        flex: 1
    }
});

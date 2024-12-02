import { ThemedText } from "@/components/ThemedText";
import { pickerStyles } from "@/styles/pickerStyles";
import {
    rangeToUnit,
    RangeUnit,
    RangeUnitList,
    speedToUnit,
    SpeedUnit,
    SpeedUnitList
} from "@/utils/units";
import Waveform from "@/utils/waveform";
import { useEffect, useState } from "react";
import { StyleSheet, View } from "react-native";
import { ItemType } from "react-native-dropdown-picker";
import MutuallyExcPicker from "../MutuallyExcPicker";

export default function WaveformPropertiesDisp({
    waveform
}: {
    waveform: Waveform;
}) {
    // states for rangeRes
    const [rangeResVal, setRangeResVal] = useState<number>(waveform.rangeRes);
    const [rangeResUnit, setRangeResUnit] = useState<RangeUnit>("m");
    const [rangeResUnitPickerOpen, setRangeResUnitPickerOpen] = useState(false);

    // states for rangeGateSpacing
    const [rangeGateSpacingVal, setRangeGateSpacingVal] = useState<number>(
        waveform.rangeGateSpacing
    );
    const [rangeGateSpacingUnit, setRangeGateSpacingUnit] =
        useState<RangeUnit>("m");
    const [rangeGateSpacingUnitPickerOpen, setRangeGateSpacingUnitPickerOpen] =
        useState(false);

    // states for rangeUnambiguous
    const [rangeUnambiguousVal, setRangeUnambiguousVal] = useState<number>(
        waveform.rangeUnambiguous
    );
    const [rangeUnambiguousUnit, setRangeUnambiguousUnit] =
        useState<RangeUnit>("m");
    const [rangeUnambiguousUnitPickerOpen, setRangeUnambiguousUnitPickerOpen] =
        useState(false);

    // states for speedRes
    const [speedResVal, setSpeedResVal] = useState<number>(waveform.speedRes);
    const [speedResUnit, setSpeedResUnit] = useState<SpeedUnit>("m/s");
    const [speedResUnitPickerOpen, setSpeedResUnitPickerOpen] = useState(false);

    // states for speedUnambiguous
    const [speedUnambiguousVal, setSpeedUnambiguousVal] = useState<number>(
        waveform.speedUnambiguous
    );
    const [speedUnambiguousUnit, setSpeedUnambiguousUnit] =
        useState<SpeedUnit>("m/s");
    const [speedUnambiguousUnitPickerOpen, setSpeedUnambiguousUnitPickerOpen] =
        useState(false);

    const reprs: Array<
        [
            string,
            string,
            number,
            (val: number) => void,
            RangeUnit | SpeedUnit | "",
            (val: RangeUnit & SpeedUnit & "") => void,
            boolean,
            (val: boolean) => void,
            "range" | "speed" | ""
        ]
    > = [
        [
            "Range resolution",
            "rangeRes",
            rangeResVal,
            setRangeResVal,
            rangeResUnit,
            setRangeResUnit,
            rangeResUnitPickerOpen,
            setRangeResUnitPickerOpen,
            "range"
        ],
        [
            "Range gate spacing",
            "rangeGateSpacing",
            rangeGateSpacingVal,
            setRangeGateSpacingVal,
            rangeGateSpacingUnit,
            setRangeGateSpacingUnit,
            rangeGateSpacingUnitPickerOpen,
            setRangeGateSpacingUnitPickerOpen,
            "range"
        ],
        [
            "Unambiguous range",
            "rangeUnambiguous",
            rangeUnambiguousVal,
            setRangeUnambiguousVal,
            rangeUnambiguousUnit,
            setRangeUnambiguousUnit,
            rangeUnambiguousUnitPickerOpen,
            setRangeUnambiguousUnitPickerOpen,
            "range"
        ],
        [
            "Speed resolution",
            "speedRes",
            speedResVal,
            setSpeedResVal,
            speedResUnit,
            setSpeedResUnit,
            speedResUnitPickerOpen,
            setSpeedResUnitPickerOpen,
            "speed"
        ],
        [
            "Unambiguous speed",
            "speedUnambiguous",
            speedUnambiguousVal,
            setSpeedUnambiguousVal,
            speedUnambiguousUnit,
            setSpeedUnambiguousUnit,
            speedUnambiguousUnitPickerOpen,
            setSpeedUnambiguousUnitPickerOpen,
            "speed"
        ]
    ];

    // states for mutually exclusive picker group
    const [openId, setOpenId] = useState<string | null>(null);

    // Once waveform changes, update all value states
    useEffect(() => {
        for (let i = 0; i < reprs.length; i++) {
            const [
                propDesc,
                propName,
                valState,
                setValState,
                unitState,
                setUnitState,
                openState,
                setOpenState,
                unitType
            ] = reprs[i];
            const unitConverter: (val: number, unit: any) => number =
                unitType == "range" ? rangeToUnit : speedToUnit;
            setValState(
                unitConverter(
                    Reflect.get(waveform, propName as string),
                    unitState as string
                )
            );
        }
    }, [waveform]);

    return (
        <View style={styles.container}>
            {reprs.map(
                (
                    [
                        propDesc,
                        propName,
                        valState,
                        setValState,
                        unitState,
                        setUnitState,
                        openState,
                        setOpenState,
                        unitType
                    ],
                    index
                ) => {
                    let unitItems:
                        | Array<{
                              label: RangeUnit;
                              value: RangeUnit;
                          }>
                        | Array<{
                              label: SpeedUnit;
                              value: SpeedUnit;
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
                        <View
                            style={[
                                styles.row,
                                { zIndex: 1000 * (reprs.length - index) }
                            ]}
                            key={propName}
                        >
                            <View style={styles.label}>
                                <ThemedText type="defaultSemiBold">
                                    {propDesc}
                                </ThemedText>
                            </View>
                            <View style={styles.item}>
                                <View style={styles.itemValueView}>
                                    <ThemedText style={styles.itemValue}>
                                        {valState.toFixed(3)}
                                    </ThemedText>
                                </View>
                                {unitType != "" && (
                                    <View style={styles.itemPickerView}>
                                        <MutuallyExcPicker
                                            id={`waveform.disp.${propName}Picker`}
                                            openId={openId}
                                            setOpenId={setOpenId}
                                            value={unitState as any}
                                            setValue={setUnitState as any}
                                            open={openState}
                                            setOpen={setOpenState as any}
                                            items={unitItems as any}
                                            onSelectItem={
                                                ((item: ItemType<string>) => {
                                                    setValState(
                                                        unitConverter(
                                                            Reflect.get(
                                                                waveform,
                                                                propName as string
                                                            ),
                                                            item.value
                                                        )
                                                    );
                                                }) as any
                                            }
                                            {...pickerStyles}
                                            dropDownDirection="BOTTOM" // TODO: fix the zIndex of dropdown of the bottom picker when this prop is "AUTO".
                                            listMode="SCROLLVIEW"
                                        />
                                    </View>
                                )}
                            </View>
                        </View>
                    );
                }
            )}
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Duty rate</ThemedText>
                </View>
                <View style={styles.item}>
                    <View style={styles.itemValueView}>
                        <ThemedText style={styles.itemValue}>
                            {(waveform.dutyRate * 100).toFixed(2)}%
                        </ThemedText>
                    </View>
                </View>
            </View>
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

import { ThemedText } from "@/components/ThemedText";
import { pickerStyles } from "@/styles/pickerStyles";
import {
    freqToUnit,
    FreqUnitList,
    getUnitConverter,
    isFreqUnit,
    isRangeUnit,
    isSpeedUnit,
    isTimeUnit,
    rangeToUnit,
    RangeUnit,
    RangeUnitList,
    speedToUnit,
    SpeedUnit,
    SpeedUnitList,
    timeToUnit,
    TimeUnit,
    TimeUnitList,
    Unit
} from "@/utils/units";
import Waveform from "@/utils/waveform";
import { Dispatch, useEffect, useState } from "react";
import { StyleSheet, View, ViewStyle } from "react-native";
import { ItemType } from "react-native-dropdown-picker";
import MutuallyExcPicker from "../MutuallyExcPicker";

export default function WaveformPropertiesDisp({
    waveform,
    containerStyle
}: {
    waveform: Waveform;
    containerStyle?: ViewStyle;
}) {
    // states for waveLength
    const [waveLengthVal, setWaveLengthVal] = useState<number>(
        waveform.waveLength
    );
    const [waveLengthUnit, setWaveLengthUnit] = useState<RangeUnit>("m");

    // states for PRI
    const [priVal, setPriVal] = useState<number>(waveform.pri);
    const [priUnit, setPriUnit] = useState<TimeUnit>("us");

    // states for rangeRes
    const [rangeResVal, setRangeResVal] = useState<number>(waveform.rangeRes);
    const [rangeResUnit, setRangeResUnit] = useState<RangeUnit>("m");

    // states for rangeGateSpacing
    const [rangeGateSpacingVal, setRangeGateSpacingVal] = useState<number>(
        waveform.rangeGateSpacing
    );
    const [rangeGateSpacingUnit, setRangeGateSpacingUnit] =
        useState<RangeUnit>("m");

    // states for rangeUnambiguous
    const [rangeUnambiguousVal, setRangeUnambiguousVal] = useState<number>(
        waveform.rangeUnambiguous
    );
    const [rangeUnambiguousUnit, setRangeUnambiguousUnit] =
        useState<RangeUnit>("m");

    // states for speedRes
    const [speedResVal, setSpeedResVal] = useState<number>(waveform.speedRes);
    const [speedResUnit, setSpeedResUnit] = useState<SpeedUnit>("m/s");

    // states for speedUnambiguous
    const [speedUnambiguousVal, setSpeedUnambiguousVal] = useState<number>(
        waveform.speedUnambiguous
    );
    const [speedUnambiguousUnit, setSpeedUnambiguousUnit] =
        useState<SpeedUnit>("m/s");

    type QuantityRepr<TUnit> = [
        string,
        string,
        number,
        (val: number) => void,
        TUnit,
        (val: TUnit) => void
    ];

    const reprs: Array<QuantityRepr<Unit>> = [
        [
            "Wavelength",
            "waveLength",
            waveLengthVal,
            setWaveLengthVal,
            waveLengthUnit,
            setWaveLengthUnit as any
        ],
        ["PRI", "pri", priVal, setPriVal, priUnit, setPriUnit as any],
        [
            "Range resolution",
            "rangeRes",
            rangeResVal,
            setRangeResVal,
            rangeResUnit,
            setRangeResUnit as any
        ],
        [
            "Range gate spacing",
            "rangeGateSpacing",
            rangeGateSpacingVal,
            setRangeGateSpacingVal,
            rangeGateSpacingUnit,
            setRangeGateSpacingUnit as any
        ],
        [
            "Unambiguous range",
            "rangeUnambiguous",
            rangeUnambiguousVal,
            setRangeUnambiguousVal,
            rangeUnambiguousUnit,
            setRangeUnambiguousUnit as any
        ],
        [
            "Speed resolution",
            "speedRes",
            speedResVal,
            setSpeedResVal,
            speedResUnit,
            setSpeedResUnit as any
        ],
        [
            "Unambiguous speed",
            "speedUnambiguous",
            speedUnambiguousVal,
            setSpeedUnambiguousVal,
            speedUnambiguousUnit,
            setSpeedUnambiguousUnit as any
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
                setUnitState
            ] = reprs[i];
            const unitConverter:
                | ((val: number, unit: any) => number)
                | undefined = getUnitConverter(unitState).toUnit;
            const siValue = Reflect.get(waveform, propName);
            setValState(
                unitConverter ? unitConverter(siValue, unitState) : siValue
            );
        }
    }, [waveform]);

    return (
        <View style={[styles.container, containerStyle]}>
            {reprs.map(
                (
                    [
                        propDesc,
                        propName,
                        valState,
                        setValState,
                        unitState,
                        setUnitState
                    ],
                    index
                ) => {
                    let unitItems: Array<ItemType<Unit>> = [];
                    let unitConverter:
                        | ((val: number, unit: any) => number)
                        | undefined = undefined;
                    if (isRangeUnit(unitState)) {
                        unitItems = RangeUnitList.map((unit) => ({
                            label: unit,
                            value: unit
                        }));
                        unitConverter = rangeToUnit;
                    } else if (isSpeedUnit(unitState)) {
                        unitItems = SpeedUnitList.map((unit) => ({
                            label: unit,
                            value: unit
                        }));
                        unitConverter = speedToUnit;
                    } else if (isTimeUnit(unitState)) {
                        unitItems = TimeUnitList.map((unit) => ({
                            label: unit,
                            value: unit
                        }));
                        unitConverter = timeToUnit;
                    } else if (isFreqUnit(unitState)) {
                        unitItems = FreqUnitList.map((unit) => ({
                            label: unit,
                            value: unit
                        }));
                        unitConverter = freqToUnit;
                    }

                    const pickerId = `waveform.disp.${propName}Picker`;
                    return (
                        <View
                            style={[
                                styles.row,
                                {
                                    zIndex:
                                        openId === pickerId
                                            ? 9999
                                            : 100 * (reprs.length - index)
                                }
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
                                {unitConverter && (
                                    <View style={styles.itemPickerView}>
                                        <MutuallyExcPicker
                                            id={pickerId}
                                            openId={openId}
                                            setOpenId={setOpenId}
                                            value={unitState}
                                            setValue={
                                                setUnitState as any as Dispatch<
                                                    (val: Unit) => Unit
                                                >
                                            }
                                            items={unitItems}
                                            onSelectItem={(
                                                item: ItemType<Unit>
                                            ) => {
                                                setValState(
                                                    unitConverter(
                                                        Reflect.get(
                                                            waveform,
                                                            propName
                                                        ),
                                                        item.value
                                                    )
                                                );
                                            }}
                                            {...pickerStyles}
                                            dropDownDirection="AUTO"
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
        marginBottom: 8,
        minHeight: 39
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

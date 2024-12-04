import { ThemedText } from "@/components/ThemedText";
import { pickerStyles } from "@/styles/pickerStyles";
import {
    freqFromUnit,
    freqToUnit,
    FreqUnit,
    FreqUnitList,
    timeFromUnit,
    timeToUnit,
    TimeUnit,
    TimeUnitList
} from "@/utils/units";
import Waveform from "@/utils/waveform";
import { useState } from "react";
import { StyleSheet, View, ViewStyle } from "react-native";
import { ItemType } from "react-native-dropdown-picker";
import MutuallyExcPicker from "../MutuallyExcPicker";
import { ValidateTextInput } from "../ValidateTextInput";

export default function WaveformParamEditor({
    waveform,
    updateWaveform,
    containerStyle
}: {
    waveform: Waveform;
    updateWaveform: (waveform: (prev: Waveform) => Waveform) => void;
    containerStyle?: ViewStyle;
}) {
    // states for modulation
    const [modulationStr, setModulationStr] = useState(waveform.modulation);
    const modulationPickerId = "waveform.editor.modulationPicker";

    // states for carrier frequency
    const [carrierFreqUnit, setCarrierFreqUnit] = useState<FreqUnit>("MHz");
    const [carrierFreq, setCarrierFreq] = useState(
        freqToUnit(waveform.fCarrier, carrierFreqUnit)
    );
    const carrierFreqUnitPickerId = "waveform.editor.carrierFreqUnitPicker";

    // states for pulseWidth
    const [pulseWidthUnit, setPulseWidthUnit] = useState<TimeUnit>("us");
    const [pulseWidth, setPulseWidth] = useState(
        timeToUnit(waveform.pulseWidth, pulseWidthUnit)
    );
    const pulseWidthUnitPickerId = "waveform.editor.pulseWidthUnitPicker";

    // states for bandWidth
    const [bandWidthUnit, setBandWidthUnit] = useState<FreqUnit>("MHz");
    const [bandWidth, setBandWidth] = useState(
        freqToUnit(waveform.bandWidth, bandWidthUnit)
    );
    const bandWidthUnitPickerId = "waveform.editor.bandWidthUnitPicker";

    // states for prf
    const [prfUnit, setPrfUnit] = useState<FreqUnit>("MHz");
    const [prf, setPrf] = useState(freqToUnit(waveform.prf, prfUnit));
    const prfUnitPickerId = "waveform.editor.prfUnitPicker";

    // states for numPulses
    const [numPulses, setNumPulses] = useState(waveform.numPulses);

    // states for sampling frequency
    const [fSampleUnit, setFSampleUnit] = useState<FreqUnit>("MHz");
    const [fSample, setFSample] = useState(
        freqToUnit(waveform.fSample, fSampleUnit)
    );
    const fSampleUnitPickerId = "waveform.editor.fSampleUnitPicker";

    // states for mutually exclusive picker group
    const [openId, setOpenId] = useState<string | null>(null);

    return (
        <View style={[styles.container, containerStyle]}>
            <View
                style={[
                    styles.row,
                    { zIndex: openId === modulationPickerId ? 9999 : 5000 }
                ]}
            >
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Modulation</ThemedText>
                </View>
                <View style={styles.edit}>
                    <MutuallyExcPicker
                        id={modulationPickerId}
                        openId={openId}
                        setOpenId={setOpenId}
                        value={modulationStr}
                        items={[
                            { label: "Simple", value: "simple" },
                            { label: "LFM", value: "lfm" }
                        ]}
                        setValue={setModulationStr}
                        listMode="SCROLLVIEW"
                        onSelectItem={(item: ItemType<"simple" | "lfm">) => {
                            if (
                                item.value &&
                                item.value !== waveform.modulation
                            ) {
                                updateWaveform((prev: Waveform) => {
                                    const updated = prev.copy();
                                    updated.modulation = item.value as any;
                                    return updated;
                                });
                            }
                        }}
                        {...pickerStyles}
                    />
                </View>
            </View>
            <View
                style={[
                    styles.row,
                    { zIndex: openId === carrierFreqUnitPickerId ? 9999 : 4000 }
                ]}
            >
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">
                        Carrier frequency
                    </ThemedText>
                </View>
                <View style={styles.edit}>
                    <View style={styles.inputView}>
                        <ValidateTextInput
                            style={styles.input}
                            parsedValue={carrierFreq}
                            setParsedValue={setCarrierFreq}
                            valueToString={(val: number) => val.toString()}
                            textValidator={(text: string) => {
                                let newCarrierFreq = parseFloat(text);
                                if (Number.isNaN(newCarrierFreq)) {
                                    console.log(
                                        `Invalid input carrier frequency: ${text}. ` +
                                            "Reset to original value."
                                    );
                                    return undefined;
                                }

                                if (newCarrierFreq <= 0) {
                                    console.log(
                                        "Carrier frequency must be greater than 0. Reset to original value."
                                    );
                                    return undefined;
                                }

                                return newCarrierFreq;
                            }}
                            onValidatedValueSet={(newCarrierFreq) => {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.fCarrier = freqFromUnit(
                                        newCarrierFreq,
                                        carrierFreqUnit
                                    );
                                    return updated;
                                });
                            }}
                        />
                    </View>
                    <View style={styles.pickerView}>
                        <MutuallyExcPicker
                            id={carrierFreqUnitPickerId}
                            openId={openId}
                            setOpenId={setOpenId}
                            value={carrierFreqUnit}
                            setValue={setCarrierFreqUnit}
                            items={FreqUnitList.map((unit) => ({
                                label: unit,
                                value: unit
                            }))}
                            onSelectItem={(item: ItemType<FreqUnit>) => {
                                setCarrierFreq(
                                    freqToUnit(waveform.fCarrier, item.value!)
                                );
                            }}
                            listMode="SCROLLVIEW"
                            {...pickerStyles}
                        />
                    </View>
                </View>
            </View>
            <View
                style={[
                    styles.row,
                    { zIndex: openId === pulseWidthUnitPickerId ? 9999 : 3000 }
                ]}
            >
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Pulse width</ThemedText>
                </View>
                <View style={styles.edit}>
                    <View style={styles.inputView}>
                        <ValidateTextInput
                            style={styles.input}
                            parsedValue={pulseWidth}
                            setParsedValue={setPulseWidth}
                            valueToString={(val: number) => val.toString()}
                            textValidator={(text: string) => {
                                let newPulseWidth = parseFloat(text);
                                if (Number.isNaN(newPulseWidth)) {
                                    console.log(
                                        `Invalid input pulse width: ${text}. ` +
                                            "Reset to original value."
                                    );
                                    return undefined;
                                }

                                if (newPulseWidth <= 0) {
                                    console.log(
                                        "Pulse width must be greater than 0. Reset to original value."
                                    );
                                    return undefined;
                                }

                                const priVal = timeToUnit(
                                    waveform.pri,
                                    pulseWidthUnit
                                );
                                if (newPulseWidth > priVal) {
                                    console.log(
                                        `Pulse width can not exceed PRI (${priVal} ${pulseWidthUnit}). ` +
                                            "Set to PRI."
                                    );
                                    newPulseWidth = priVal;
                                }

                                return newPulseWidth;
                            }}
                            onValidatedValueSet={(newPulseWidth) => {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.pulseWidth = timeFromUnit(
                                        newPulseWidth,
                                        pulseWidthUnit
                                    );
                                    return updated;
                                });
                            }}
                        />
                    </View>
                    <View style={styles.pickerView}>
                        <MutuallyExcPicker
                            id={pulseWidthUnitPickerId}
                            openId={openId}
                            setOpenId={setOpenId}
                            value={pulseWidthUnit}
                            setValue={setPulseWidthUnit}
                            items={TimeUnitList.map((unit) => ({
                                label: unit,
                                value: unit
                            }))}
                            onSelectItem={(item: ItemType<TimeUnit>) => {
                                setPulseWidth(
                                    timeToUnit(waveform.pulseWidth, item.value!)
                                );
                            }}
                            listMode="SCROLLVIEW"
                            {...pickerStyles}
                        />
                    </View>
                </View>
            </View>
            <View
                style={[
                    styles.row,
                    { zIndex: openId === bandWidthUnitPickerId ? 9999 : 3000 }
                ]}
            >
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Band width</ThemedText>
                </View>
                <View style={styles.edit}>
                    <View style={styles.inputView}>
                        <ValidateTextInput
                            style={styles.input}
                            parsedValue={bandWidth}
                            setParsedValue={setBandWidth}
                            editable={waveform.modulation != "simple"}
                            valueToString={(val: number) => val.toString()}
                            textValidator={(text: string) => {
                                let newBandWidth = parseFloat(text);
                                if (
                                    Number.isNaN(newBandWidth) ||
                                    newBandWidth <= 0
                                ) {
                                    console.log(
                                        `Invalid input band width: ${text}. ` +
                                            "Reset to original value."
                                    );
                                    return undefined;
                                }

                                return newBandWidth;
                            }}
                            onValidatedValueSet={(newBandWidth) => {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.bandWidth = freqFromUnit(
                                        newBandWidth,
                                        bandWidthUnit
                                    );
                                    return updated;
                                });
                            }}
                        />
                    </View>
                    <View style={styles.pickerView}>
                        <MutuallyExcPicker
                            id={bandWidthUnitPickerId}
                            openId={openId}
                            setOpenId={setOpenId}
                            value={bandWidthUnit}
                            setValue={setBandWidthUnit}
                            items={FreqUnitList.map((unit) => ({
                                label: unit,
                                value: unit
                            }))}
                            onSelectItem={(item: ItemType<FreqUnit>) => {
                                setBandWidth(
                                    freqToUnit(waveform.bandWidth, item.value!)
                                );
                            }}
                            listMode="SCROLLVIEW"
                            {...pickerStyles}
                        />
                    </View>
                </View>
            </View>
            <View
                style={[
                    styles.row,
                    { zIndex: openId === prfUnitPickerId ? 9999 : 2000 }
                ]}
            >
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">PRF</ThemedText>
                </View>
                <View style={styles.edit}>
                    <View style={styles.inputView}>
                        <ValidateTextInput
                            style={styles.input}
                            parsedValue={prf}
                            setParsedValue={setPrf}
                            valueToString={(val: number) => val.toString()}
                            textValidator={(text: string) => {
                                let newPrf = parseFloat(text);
                                if (Number.isNaN(newPrf) || newPrf <= 0) {
                                    console.log(
                                        `Invalid input PRF: ${text}. ` +
                                            "Reset to original value."
                                    );
                                    return undefined;
                                }

                                const maxPrfVal = freqToUnit(
                                    1 / waveform.pulseWidth,
                                    prfUnit
                                );
                                if (maxPrfVal < newPrf) {
                                    console.log(
                                        `PRF is too big, which can not exceed 1 / pulse-width ` +
                                            `(${maxPrfVal} ${prfUnit}). ` +
                                            "Set to 1 / pulse-width."
                                    );
                                    newPrf = maxPrfVal;
                                }

                                return newPrf;
                            }}
                            onValidatedValueSet={(newPrf) => {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.prf = freqFromUnit(newPrf, prfUnit);
                                    return updated;
                                });
                            }}
                        />
                    </View>
                    <View style={styles.pickerView}>
                        <MutuallyExcPicker
                            id={prfUnitPickerId}
                            openId={openId}
                            setOpenId={setOpenId}
                            value={prfUnit}
                            setValue={setPrfUnit}
                            items={FreqUnitList.map((unit) => ({
                                label: unit,
                                value: unit
                            }))}
                            onSelectItem={(item: ItemType<FreqUnit>) => {
                                setPrf(freqToUnit(waveform.prf, item.value!));
                            }}
                            listMode="SCROLLVIEW"
                            {...pickerStyles}
                        />
                    </View>
                </View>
            </View>
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">
                        Number of pulses
                    </ThemedText>
                </View>
                <View style={styles.edit}>
                    <ValidateTextInput
                        style={styles.input}
                        parsedValue={numPulses}
                        setParsedValue={setNumPulses}
                        valueToString={(val: number) => val.toString()}
                        textValidator={(text: string) => {
                            let newNumPulses = parseFloat(text);
                            if (Number.isNaN(newNumPulses)) {
                                console.log(
                                    `Invalid input number of pulses: ${text}. ` +
                                        "Reset to original value."
                                );
                                return undefined;
                            }

                            if (!Number.isInteger(newNumPulses)) {
                                console.log(
                                    `Number of pulses must be an integer. ` +
                                        "Round to nearest integer."
                                );
                                newNumPulses = Math.round(newNumPulses);
                            }

                            if (newNumPulses <= 0) {
                                console.log(
                                    "Pulse width must be greater than 0. Reset to original value."
                                );
                                return undefined;
                            }

                            return newNumPulses;
                        }}
                        onValidatedValueSet={(newNumPulses) => {
                            updateWaveform((prev) => {
                                const updated = prev.copy();
                                updated.numPulses = newNumPulses;
                                return updated;
                            });
                        }}
                    />
                </View>
            </View>
            <View
                style={[
                    styles.row,
                    { zIndex: openId === fSampleUnitPickerId ? 9999 : 1000 }
                ]}
            >
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">
                        Sampling rate
                    </ThemedText>
                </View>
                <View style={styles.edit}>
                    <View style={styles.inputView}>
                        <ValidateTextInput
                            style={styles.input}
                            parsedValue={fSample}
                            setParsedValue={setFSample}
                            valueToString={(val: number) => val.toString()}
                            textValidator={(text: string) => {
                                let newFSample = parseFloat(text);
                                if (Number.isNaN(newFSample)) {
                                    console.log(
                                        `Invalid input sampling rate: ${text}. ` +
                                            "Reset to original value."
                                    );
                                    return undefined;
                                }

                                if (newFSample <= 0) {
                                    console.log(
                                        "Sampling rate must be greater than 0. Reset to original value."
                                    );
                                    return undefined;
                                }

                                return newFSample;
                            }}
                            onValidatedValueSet={(newFSample) => {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.fSample = freqFromUnit(
                                        newFSample,
                                        fSampleUnit
                                    );
                                    return updated;
                                });
                            }}
                        />
                    </View>
                    <View style={styles.pickerView}>
                        <MutuallyExcPicker
                            id={fSampleUnitPickerId}
                            openId={openId}
                            setOpenId={setOpenId}
                            value={fSampleUnit}
                            setValue={setFSampleUnit}
                            items={FreqUnitList.map((unit) => ({
                                label: unit,
                                value: unit
                            }))}
                            onSelectItem={(item: ItemType<FreqUnit>) => {
                                setFSample(
                                    freqToUnit(waveform.fSample, item.value!)
                                );
                            }}
                            listMode="SCROLLVIEW"
                            {...pickerStyles}
                        />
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
        flex: 1,
        marginRight: 16
    },
    edit: {
        flex: 2,
        flexDirection: "row",
        alignContent: "center"
    },
    inputView: {
        flex: 2,
        flexDirection: "row",
        alignContent: "center",
        marginRight: 16
    },
    input: {
        borderWidth: 1,
        borderColor: "#ccc",
        borderRadius: 4,
        fontFamily: "interRegular",
        width: "100%"
    },
    pickerView: {
        flex: 1.8,
        alignContent: "center"
    }
});

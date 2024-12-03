import { ThemedText } from "@/components/ThemedText";
import { pickerStyles } from "@/styles/pickerStyles";
import Waveform from "@/utils/waveform";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { ItemType } from "react-native-dropdown-picker";
import MutuallyExcPicker from "../MutuallyExcPicker";
import { ValidateTextInput } from "../ValidateTextInput";

export default function WaveformParamEditor({
    waveform,
    updateWaveform
}: {
    waveform: Waveform;
    updateWaveform: (waveform: (prev: Waveform) => Waveform) => void;
}) {
    // states for modulation
    const [modulationStr, setModulationStr] = useState(waveform.modulation);

    // states for carrier frequency
    const [carrierFreq, setCarrierFreq] = useState(waveform.fCarrier);

    // states for pulseWidth
    const [pulseWidth, setPulseWidth] = useState(waveform.pulseWidth);

    // states for bandWidth
    const [bandWidth, setBandWidth] = useState(waveform.bandWidth);

    // states for prf
    const [prf, setPrf] = useState(waveform.prf);

    // states for numPulses
    const [numPulses, setNumPulses] = useState(waveform.numPulses);

    // states for sampling frequency
    const [fSample, setFSample] = useState(waveform.fSample);

    // states for mutually exclusive picker group
    const [openId, setOpenId] = useState<string | null>(null);

    return (
        <View style={styles.container}>
            <View style={[styles.row, { zIndex: 20 }]}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Modulation</ThemedText>
                </View>
                <View style={styles.edit}>
                    <MutuallyExcPicker
                        id="waveform.editor.modulationPicker"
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
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">
                        Carrier frequency
                    </ThemedText>
                </View>
                <View style={styles.edit}>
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
                                updated.fCarrier = newCarrierFreq;
                                return updated;
                            });
                        }}
                    />
                </View>
            </View>
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Pulse width</ThemedText>
                </View>
                <View style={styles.edit}>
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

                            if (newPulseWidth > waveform.pri) {
                                console.log(
                                    `Pulse width can not exceed PRI (${waveform.pri}). ` +
                                        "Set to PRI."
                                );
                                newPulseWidth = waveform.pri;
                            }

                            return newPulseWidth;
                        }}
                        onValidatedValueSet={(newPulseWidth) => {
                            updateWaveform((prev) => {
                                const updated = prev.copy();
                                updated.pulseWidth = newPulseWidth;
                                return updated;
                            });
                        }}
                    />
                </View>
            </View>
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Band width</ThemedText>
                </View>
                <View style={styles.edit}>
                    <ValidateTextInput
                        style={styles.input}
                        parsedValue={waveform.bandWidth}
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
                        placeholder={`${waveform.bandWidth}`}
                        onValidatedValueSet={(newBandWidth) => {
                            updateWaveform((prev) => {
                                const updated = prev.copy();
                                updated.bandWidth = newBandWidth;
                                return updated;
                            });
                        }}
                    />
                </View>
            </View>
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">PRF</ThemedText>
                </View>
                <View style={styles.edit}>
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

                            if (1 / newPrf < waveform.pulseWidth) {
                                console.log(
                                    `PRF is too big, which can not exceed 1 / pulse-width ` +
                                        `(${1 / waveform.pulseWidth} Hz). ` +
                                        "Set to 1 / pulse-width."
                                );
                                newPrf = 1 / waveform.pulseWidth;
                            }

                            return newPrf;
                        }}
                        onValidatedValueSet={(newPrf) => {
                            updateWaveform((prev) => {
                                const updated = prev.copy();
                                updated.prf = newPrf;
                                return updated;
                            });
                        }}
                    />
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
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">
                        Sampling rate
                    </ThemedText>
                </View>
                <View style={styles.edit}>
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
                                updated.fSample = newFSample;
                                return updated;
                            });
                        }}
                    />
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
        flex: 1.5,
        alignContent: "center"
    },
    input: {
        borderWidth: 1,
        borderColor: "#ccc",
        borderRadius: 4,
        fontFamily: "interRegular"
    }
});

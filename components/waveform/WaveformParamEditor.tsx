import { ThemedText } from "@/components/ThemedText";
import { pickerStyles } from "@/styles/pickerStyles";
import Waveform from "@/utils/waveform";
import { useState } from "react";
import { StyleSheet, TextInput, View } from "react-native";
import MutuallyExcPicker from "../MutuallyExcPicker";

export default function WaveformParamEditor({
    waveform,
    updateWaveform
}: {
    waveform: Waveform;
    updateWaveform: (waveform: (prev: Waveform) => Waveform) => void;
}) {
    // states for modulation
    const [modulationStr, setModulationStr] = useState(waveform.modulation);
    const [modulationPickerOpen, setModulationPickerOpen] = useState(false);

    // states for pulseWidth
    const [pulseWidthStr, setPulseWidthStr] = useState(
        waveform.pulseWidth.toString()
    );

    // states for bandWidth
    const [bandWidthStr, setBandWidthStr] = useState(
        waveform.bandWidth.toString()
    );

    // states for prf
    const [prfStr, setPrfStr] = useState(waveform.prf.toString());

    // states for numPulses
    const [numPulsesStr, setNumPulsesStr] = useState(
        waveform.numPulses.toString()
    );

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
                        open={modulationPickerOpen}
                        items={[
                            { label: "Simple", value: "simple" },
                            { label: "LFM", value: "lfm" }
                        ]}
                        setOpen={setModulationPickerOpen}
                        setValue={setModulationStr}
                        listMode="SCROLLVIEW"
                        onSelectItem={(item) => {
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
                    <ThemedText type="defaultSemiBold">Pulse width</ThemedText>
                </View>
                <View style={styles.edit}>
                    <TextInput
                        style={styles.input}
                        placeholder={`${waveform.pulseWidth}`}
                        value={pulseWidthStr}
                        onChangeText={(text) => setPulseWidthStr(text)}
                        onEndEditing={(e) => {
                            let newPulseWidth = parseFloat(e.nativeEvent.text);
                            if (Number.isNaN(newPulseWidth)) {
                                console.log(
                                    `Invalid input pulse width: ${e.nativeEvent.text}. ` +
                                        "Reset to original value."
                                );
                                newPulseWidth = waveform.pulseWidth;
                            }

                            if (newPulseWidth <= 0) {
                                console.log(
                                    "Pulse width must be greater than 0. Reset to original value."
                                );
                                newPulseWidth = waveform.pulseWidth;
                            }

                            if (newPulseWidth > waveform.pri) {
                                console.log(
                                    `Pulse width can not exceed PRI (${waveform.pri}). ` +
                                        "Set to PRI."
                                );
                                newPulseWidth = waveform.pri;
                            }

                            setPulseWidthStr(newPulseWidth.toString());
                            if (newPulseWidth != waveform.pulseWidth) {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.pulseWidth = newPulseWidth;
                                    return updated;
                                });
                            }
                        }}
                    />
                </View>
            </View>
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">Band width</ThemedText>
                </View>
                <View style={styles.edit}>
                    <TextInput
                        style={styles.input}
                        placeholder={`${waveform.bandWidth}`}
                        value={
                            waveform.modulation != "simple" ? bandWidthStr : "0"
                        }
                        editable={waveform.modulation != "simple"}
                        onChangeText={(text) => setBandWidthStr(text)}
                        onEndEditing={(e) => {
                            const text = e.nativeEvent.text;
                            let newBandWidth = parseFloat(text);
                            if (
                                Number.isNaN(newBandWidth) ||
                                newBandWidth <= 0
                            ) {
                                console.log(
                                    `Invalid input band width: ${text}. ` +
                                        "Reset to original value."
                                );
                                newBandWidth = waveform.bandWidth;
                            }

                            setBandWidthStr(newBandWidth.toString());
                            if (newBandWidth != waveform.bandWidth) {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.bandWidth = newBandWidth;
                                    return updated;
                                });
                            }
                        }}
                    />
                </View>
            </View>
            <View style={styles.row}>
                <View style={styles.label}>
                    <ThemedText type="defaultSemiBold">PRF</ThemedText>
                </View>
                <View style={styles.edit}>
                    <TextInput
                        style={styles.input}
                        placeholder={`${waveform.prf}`}
                        value={prfStr}
                        onChangeText={(text) => setPrfStr(text)}
                        onEndEditing={(e) => {
                            let newPrf = parseFloat(e.nativeEvent.text);
                            if (Number.isNaN(newPrf) || newPrf <= 0) {
                                console.log(
                                    "Invalid input PRF. Reset to original value."
                                );
                                newPrf = waveform.prf;
                            }

                            if (1 / newPrf < waveform.pulseWidth) {
                                console.log(
                                    `PRF is too big, which can not exceed 1 / pulse-width ` +
                                        `(${1 / waveform.pulseWidth} Hz). ` +
                                        "Set to 1 / pulse-width."
                                );
                                newPrf = 1 / waveform.pulseWidth;
                            }

                            setPrfStr(newPrf.toString());
                            if (newPrf != waveform.prf) {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.prf = newPrf;
                                    return updated;
                                });
                            }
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
                    <TextInput
                        style={styles.input}
                        placeholder={`${waveform.numPulses}`}
                        value={numPulsesStr}
                        onChangeText={(text) => setNumPulsesStr(text)}
                        onEndEditing={(e) => {
                            const text = e.nativeEvent.text;
                            let newNumPulses = parseFloat(text);
                            if (
                                Number.isNaN(newNumPulses) ||
                                newNumPulses <= 0
                            ) {
                                console.log(
                                    `Invalid input number of pulses: ${text}. ` +
                                        "Reset to original value."
                                );
                                newNumPulses = waveform.numPulses;
                            }

                            setNumPulsesStr(newNumPulses.toString());
                            if (newNumPulses != waveform.numPulses) {
                                updateWaveform((prev) => {
                                    const updated = prev.copy();
                                    updated.numPulses = newNumPulses;
                                    return updated;
                                });
                            }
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

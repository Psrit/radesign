import HorizontalDivider from "@/components/HorizontalDivider";
import WaveformParamEditor from "@/components/waveform/WaveformParamEditor";
import WaveformPropertiesDisp from "@/components/waveform/WaveformPropertiesDisp";
import Waveform from "@/utils/waveform";
import { useState } from "react";
import { StyleSheet } from "react-native";
import Animated from "react-native-reanimated";
export default function WaveformAnalyzeViewer() {
    const [waveform, setWaveform] = useState<Waveform>(
        new Waveform("lfm", 5e6, 10e-6, 128, 10e3, 10e9, 10e6)
    );

    return (
        <Animated.ScrollView
            style={styles.container}
            showsVerticalScrollIndicator={false}
            contentContainerStyle={{ paddingBottom: 20 }}
        >
            <WaveformParamEditor
                waveform={waveform}
                updateWaveform={setWaveform}
                containerStyle={{ zIndex: 10 }}
            />
            <HorizontalDivider />
            <WaveformPropertiesDisp
                waveform={waveform}
                containerStyle={{ zIndex: 5 }}
            />
        </Animated.ScrollView>
    );
}

const styles = StyleSheet.create({
    container: {
        flex: 1,
        padding: 16
    }
});

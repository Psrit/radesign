import { Tabs } from "expo-router";
import React from "react";
import { Platform, StyleSheet } from "react-native";

import { HapticTab } from "@/components/HapticTab";
import { Colors } from "@/constants/Colors";
import { useColorScheme } from "@/hooks/useColorScheme";
import { MaterialCommunityIcons } from "@expo/vector-icons";

export default function TabLayout() {
    const colorScheme = useColorScheme();

    return (
        <Tabs
            screenOptions={{
                tabBarActiveTintColor: Colors[colorScheme ?? "light"].tint,
                headerShown: true,
                tabBarButton: HapticTab,
                tabBarStyle: [
                    Platform.select({
                        ios: {
                            // Use a transparent background on iOS to show the blur effect
                            position: "absolute"
                        },
                        default: {}
                    }),
                    {
                        height: 60
                    }
                ],
                tabBarLabelPosition: "below-icon",
                tabBarShowLabel: true
            }}
        >
            <Tabs.Screen
                name="index"
                options={{
                    title: "Waveform",
                    tabBarIcon: ({ color, focused }) => (
                        <MaterialCommunityIcons
                            size={28}
                            name="waveform"
                            color={color}
                        />
                    ),
                    headerTitleStyle: styles.headerTitle
                }}
            />
            {/* <Tabs.Screen
                name="antenna"
                options={{
                    title: "antenna",
                    tabBarIcon: ({ color, focused }) => (
                        <MaterialIcons
                            size={28}
                            name="settings-input-antenna"
                            color={color}
                        />
                    )
                }}
            />
            <Tabs.Screen
                name="radar"
                options={{
                    title: "radar",
                    tabBarIcon: ({ color, focused }) => (
                        <MaterialIcons size={28} name="radar" color={color} />
                    )
                }}
            /> */}
        </Tabs>
    );
}

const styles = StyleSheet.create({
    headerTitle: {
        alignItems: "center",
        justifyContent: "center",
        fontFamily: "interBold",
        fontSize: 26
    }
});

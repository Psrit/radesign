import { Dispatch, SetStateAction, useCallback, useState } from "react";
import {
    NativeSyntheticEvent,
    Platform,
    TextInput,
    TextInputEndEditingEventData,
    TextInputProps
} from "react-native";

type ValidateTextInputProps<T> = TextInputProps & {
    parsedValue: T;
    setParsedValue: Dispatch<SetStateAction<T>>;
    textValidator: (valueText: string) => T | undefined;
    valueToString: (value: T) => string;
    onValidatedValueSet: (value: T) => void;
};

export function ValidateTextInput<T>({
    parsedValue,
    setParsedValue,
    textValidator,
    valueToString,
    onValidatedValueSet,
    ...props
}: ValidateTextInputProps<T>) {
    const [text, setText] = useState(valueToString(parsedValue));
    const handleTextSubmit = useCallback(
        (event: NativeSyntheticEvent<TextInputEndEditingEventData>) => {
            const newValue = textValidator(event.nativeEvent.text);
            if (newValue === undefined) {
                setText(valueToString(parsedValue));
                return;
            }

            console.debug(
                `Validated value: ${newValue} (text format: ${valueToString(
                    newValue
                )})`
            );
            setText(valueToString(newValue));
            setParsedValue(newValue);
            onValidatedValueSet(newValue);
        },
        [parsedValue]
    );

    return Platform.OS !== "web" ? (
        <TextInput
            placeholder={text}
            value={text}
            onChangeText={setText}
            onEndEditing={handleTextSubmit}
            {...props}
        />
    ) : (
        <TextInput
            placeholder={text}
            value={text}
            onChangeText={setText}
            onBlur={handleTextSubmit}
            {...props}
        />
    );
}

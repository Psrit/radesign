import { Dispatch, SetStateAction, useEffect, useState } from "react";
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

/**
 * TextInput component supporting validation.
 * @parsedValue Parsed value of the text input.
 * @setParsedValue Setter for the parsed value.
 * @textValidator Function to validate the text input.
 *     For valid input, the function should return the parsed value of
 *     input text.
 *     For invalid input, the function can return a corrected value, or
 *     return undefined to specify that the input is invalid (and the text
 *     in the input will be reset to the original value).
 * @onValidatedValueSet Callback to be called when the validated value is
 *     not undefined and an endEditing (non-web) / blur (web) event occurs.
 */
export function ValidateTextInput<T>({
    parsedValue,
    setParsedValue,
    textValidator,
    valueToString,
    onValidatedValueSet,
    editable = true,
    ...props
}: ValidateTextInputProps<T>) {
    const [text, setText] = useState(valueToString(parsedValue));

    useEffect(() => {
        setText(valueToString(parsedValue));
    }, [parsedValue]);

    const handleTextSubmit = (
        event: NativeSyntheticEvent<TextInputEndEditingEventData>
    ) => {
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
    };
    // Don't make this function a callback depending on partial variables (e.g.
    // [parsedValue])!
    // Otherwise it will only get updated when parsedValue changes, and even if
    // textValidator changes it will remain using the cached version.

    return Platform.OS !== "web" ? (
        <TextInput
            placeholder={editable ? text : ""}
            value={editable ? text : ""}
            onChangeText={setText}
            onEndEditing={handleTextSubmit}
            editable={editable}
            {...props}
        />
    ) : (
        <TextInput
            placeholder={editable ? text : ""}
            value={editable ? text : ""}
            onChangeText={setText}
            onBlur={handleTextSubmit}
            readOnly={!editable}
            {...props}
        />
    );
}

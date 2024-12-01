import React, { Dispatch, PropsWithoutRef, SetStateAction } from "react";
import DropDownPicker, {
    DropDownPickerProps,
    ValueType
} from "react-native-dropdown-picker";

/**
 * A mutually exclusive picker component.
 *
 * @param props Properties containing the picker ID (which must be globally
 *     unique), state of the ID of currently opened picker, setter of opened
 *     picker ID, and other props that can be passed to the DropdownPicker
 *     component (exclude `open` and `setOpen`).
 *
 * reference:
 * https://github.com/hossein-zare/react-native-dropdown-picker/issues/502#issuecomment-1023712295.
 */
export default function MutuallyExcPicker({
    id,
    openId,
    setOpenId,
    ...props
}: {
    id: string;
    openId: string | null;
    setOpenId: Dispatch<SetStateAction<string | null>>;
} & PropsWithoutRef<DropDownPickerProps<ValueType>>) {
    //
    const setOpen = (open: string | null) => {
        setOpenId(open ? id : null);
    };

    return (
        <DropDownPicker
            {...props}
            open={openId === id}
            setOpen={setOpen as any /* hack */}
        />
    );
}

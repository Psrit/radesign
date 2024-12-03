import React, { Dispatch, PropsWithoutRef, SetStateAction } from "react";
import DropDownPicker, {
    DropDownPickerProps,
    ValueType
} from "react-native-dropdown-picker";

export type MutuallyExcPickerProps<T extends ValueType> = {
    id: string;
    openId: string | null;
    setOpenId: Dispatch<SetStateAction<string | null>>;
} & Omit<PropsWithoutRef<DropDownPickerProps<T>>, "open" | "setOpen">;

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
export default function MutuallyExcPicker<T extends ValueType>({
    id,
    openId,
    setOpenId,
    ...props
}: MutuallyExcPickerProps<T>) {
    //
    const setOpen = (open: boolean) => {
        setOpenId(open ? id : null);
    };

    return (
        <DropDownPicker
            open={openId === id}
            setOpen={
                setOpen as any as Dispatch<
                    (prev: boolean) => boolean
                > /* hack */
            }
            {
                ...(props as any) /* hack */
            }
        />
    );
}

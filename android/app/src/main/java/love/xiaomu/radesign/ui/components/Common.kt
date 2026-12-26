package love.xiaomu.radesign.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import love.xiaomu.radesign.ui.formatNumber
/// A bordered, shadow-free card grouping related rows (Apple utility card).
@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp, start = 4.dp),
                )
            }
            content()
        }
    }
}

/// Compact unit dropdown (label + caret), borderless like Apple pickers.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitPicker(
    label: String,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable)
                .widthIn(min = 48.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 0.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Icon(
                    Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            items.forEachIndexed { i, item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            item,
                            color = if (i == selectedIndex) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (i == selectedIndex) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        onSelect(i)
                        expanded = false
                    },
                )
            }
        }
    }
}

/// A label / editable-quantity / unit row. Editing commits on focus loss:
/// invalid input restores the previous value, a validator may clamp it.
@Composable
fun QuantityRow(
    label: String,
    valueSi: Double,
    onValidated: (Double) -> Unit,
    unitIndex: Int,
    onUnitChange: (Int) -> Unit,
    unitLabels: List<String>,
    toUnit: (Double, Int) -> Double,
    fromUnit: (Double, Int) -> Double,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    format: (Double) -> String = { formatNumber(it) },
    validate: (Double) -> Double? = { it },
    keyboardType: KeyboardType = KeyboardType.Decimal,
) {
    var text by rememberSaveable { mutableStateOf(format(toUnit(valueSi, unitIndex))) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(valueSi, unitIndex) {
        if (!focused) text = format(toUnit(valueSi, unitIndex))
    }

    fun commit() {
        val parsed = text.toDoubleOrNull()
        if (parsed == null) {
            text = format(toUnit(valueSi, unitIndex))
            return
        }
        val validated = validate(parsed) ?: run {
            text = format(toUnit(valueSi, unitIndex))
            return
        }
        text = format(validated)
        focusManager.clearFocus(force = true)
        onValidated(fromUnit(validated, unitIndex))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1.05f),
        )
        TextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            textStyle = MaterialTheme.typography.titleSmall.copy(
                textAlign = TextAlign.End,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier
                .weight(1.05f)
                .onFocusChanged {
                    if (it.isFocused != focused) {
                        focused = it.isFocused
                        if (!it.isFocused) commit()
                    }
                },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            ),
            shape = RoundedCornerShape(8.dp),
        )
        UnitPicker(
            label = unitLabels[unitIndex],
            items = unitLabels,
            selectedIndex = unitIndex,
            onSelect = {
                onUnitChange(it)
                text = format(toUnit(valueSi, it))
            },
            modifier = Modifier.weight(0.72f),
        )
    }
}

/// A display-only metric row with a unit switcher.
@Composable
fun MetricRow(
    label: String,
    valueSi: Double,
    unitIndex: Int,
    onUnitChange: (Int) -> Unit,
    unitLabels: List<String>,
    toUnit: (Double, Int) -> Double,
    format: (Double) -> String = { formatNumber(it) },
    modifier: Modifier = Modifier,
    info: MetricInfo? = null,
    onInfoClick: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.weight(1.05f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (info != null) InfoBadge(onInfoClick)
        }
        Text(
            format(toUnit(valueSi, unitIndex)),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.1f).fillMaxWidth(),
        )
        UnitPicker(
            label = unitLabels[unitIndex],
            items = unitLabels,
            selectedIndex = unitIndex,
            onSelect = onUnitChange,
            modifier = Modifier.weight(0.72f),
        )
    }
}

/// Small ⓘ affordance used inside row labels.
@Composable
fun InfoBadge(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(20.dp),
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = "Details",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
    }
}

/// Simple row for unitless quantities (dB, probabilities, counts).
@Composable
fun PlainRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    validate: (Double) -> Double? = { it },
    onValidated: (Double) -> Unit = {},
    keyboardType: KeyboardType = KeyboardType.Text,
    unit: String? = null,
    info: MetricInfo? = null,
    onInfoClick: (() -> Unit)? = null,
) {
    var text by rememberSaveable { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(value) {
        if (!focused) text = value
    }

    fun commit() {
        val parsed = text.toDoubleOrNull()
        if (parsed == null) {
            text = value
            return
        }
        val validated = validate(parsed) ?: run {
            text = value
            return
        }
        text = formatNumber(validated)
        focusManager.clearFocus(force = true)
        onValidated(validated)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.weight(1.05f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (info != null && onInfoClick != null) InfoBadge(onInfoClick)
        }
        TextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            textStyle = TextStyle(
                fontFamily = MaterialTheme.typography.titleSmall.fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = MaterialTheme.typography.titleSmall.fontSize,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .weight(1.1f)
                .onFocusChanged {
                    if (it.isFocused != focused) {
                        focused = it.isFocused
                        if (!it.isFocused) commit()
                    }
                },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            shape = RoundedCornerShape(8.dp),
        )
        if (unit != null) {
            StaticUnitTag(unit, Modifier.weight(0.72f))
        } else {
            Box(modifier = Modifier.weight(0.72f))
        }
    }
}

/// Read-only label/value row without a unit picker.
@Composable
fun ReadoutRow(
    label: String,
    value: String,
    unit: String? = null,
    modifier: Modifier = Modifier,
    info: MetricInfo? = null,
    onInfoClick: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.weight(1.05f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (info != null) InfoBadge(onInfoClick)
        }
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.1f).fillMaxWidth(),
        )
        if (unit != null) {
            StaticUnitTag(unit, Modifier.weight(0.72f))
        } else {
            Box(modifier = Modifier.weight(0.72f))
        }
    }
}

/// Non-interactive unit badge occupying the same slot as a UnitPicker.
@Composable
fun StaticUnitTag(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.widthIn(min = 48.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
        )
    }
}

/// Label + option picker row (e.g. modulation, taper).
@Composable
fun PickerRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    info: MetricInfo? = null,
    onInfoClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.weight(1.05f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (info != null && onInfoClick != null) InfoBadge(onInfoClick)
        }
        Box(modifier = Modifier.weight(0.9f))
        UnitPicker(
            label = options[selectedIndex],
            items = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = Modifier.weight(1.0f),
        )
    }
}

/// Big-number result highlight (Apple store price / spec style).
@Composable
fun ResultHighlight(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    info: MetricInfo? = null,
    onInfoClick: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info != null) InfoBadge(onInfoClick)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = TextStyle(
                    fontFamily = MaterialTheme.typography.displaySmall.fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    letterSpacing = (-0.5).sp,
                ),
            )
            Text(
                " $unit",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }
    }
}

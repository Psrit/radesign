package love.xiaomu.radesign.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ReplacementSpan
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import love.xiaomu.radesign.R
import org.scilab.forge.jlatexmath.TeXConstants
import org.scilab.forge.jlatexmath.TeXFormula
import org.scilab.forge.jlatexmath.TeXIcon
import ru.noties.jlatexmath.JLatexMathDrawable
import ru.noties.jlatexmath.awt.AndroidGraphics2D
import ru.noties.jlatexmath.awt.Insets
import ru.noties.jlatexmath.awt.Color as AwtColor

/** One glossary entry of a metric: an inline-LaTeX symbol and its meaning. */
data class Symbol(val latex: String, val meaning: String)

/** Documentation payload attached to a metric row's ⓘ button. */
data class MetricInfo(
    val title: String,
    /** LaTeX math body rendered with JLatexMath (optional). */
    val latex: String? = null,
    /**
     * Description prose; `$...$` segments are rendered as inline LaTeX
     * formulas.
     */
    val description: String,
    /** Glossary of every symbol used in [latex]/[description]. */
    val symbols: List<Symbol> = emptyList(),
)

/**
 * ReplacementSpan rendering an inline jlatexmath formula with the formula's
 * OWN baseline aligned to the text baseline, so every formula sits
 * consistently — subscript depth only extends below, exactly like text
 * descenders. (ImageSpan + ALIGN_BASELINE instead pins the drawable's bottom
 * edge to the baseline, which lifts subscripted formulas and makes alignment
 * vary between symbols.)
 */
private class InlineTexSpan(latex: String, sizePx: Float, colorArgb: Int) : ReplacementSpan() {

    private val icon: TeXIcon = TeXFormula(latex)
        .TeXIconBuilder()
        .setStyle(TeXConstants.STYLE_TEXT)
        .setSize(sizePx * 0.95f)
        .setFGColor(AwtColor(colorArgb))
        .build()
        .apply { setInsets(Insets(2, 0, 2, 0)) }

    private val g2d = AndroidGraphics2D()

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        val above = icon.iconHeight - icon.iconDepth // ascent incl. top inset
        if (fm != null) {
            fm.ascent = -above
            fm.descent = icon.iconDepth
            fm.top = fm.ascent
            fm.bottom = fm.descent
        }
        return icon.iconWidth
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        // paintIcon's y is the icon's TOP edge; the formula baseline renders at
        // y + (iconHeight - iconDepth), so hand it (baseline - ascent).
        val above = icon.iconHeight - icon.iconDepth
        g2d.setCanvas(canvas)
        icon.paintIcon(null, g2d, x.toInt(), y - above)
    }
}

/** Renders prose with `$...$` inline-LaTeX segments via inline spans. */
private fun buildRichDescription(text: String, sizePx: Float, color: Int): SpannableStringBuilder {
    val ssb = SpannableStringBuilder()
    val regex = Regex("\\$([^$]+)\\$")
    var last = 0
    for (m in regex.findAll(text)) {
        ssb.append(text.substring(last, m.range.first))
        val start = ssb.length
        ssb.append("￼") // object replacement character
        ssb.setSpan(
            InlineTexSpan(m.groupValues[1], sizePx * 0.95f, color),
            start, ssb.length,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        last = m.range.last + 1
    }
    ssb.append(text.substring(last))
    return ssb
}

/** TextView showing the description with inline formulas. */
@Composable
private fun RichDescription(text: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val fontSize = MaterialTheme.typography.bodyMedium.fontSize
    val sizePx = with(density) { fontSize.toPx() }
    val argb = color.toArgb()
    val spannable = remember(text, sizePx, argb) {
        buildRichDescription(text, sizePx, argb)
    }
    AndroidView(
        factory = { ctx ->
            TextView(ctx).apply {
                textSize = fontSize.value
                setTextColor(argb)
                // The face MaterialTheme.typography uses; left alone, a
                // TextView falls back to the system font.
                typeface = ctx.resources.getFont(R.font.inter_regular)
                setText(spannable)
            }
        },
        modifier = modifier,
    )
}

/** Thin scrollbar that appears while scrolling and disappears shortly after. */
@Composable
private fun ScrollbarWhileScrolling(state: androidx.compose.foundation.ScrollState, modifier: Modifier = Modifier) {
    val visible = remember { mutableStateOf(false) }
    LaunchedEffect(state.isScrollInProgress) {
        if (state.isScrollInProgress) {
            visible.value = true
        } else {
            delay(600)
            visible.value = false
        }
    }
    if (visible.value && state.maxValue > 0) {
        BoxWithConstraints(modifier) {
            val track = maxHeight
            val frac = (track / (track + state.maxValue.dp)).coerceIn(0.2f, 1f)
            val thumb = track * frac
            val travel = track - thumb
            val progress = state.value.toFloat() / state.maxValue
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (travel * progress).roundToPx()) }
                    .size(width = 4.dp, height = thumb)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(2.dp),
                    ),
            )
        }
    }
}

/**
 * Modal card showing a metric's definition, prose and a "Symbols" glossary;
 * the body scrolls when long, with a scrollbar only while scrolling.
 * Dismissing by tapping anywhere outside.
 */
@Composable
fun MetricInfoDialog(info: MetricInfo, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(info.title, style = MaterialTheme.typography.titleMedium)
                info.latex?.let { latex ->
                    AndroidView(
                        factory = { ctx ->
                            android.widget.ImageView(ctx).apply {
                                val textSizePx = with(density) { 15.sp.toPx() }.toInt()
                                setImageDrawable(
                                    JLatexMathDrawable.builder(latex)
                                        .textSize(textSizePx.toFloat())
                                        .padding(8)
                                        .background(android.graphics.Color.TRANSPARENT)
                                        .build(),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val scroll = rememberScrollState()
                androidx.compose.foundation.layout.Box(
                    Modifier.heightIn(max = 320.dp),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(scroll)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RichDescription(
                            info.description,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (info.symbols.isNotEmpty()) {
                            Text(
                                "Symbols",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                info.symbols.forEach { s ->
                                    RichDescription(
                                        "•  \$${s.latex}\$ — ${s.meaning}",
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                    ScrollbarWhileScrolling(
                        scroll,
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(6.dp),
                    )
                }
            }
        }
    }
}

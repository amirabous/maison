package com.amy.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// The small pieces every screen is made of — the Android twins of the website's
// global classes in styles.scss (.caption, .display, .btn, .field, .line…).

// ── Text ──────────────────────────────────────────────────────────────────────

/** Small uppercase label (.caption / .cap). */
@Composable
fun Caps(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AmyColors.Ink,
    size: TextUnit = 10.sp,
    style: TextStyle = AmyType.caps(size),
    textAlign: TextAlign? = null,
) {
    Text(text.uppercase(), modifier, style = style.copy(color = color), textAlign = textAlign)
}

/** A Bodoni title where part of it is in italics: "An expert *eye*". */
@Composable
fun DisplayTitle(
    plain: String,
    italic: String = "",
    size: TextUnit = 56.sp,
    modifier: Modifier = Modifier,
    color: Color = AmyColors.Ink,
    newLineBeforeItalic: Boolean = false,
    textAlign: TextAlign? = null,
) {
    Text(
        withItalic(plain, italic, newLineBeforeItalic),
        modifier,
        style = AmyType.display(size).copy(color = color),
        textAlign = textAlign,
    )
}

fun withItalic(plain: String, italic: String, newLine: Boolean = false): AnnotatedString = buildAnnotatedString {
    append(plain)
    if (italic.isNotEmpty()) {
        append(if (newLine) "\n" else if (plain.isEmpty()) "" else " ")
        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
    }
}

@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier, color: Color = AmyColors.TextBody, size: TextUnit = 15.sp) {
    Text(text, modifier, style = AmyType.paragraph.copy(color = color, fontSize = size, lineHeight = size * 1.8))
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: TextUnit = 14.sp) {
    Text(text, modifier, style = AmyType.body.copy(color = AmyColors.TextMuted, fontSize = size, lineHeight = size * 1.5))
}

/** The page opening: "AMY — COLLECTIONS", a big title, one paragraph (the website's page intro). */
@Composable
fun PageIntro(caption: String, title: String, italic: String = "", text: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 56.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Caps(caption, color = AmyColors.TextMuted)
        DisplayTitle(title, italic, size = 52.sp)
        if (text != null) Paragraph(text)
    }
}

// ── Buttons and links ─────────────────────────────────────────────────────────

enum class ButtonKind { Solid, Ghost, Light, Danger }

/** The .btn of the website: ink block, Jost 11 capitals, very wide letter spacing. */
@Composable
fun AmyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Solid,
    small: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val (bg, fg, border) = when (kind) {
        ButtonKind.Solid -> Triple(AmyColors.Ink, AmyColors.Bone, AmyColors.Ink)
        ButtonKind.Ghost -> Triple(Color.Transparent, AmyColors.Ink, AmyColors.Ink)
        ButtonKind.Light -> Triple(AmyColors.Bone, AmyColors.Ink, AmyColors.Bone)
        ButtonKind.Danger -> Triple(Color.Transparent, AmyColors.Danger, AmyColors.Danger)
    }
    val active = enabled && !busy
    Box(
        modifier
            .defaultMinSize(minHeight = if (small) AmySpace.touch else 52.dp)
            .background(bg.copy(alpha = if (active) bg.alpha else bg.alpha * 0.4f))
            .border(BorderStroke(1.dp, border.copy(alpha = if (active) 1f else 0.4f)))
            .clickable(enabled = active, onClick = onClick)
            .padding(horizontal = if (small) 22.dp else AmySpace.s5),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), color = fg, strokeWidth = 1.dp)
        } else {
            Text(
                text.uppercase(),
                style = AmyType.button.copy(color = fg.copy(alpha = if (active) 1f else 0.4f), fontSize = if (small) 10.sp else 11.sp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The ".line" link: "DISCOVER THE COLLECTION ———". */
@Composable
fun LineLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = AmyColors.Ink) {
    Row(
        modifier.clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(text.uppercase(), style = AmyType.button.copy(color = color))
        Box(Modifier.width(56.dp).height(1.dp).background(color))
    }
}

/** The ".link-caps" link: small capitals with a line under them. */
@Composable
fun CapsLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = AmyColors.Ink) {
    Text(
        text.uppercase(),
        modifier
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .drawBehind {
                drawLine(color, Offset(0f, size.height + 4.dp.toPx() - 10.dp.toPx()), Offset(size.width, size.height + 4.dp.toPx() - 10.dp.toPx()), 1.dp.toPx())
            },
        style = AmyType.caps().copy(color = color),
    )
}

// ── Lines ─────────────────────────────────────────────────────────────────────

@Composable
fun HLine(modifier: Modifier = Modifier, color: Color = AmyColors.Line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** A box with a thin border all around (cards on the website). */
fun Modifier.ruled(color: Color = AmyColors.Line) = this.border(1.dp, color)

/** A line only under the element. */
fun Modifier.underline(color: Color = AmyColors.Line, width: Dp = 1.dp) = this.drawBehind {
    drawLine(color, Offset(0f, size.height - width.toPx() / 2), Offset(size.width, size.height - width.toPx() / 2), width.toPx())
}

/** A line only above the element. */
fun Modifier.overline(color: Color = AmyColors.Line) = this.drawBehind {
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
}

// ── Forms ─────────────────────────────────────────────────────────────────────

/** The .field of the website: a caps label, then an input with only a line under it. */
@Composable
fun AmyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    error: String? = null,
    multiline: Boolean = false,
    enabled: Boolean = true,
    hint: String? = null,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AmySpace.s1)) {
        if (label.isNotEmpty()) Caps(label, color = AmyColors.TextMuted)
        val style = AmyType.body.copy(fontSize = 15.sp)
        if (multiline) {
            BasicTextField(
                value, onValueChange,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 120.dp).border(1.dp, AmyColors.FieldLine).padding(14.dp),
                textStyle = style.copy(lineHeight = 27.sp),
                enabled = enabled,
                cursorBrush = SolidColor(AmyColors.Ink),
                decorationBox = { inner ->
                    Box { if (value.isEmpty()) Text(placeholder, style = style.copy(color = AmyColors.TextMuted)); inner() }
                },
            )
        } else {
            BasicTextField(
                value, onValueChange,
                modifier = Modifier.fillMaxWidth().height(48.dp).underline(if (error != null) AmyColors.Danger else AmyColors.FieldLine),
                textStyle = style,
                singleLine = true,
                enabled = enabled,
                cursorBrush = SolidColor(AmyColors.Ink),
                keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, style = style.copy(color = AmyColors.TextMuted))
                        inner()
                    }
                },
            )
        }
        if (hint != null && error == null) Muted(hint, size = 12.sp)
        if (error != null) Text(error, style = AmyType.body.copy(fontSize = 12.sp, color = AmyColors.Danger))
    }
}

/** A select with the same underline look (the website's <select class="field__input">). */
@Composable
fun <T> AmySelect(
    label: String,
    value: T,
    options: List<Pair<T, String>>,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    inline: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == value }?.second ?: ""
    val field = @Composable { m: Modifier ->
        Box(m) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).underline(AmyColors.FieldLine).clickable { open = true }.padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(current, Modifier.weight(1f), style = AmyType.body.copy(fontSize = 15.sp))
                Text("⌄", style = AmyType.body.copy(fontSize = 14.sp))
            }
            DropdownMenu(open, { open = false }, containerColor = AmyColors.Paper) {
                options.forEach { (key, text) ->
                    DropdownMenuItem(
                        text = { Text(text, style = AmyType.body.copy(fontSize = 15.sp)) },
                        onClick = { open = false; onChange(key) },
                    )
                }
            }
        }
    }
    if (inline) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Caps(label)
            field(Modifier.width(140.dp))
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(AmySpace.s1)) {
            Caps(label, color = AmyColors.TextMuted)
            field(Modifier.fillMaxWidth())
        }
    }
}

/** A small square checkbox with a label. */
@Composable
fun AmyCheck(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(16.dp).border(1.dp, AmyColors.Ink).background(if (checked) AmyColors.Ink else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Text("✓", style = AmyType.body.copy(fontSize = 11.sp, color = AmyColors.Bone, lineHeight = 11.sp))
        }
        Text(label, style = AmyType.body.copy(fontSize = 14.sp))
    }
}

/** A red line of text under a form (the website's .field__error / alert). */
@Composable
fun ErrorText(text: String?, modifier: Modifier = Modifier) {
    if (text != null) Text(text, modifier, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Danger))
}

@Composable
fun SuccessText(text: String?, modifier: Modifier = Modifier) {
    if (text != null) Text(text, modifier, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Success))
}

// ── Page states ───────────────────────────────────────────────────────────────

@Composable
fun Loading(modifier: Modifier = Modifier, dark: Boolean = false) {
    Box(modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(22.dp), color = if (dark) AmyColors.Bone else AmyColors.Ink, strokeWidth = 1.dp)
    }
}

/** "The Amy server is not reachable" with a Try again button. */
@Composable
fun Problem(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 56.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(message, style = AmyType.body.copy(color = AmyColors.Danger))
        if (onRetry != null) AmyButton("Try again", onRetry, kind = ButtonKind.Ghost, small = true)
    }
}

/** An empty list: a short Bodoni sentence, a line of help, maybe a button. */
@Composable
fun Empty(title: String, text: String? = null, action: String? = null, onAction: () -> Unit = {}, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 56.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(title, style = AmyType.display(30.sp, italic = true))
        if (text != null) Paragraph(text)
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            AmyButton(action, onAction, small = true)
        }
    }
}

/** A row of caps tabs with a line under the chosen one (shop categories, Discover rooms). */
@Composable
fun <T> CapsTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        options.forEach { (key, text) ->
            val active = key == selected
            Caps(
                text,
                Modifier
                    .clickable { onSelect(key) }
                    .padding(vertical = 14.dp)
                    .then(if (active) Modifier.underline(AmyColors.Ink, 1.dp) else Modifier)
                    .padding(bottom = 6.dp),
                color = if (active) AmyColors.Ink else AmyColors.TextMuted,
                size = 11.sp,
            )
        }
    }
}

/** Label + value in two lines (the "dl" facts of product and designer pages). */
@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caps(label, color = if (dark) AmyColors.BoneSoft else AmyColors.TextMuted)
        Text(value, style = AmyType.body.copy(fontSize = 15.sp, color = if (dark) AmyColors.Bone else AmyColors.Ink))
    }
}

/** A small framed label: "DELIVERED", "PENDING". */
@Composable
fun StatusTag(text: String, color: Color = AmyColors.Ink, modifier: Modifier = Modifier) {
    Caps(text, modifier.border(1.dp, color.copy(alpha = 0.5f)).padding(horizontal = 8.dp, vertical = 3.dp), color = color, size = 9.sp)
}

// ── Formats ───────────────────────────────────────────────────────────────────

private val numbers = NumberFormat.getNumberInstance(Locale.US).apply { minimumFractionDigits = 0; maximumFractionDigits = 2 }

/** Money is stored in cents: 248000 → "2 480 TND" (same as the website's price pipe). */
fun price(cents: Long?, currency: String = "TND"): String =
    if (cents == null) "" else numbers.format(cents / 100.0).replace(",", " ") + " " + currency

private val tunis = ZoneId.of("Africa/Tunis")

fun parseInstant(iso: String?): Instant? = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }

/** "28 Nov 2026" */
fun day(iso: String?): String = parseInstant(iso)?.atZone(tunis)?.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) ?: ""

/** "Thursday 17 December · 15:30" */
fun dayAndTime(iso: String?): String =
    parseInstant(iso)?.atZone(tunis)?.format(DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm", Locale.ENGLISH)) ?: ""

/** "28 Nov, 14:05" (the bell). */
fun shortStamp(iso: String?): String = parseInstant(iso)?.atZone(tunis)?.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)) ?: ""

/** "pending_payment" → "Pending payment" */
fun humanize(code: String): String = code.replace('_', ' ').replaceFirstChar { it.uppercase() }

package com.amy.app.ui.theme

import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.amy.app.R

// The AMY design tokens — the same values as amy-web/src/styles/_tokens.scss,
// so the app and the website look identical.

object AmyColors {
    // Light surfaces
    val Bone = Color(0xFFECE8E1) // main page background
    val Paper = Color(0xFFF4F1EC) // cards and panels on the bone background
    val Cream = Color(0xFFFFFAF0) // sticky notes on the moodboard
    val Clay = Color(0xFF8D8170) // "on the board" in the Studio budget bar

    // Dark surfaces
    val Ink = Color(0xFF14120F) // main text, buttons, borders
    val Night = Color(0xFF0E0D0C) // dark pages and the side menu of the spaces

    // Text shades
    val TextBody = Color(0xFF4A443C) // paragraphs
    val TextMuted = Color(0xFF6A6258) // labels, dates, secondary info

    // Meaning colors (always with words, never color alone)
    val Success = Color(0xFF4F6B4A)
    val Danger = Color(0xFF8A3B2F)
    val AdminGold = Color(0xFFC9A77A)

    // Thin lines: ink made transparent
    val LineStrong = Color(0x5914120F) // 35 %
    val Line = Color(0x2614120F) // 15 %
    val LineSoft = Color(0x1414120F) // 8 %
    val FieldLine = Color(0x4D14120F) // 30 %, under the form fields

    // Bone on dark backgrounds
    val BoneSoft = Color(0x99ECE8E1) // 60 %
    val BoneFaint = Color(0x1FECE8E1) // 12 %
}

@OptIn(ExperimentalTextApi::class)
private fun bodoni(weight: Int, italic: Boolean) = Font(
    if (italic) R.font.bodoni_moda_italic else R.font.bodoni_moda,
    FontWeight(weight),
    if (italic) FontStyle.Italic else FontStyle.Normal,
    // "opsz" 72 = the high-contrast display cut the website shows at title sizes.
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", 72f)),
)

@OptIn(ExperimentalTextApi::class)
private fun jost(weight: Int) = Font(
    R.font.jost,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Bodoni Moda: the elegant serif for titles and prices. */
val Bodoni = FontFamily(bodoni(400, false), bodoni(500, false), bodoni(400, true), bodoni(500, true))

/** Jost: the light geometric sans-serif for everything else. */
val Jost = FontFamily(jost(300), jost(400), jost(500))

object AmyType {
    /** Body text: Jost light 16, line height 1.6 */
    val body = TextStyle(fontFamily = Jost, fontWeight = FontWeight(300), fontSize = 16.sp, lineHeight = 25.6.sp, color = AmyColors.Ink)

    /** Paragraph in the softer body color. */
    val paragraph = body.copy(fontSize = 15.sp, lineHeight = 27.sp, color = AmyColors.TextBody)

    /** Bodoni title, any size. */
    fun display(size: TextUnit, italic: Boolean = false) = TextStyle(
        fontFamily = Bodoni,
        fontWeight = FontWeight(400),
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size,
        lineHeight = size * 1.05,
        letterSpacing = (-0.01).em,
        color = AmyColors.Ink,
    )

    /** The small uppercase labels ("MY AMY", "BUDGET"): Jost 10, spaced very wide. Write the text in capitals. */
    fun caps(size: TextUnit = 10.sp, spacing: TextUnit = 0.3.em) = TextStyle(
        fontFamily = Jost,
        fontWeight = FontWeight(400),
        fontSize = size,
        letterSpacing = spacing,
        lineHeight = size * 1.6,
        color = AmyColors.Ink,
    )

    /** Buttons: Jost 11, letter spacing 0.32em, capitals. */
    val button = caps(11.sp, 0.32.em)
}

object AmySpace {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 16.dp
    val s4 = 24.dp
    val s5 = 32.dp
    val s6 = 48.dp
    val s7 = 64.dp
    val s8 = 96.dp
    val gutter = 16.dp // side padding on phones
    val touch = 44.dp // minimum height of anything you can tap
}

@Composable
fun AmyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = AmyColors.Ink,
            onPrimary = AmyColors.Bone,
            background = AmyColors.Bone,
            onBackground = AmyColors.Ink,
            surface = AmyColors.Bone,
            onSurface = AmyColors.Ink,
            surfaceContainer = AmyColors.Paper,
            error = AmyColors.Danger,
        ),
    ) {
        CompositionLocalProvider(
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides
                TextSelectionColors(AmyColors.Ink, AmyColors.Ink.copy(alpha = 0.2f)),
            androidx.compose.material3.LocalTextStyle provides AmyType.body,
            content = content,
        )
    }
}

package io.github.hamzatadlaoui.socialgraph.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.hamzatadlaoui.socialgraph.R

/**
 * Two families, doing two jobs. Barlow Condensed heads the panels — narrow and
 * letter-spaced, so a heading reads as a label on a file rather than a sentence.
 * IBM Plex Mono carries the body, which is what makes a half-known date
 * and a tie label look like a record instead of prose.
 *
 * Nothing is smaller than 12sp, and what is read rather than glanced at starts
 * at 15: somebody's grandfather uses this. The wide tracking that says
 * "instrument" is kept for the headings, where there are few letters to cross;
 * in a running line it only pushes the words apart. In Arabic there is none at
 * all, since it would pull joined letters away from each other - and no Mono.
 *
 * Both are SIL Open Font Licence; see res/font/README.md.
 */

internal val Condensed = FontFamily(
    Font(R.font.barlow_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
)

internal val Mono = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
)

/** What a name, and a year under it, are written at on the two drawings, before any zoom. */
internal const val DRAWN_NAME_SP = 13
internal const val DRAWN_YEAR_SP = 12

internal fun socialGraphTypography(joinedLetters: Boolean): Typography {
    fun head(size: Int, line: Int, tracking: Double, weight: FontWeight = FontWeight.SemiBold) =
        TextStyle(
            fontFamily = Condensed,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = (if (joinedLetters) 0.0 else tracking).sp,
        )

    // Plex Mono has no Arabic in it: the letters came from the phone's own
    // font and the spaces from Mono, a whole typewriter column wide each. The
    // phone's font throughout, then, and a little larger, since Arabic
    // letters are drawn smaller at the same size.
    fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(
            fontFamily = if (joinedLetters) FontFamily.Default else Mono,
            fontWeight = weight,
            fontSize = (if (joinedLetters) size + 1 else size).sp,
            lineHeight = (if (joinedLetters) line + 2 else line).sp,
            letterSpacing = 0.sp,
        )

    return Typography(
        displayLarge = head(52, 60, 0.0),
        displayMedium = head(42, 50, 0.0),
        displaySmall = head(34, 42, 0.0),

        headlineLarge = head(32, 40, 0.4),
        headlineMedium = head(28, 35, 0.4),
        headlineSmall = head(25, 31, 0.4),

        titleLarge = head(23, 29, 0.6),
        titleMedium = head(19, 25, 0.5),
        titleSmall = head(17, 22, 0.6, FontWeight.SemiBold),

        bodyLarge = body(17, 25),
        bodyMedium = body(15, 22),
        bodySmall = body(14, 20),

        labelLarge = body(15, 20, FontWeight.Medium),
        labelMedium = body(13, 18, FontWeight.Medium),
        labelSmall = body(12, 16, FontWeight.Medium),
    )
}

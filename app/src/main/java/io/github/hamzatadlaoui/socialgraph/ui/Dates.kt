package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.ui.drawing.TreeDrawing
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.model.FuzzyDate

/**
 * A half-known date in the app's own language: the month names, the word
 * for "unknown" and the way "about" is said all come from resources, so
 * "c.1974" reads as "circa 1974", "vers 1974" or "حوالي 1974".
 */
@Composable
fun FuzzyDate.display(): String = format(
    monthNames = stringArrayResource(R.array.months).toList(),
    unknown = stringResource(R.string.unknown),
    circa = stringResource(R.string.date_circa),
)

/** "1931–2004", or just the year of birth; null when neither is known. */
fun lifespan(person: PersonEntity): String? = TreeDrawing.lifespan(person).ifEmpty { null }

package io.github.hamzatadlaoui.socialgraph.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import java.text.Normalizer

/**
 * A sentence with names in it. French wants "la fille d’Adam" and "la fille
 * de Karim", which no string resource can say for a name it has not met.
 */
fun Resources.phrase(@StringRes text: Int, vararg with: String): String {
    if (configuration.locales[0].language != "fr") return getString(text, *with)
    return elided(getString(text), with.toList()).format(*with)
}

@Composable
fun phrase(@StringRes text: Int, vararg with: String): String = LocalResources.current.phrase(text, *with)

/** [template] with each "de" that comes right before a name starting on a vowel sound cut to "d’". */
internal fun elided(template: String, with: List<String>): String =
    with.foldIndexed(template) { i, said, name ->
        val first = Normalizer.normalize(name.trim().take(1), Normalizer.Form.NFD).take(1).lowercase()
        // Not Y: it is "de Yanis". Nor H: it is "de Hamza", and for Hugo either will do.
        if (first.isNotEmpty() && first in "aeiou") said.replace("de %${i + 1}\$s", "d’%${i + 1}\$s") else said
    }

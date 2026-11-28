package io.github.hamzatadlaoui.socialgraph.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity

/**
 * Whether names are shown in Arabic script wherever a person has one - true
 * when the app speaks Arabic (`prefer_arabic_names` in values-ar). Provided
 * once at the root, in [SocialGraphApp], and read by every screen through
 * [name] and [firstName]; code that draws on a canvas, where composables
 * cannot be called, reads it into a value first and uses
 * [PersonEntity.shownName] directly.
 *
 * Only what is *shown* changes. Nothing that is saved ever goes through
 * here, so an Arabic page can never write an Arabic name over a Latin one.
 */
val LocalArabicNames = staticCompositionLocalOf { false }

@Composable
@ReadOnlyComposable
fun PersonEntity.name(): String = shownName(LocalArabicNames.current)

@Composable
@ReadOnlyComposable
fun PersonEntity.firstName(): String = shownFirstName(LocalArabicNames.current)

@Composable
@ReadOnlyComposable
fun PersonEntity.familyName(): String = shownLastName(LocalArabicNames.current)

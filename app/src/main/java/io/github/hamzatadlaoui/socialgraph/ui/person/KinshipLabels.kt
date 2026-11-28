package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.annotation.StringRes
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.graph.Kinship
import io.github.hamzatadlaoui.socialgraph.model.Gender

/**
 * What to call each worked-out relation on screen.
 *
 * Kept beside [RelationshipLabels] and for the same reason: the graph package
 * knows nothing about string resources, and should not have to.
 */
@StringRes
fun Kinship.label(): Int = when (this) {
    Kinship.SIBLING -> R.string.kin_sibling
    Kinship.HALF_SIBLING -> R.string.kin_half_sibling
    Kinship.GRANDPARENT -> R.string.kin_grandparent
    Kinship.GRANDCHILD -> R.string.kin_grandchild
    Kinship.GREAT_GRANDPARENT -> R.string.kin_great_grandparent
    Kinship.GREAT_GRANDCHILD -> R.string.kin_great_grandchild
    Kinship.AUNT_OR_UNCLE -> R.string.kin_aunt_or_uncle
    Kinship.NIECE_OR_NEPHEW -> R.string.kin_niece_or_nephew
    Kinship.GREAT_AUNT_OR_UNCLE -> R.string.kin_great_aunt_or_uncle
    Kinship.GREAT_NIECE_OR_NEPHEW -> R.string.kin_great_niece_or_nephew
    Kinship.COUSIN -> R.string.kin_cousin
    Kinship.PARENT_IN_LAW -> R.string.kin_parent_in_law
    Kinship.CHILD_IN_LAW -> R.string.kin_child_in_law
    Kinship.SIBLING_IN_LAW -> R.string.kin_sibling_in_law
    Kinship.PARENTS_PARTNER -> R.string.kin_parents_partner
    Kinship.PARTNERS_CHILD -> R.string.kin_partners_child
    Kinship.STEP_SIBLING -> R.string.kin_step_sibling
    Kinship.SIBLINGS_PARENT -> R.string.kin_siblings_parent
}

/**
 * The most precise word there is for a worked-out relation, given what is
 * known: [other] is the relative's own gender, [side] the gender of the
 * parent it comes down through (the father's side or the mother's), and
 * [via] the gender of whoever it runs through - a niece's parent, a
 * cousin's. English mostly only needs [other]: "uncle" is "uncle" on either
 * side. Arabic needs all three - عم or خال, ابن الأخ or ابن الأخت, بنت العم or
 * بنت الخالة - which is why the side-specific names exist in every language,
 * where English and French simply point them at the plain gendered word.
 * Anything not known falls back one step, and in the end to [label].
 */
@StringRes
fun Kinship.label(other: Gender, side: Gender = Gender.UNKNOWN, via: Gender = Gender.UNKNOWN): Int {
    sided(other, side, via)?.let { return it }
    return when (other) {
        Gender.MAN -> man()
        Gender.WOMAN -> woman()
        Gender.UNKNOWN -> label()
    }
}

@StringRes
private fun Kinship.sided(other: Gender, side: Gender, via: Gender): Int? {
    if (other == Gender.UNKNOWN) return null
    val male = other == Gender.MAN
    return when (this) {
        Kinship.AUNT_OR_UNCLE -> when (side) {
            Gender.MAN -> if (male) R.string.kin_uncle_paternal else R.string.kin_aunt_paternal
            Gender.WOMAN -> if (male) R.string.kin_uncle_maternal else R.string.kin_aunt_maternal
            Gender.UNKNOWN -> null
        }
        Kinship.HALF_SIBLING -> when (side) {
            Gender.MAN -> if (male) R.string.kin_half_brother_paternal else R.string.kin_half_sister_paternal
            Gender.WOMAN -> if (male) R.string.kin_half_brother_maternal else R.string.kin_half_sister_maternal
            Gender.UNKNOWN -> null
        }
        Kinship.NIECE_OR_NEPHEW -> when (via) {
            Gender.MAN -> if (male) R.string.kin_nephew_via_brother else R.string.kin_niece_via_brother
            Gender.WOMAN -> if (male) R.string.kin_nephew_via_sister else R.string.kin_niece_via_sister
            Gender.UNKNOWN -> null
        }
        Kinship.COUSIN -> when {
            side == Gender.UNKNOWN || via == Gender.UNKNOWN -> null
            side == Gender.MAN && via == Gender.MAN ->
                if (male) R.string.kin_cousin_m_paternal_uncle else R.string.kin_cousin_f_paternal_uncle
            side == Gender.MAN ->
                if (male) R.string.kin_cousin_m_paternal_aunt else R.string.kin_cousin_f_paternal_aunt
            via == Gender.MAN ->
                if (male) R.string.kin_cousin_m_maternal_uncle else R.string.kin_cousin_f_maternal_uncle
            else ->
                if (male) R.string.kin_cousin_m_maternal_aunt else R.string.kin_cousin_f_maternal_aunt
        }
        else -> null
    }
}

@StringRes
private fun Kinship.man(): Int = when (this) {
    Kinship.SIBLING -> R.string.kin_sibling_m
    Kinship.HALF_SIBLING -> R.string.kin_half_sibling_m
    Kinship.GRANDPARENT -> R.string.kin_grandparent_m
    Kinship.GRANDCHILD -> R.string.kin_grandchild_m
    Kinship.GREAT_GRANDPARENT -> R.string.kin_great_grandparent_m
    Kinship.GREAT_GRANDCHILD -> R.string.kin_great_grandchild_m
    Kinship.AUNT_OR_UNCLE -> R.string.kin_aunt_or_uncle_m
    Kinship.NIECE_OR_NEPHEW -> R.string.kin_niece_or_nephew_m
    Kinship.GREAT_AUNT_OR_UNCLE -> R.string.kin_great_aunt_or_uncle_m
    Kinship.GREAT_NIECE_OR_NEPHEW -> R.string.kin_great_niece_or_nephew_m
    Kinship.COUSIN -> R.string.kin_cousin_m
    Kinship.PARENT_IN_LAW -> R.string.kin_parent_in_law_m
    Kinship.CHILD_IN_LAW -> R.string.kin_child_in_law_m
    Kinship.SIBLING_IN_LAW -> R.string.kin_sibling_in_law_m
    Kinship.PARENTS_PARTNER -> R.string.kin_parents_partner_m
    Kinship.PARTNERS_CHILD -> R.string.kin_partners_child_m
    Kinship.STEP_SIBLING -> R.string.kin_step_sibling_m
    Kinship.SIBLINGS_PARENT -> R.string.kin_siblings_parent_m
}

@StringRes
private fun Kinship.woman(): Int = when (this) {
    Kinship.SIBLING -> R.string.kin_sibling_f
    Kinship.HALF_SIBLING -> R.string.kin_half_sibling_f
    Kinship.GRANDPARENT -> R.string.kin_grandparent_f
    Kinship.GRANDCHILD -> R.string.kin_grandchild_f
    Kinship.GREAT_GRANDPARENT -> R.string.kin_great_grandparent_f
    Kinship.GREAT_GRANDCHILD -> R.string.kin_great_grandchild_f
    Kinship.AUNT_OR_UNCLE -> R.string.kin_aunt_or_uncle_f
    Kinship.NIECE_OR_NEPHEW -> R.string.kin_niece_or_nephew_f
    Kinship.GREAT_AUNT_OR_UNCLE -> R.string.kin_great_aunt_or_uncle_f
    Kinship.GREAT_NIECE_OR_NEPHEW -> R.string.kin_great_niece_or_nephew_f
    Kinship.COUSIN -> R.string.kin_cousin_f
    Kinship.PARENT_IN_LAW -> R.string.kin_parent_in_law_f
    Kinship.CHILD_IN_LAW -> R.string.kin_child_in_law_f
    Kinship.SIBLING_IN_LAW -> R.string.kin_sibling_in_law_f
    Kinship.PARENTS_PARTNER -> R.string.kin_parents_partner_f
    Kinship.PARTNERS_CHILD -> R.string.kin_partners_child_f
    Kinship.STEP_SIBLING -> R.string.kin_step_sibling_f
    Kinship.SIBLINGS_PARENT -> R.string.kin_siblings_parent_f
}

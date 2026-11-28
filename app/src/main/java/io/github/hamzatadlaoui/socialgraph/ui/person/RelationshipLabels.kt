package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.annotation.StringRes
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType

/**
 * A tie is stored pointing away from the person whose page you are on, so the
 * heading it sits under is the *other* end of it: a row saying "Claire is the
 * parent of Alex", read on Claire's page, belongs under "Children".
 */
@StringRes
fun RelationshipType.sectionTitle(): Int = when (this) {
    RelationshipType.PARENT_OF -> R.string.section_children
    RelationshipType.CHILD_OF -> R.string.section_parents
    RelationshipType.SIBLING_OF -> R.string.section_siblings
    RelationshipType.TWIN_OF -> R.string.section_twins
    RelationshipType.PARTNER_OF -> R.string.section_partners
    RelationshipType.SPOUSE_OF -> R.string.section_spouses
    RelationshipType.FIANCE_OF -> R.string.section_fiances
    RelationshipType.EX_PARTNER_OF -> R.string.section_former_partners
    RelationshipType.WIDOWED_OF -> R.string.section_widowed
    RelationshipType.FRIEND_OF -> R.string.section_friends
    RelationshipType.COWORKER_OF -> R.string.section_colleagues
    RelationshipType.EMPLOYER_OF -> R.string.section_employees
    RelationshipType.EMPLOYEE_OF -> R.string.section_employers
    RelationshipType.NEIGHBOUR_OF -> R.string.section_neighbours
    RelationshipType.KNOWS -> R.string.section_knows
    RelationshipType.CUSTOM -> R.string.section_other
}

/**
 * What the user picks from when adding a tie, worded for whoever's page it
 * was opened from: "is the father of" for a man, "is the mother of" for a
 * woman, "is the parent of" when the app has not been told. English mostly
 * only changes the family words; French and Arabic agree nearly every verb
 * and noun with the subject, which is why every kind has all three.
 */
@StringRes
fun RelationshipType.pickerLabel(subject: Gender): Int = when (subject) {
    Gender.MAN -> pickerLabelMan()
    Gender.WOMAN -> pickerLabelWoman()
    Gender.UNKNOWN -> pickerLabel()
}

@StringRes
private fun RelationshipType.pickerLabelMan(): Int = when (this) {
    RelationshipType.PARENT_OF -> R.string.tie_parent_of_m
    RelationshipType.CHILD_OF -> R.string.tie_child_of_m
    RelationshipType.SIBLING_OF -> R.string.tie_sibling_of_m
    RelationshipType.TWIN_OF -> R.string.tie_twin_of_m
    RelationshipType.PARTNER_OF -> R.string.tie_partner_of_m
    RelationshipType.SPOUSE_OF -> R.string.tie_spouse_of_m
    RelationshipType.FIANCE_OF -> R.string.tie_fiance_of_m
    RelationshipType.EX_PARTNER_OF -> R.string.tie_ex_partner_of_m
    RelationshipType.WIDOWED_OF -> R.string.tie_widowed_of_m
    RelationshipType.FRIEND_OF -> R.string.tie_friend_of_m
    RelationshipType.COWORKER_OF -> R.string.tie_coworker_of_m
    RelationshipType.EMPLOYER_OF -> R.string.tie_employer_of_m
    RelationshipType.EMPLOYEE_OF -> R.string.tie_employee_of_m
    RelationshipType.NEIGHBOUR_OF -> R.string.tie_neighbour_of_m
    RelationshipType.KNOWS -> R.string.tie_knows_m
    RelationshipType.CUSTOM -> R.string.tie_custom
}

@StringRes
private fun RelationshipType.pickerLabelWoman(): Int = when (this) {
    RelationshipType.PARENT_OF -> R.string.tie_parent_of_f
    RelationshipType.CHILD_OF -> R.string.tie_child_of_f
    RelationshipType.SIBLING_OF -> R.string.tie_sibling_of_f
    RelationshipType.TWIN_OF -> R.string.tie_twin_of_f
    RelationshipType.PARTNER_OF -> R.string.tie_partner_of_f
    RelationshipType.SPOUSE_OF -> R.string.tie_spouse_of_f
    RelationshipType.FIANCE_OF -> R.string.tie_fiance_of_f
    RelationshipType.EX_PARTNER_OF -> R.string.tie_ex_partner_of_f
    RelationshipType.WIDOWED_OF -> R.string.tie_widowed_of_f
    RelationshipType.FRIEND_OF -> R.string.tie_friend_of_f
    RelationshipType.COWORKER_OF -> R.string.tie_coworker_of_f
    RelationshipType.EMPLOYER_OF -> R.string.tie_employer_of_f
    RelationshipType.EMPLOYEE_OF -> R.string.tie_employee_of_f
    RelationshipType.NEIGHBOUR_OF -> R.string.tie_neighbour_of_f
    RelationshipType.KNOWS -> R.string.tie_knows_f
    RelationshipType.CUSTOM -> R.string.tie_custom
}

/** What the user picks from when adding a tie: "is the parent of", "works with". */
@StringRes
fun RelationshipType.pickerLabel(): Int = when (this) {
    RelationshipType.PARENT_OF -> R.string.tie_parent_of
    RelationshipType.CHILD_OF -> R.string.tie_child_of
    RelationshipType.SIBLING_OF -> R.string.tie_sibling_of
    RelationshipType.TWIN_OF -> R.string.tie_twin_of
    RelationshipType.PARTNER_OF -> R.string.tie_partner_of
    RelationshipType.SPOUSE_OF -> R.string.tie_spouse_of
    RelationshipType.FIANCE_OF -> R.string.tie_fiance_of
    RelationshipType.EX_PARTNER_OF -> R.string.tie_ex_partner_of
    RelationshipType.WIDOWED_OF -> R.string.tie_widowed_of
    RelationshipType.FRIEND_OF -> R.string.tie_friend_of
    RelationshipType.COWORKER_OF -> R.string.tie_coworker_of
    RelationshipType.EMPLOYER_OF -> R.string.tie_employer_of
    RelationshipType.EMPLOYEE_OF -> R.string.tie_employee_of
    RelationshipType.NEIGHBOUR_OF -> R.string.tie_neighbour_of
    RelationshipType.KNOWS -> R.string.tie_knows
    RelationshipType.CUSTOM -> R.string.tie_custom
}

/**
 * What the picker sorts a relationship type under - sixteen types is too many
 * to scan as one flat list, but five familiar categories is not.
 */
enum class RelationshipGroup(@param:StringRes val label: Int) {
    FAMILY(R.string.group_family),
    PARTNER(R.string.group_partner),
    SOCIAL(R.string.group_social),
    WORK(R.string.group_work),
    OTHER(R.string.group_other),
}

fun RelationshipType.pickerGroup(): RelationshipGroup = when (this) {
    RelationshipType.PARENT_OF, RelationshipType.CHILD_OF,
    RelationshipType.SIBLING_OF, RelationshipType.TWIN_OF,
    -> RelationshipGroup.FAMILY
    RelationshipType.PARTNER_OF, RelationshipType.SPOUSE_OF, RelationshipType.FIANCE_OF,
    RelationshipType.EX_PARTNER_OF, RelationshipType.WIDOWED_OF,
    -> RelationshipGroup.PARTNER
    RelationshipType.FRIEND_OF, RelationshipType.NEIGHBOUR_OF, RelationshipType.KNOWS ->
        RelationshipGroup.SOCIAL
    RelationshipType.COWORKER_OF, RelationshipType.EMPLOYER_OF, RelationshipType.EMPLOYEE_OF ->
        RelationshipGroup.WORK
    RelationshipType.CUSTOM -> RelationshipGroup.OTHER
}

/**
 * Family first, and within it the order a person would say them out loud, then
 * everyone else. Keeps a long page from opening on "Knows".
 */
val relationshipSectionOrder: List<RelationshipType> = listOf(
    RelationshipType.CHILD_OF,
    RelationshipType.SPOUSE_OF,
    RelationshipType.PARTNER_OF,
    RelationshipType.FIANCE_OF,
    RelationshipType.PARENT_OF,
    RelationshipType.SIBLING_OF,
    RelationshipType.TWIN_OF,
    RelationshipType.EX_PARTNER_OF,
    RelationshipType.WIDOWED_OF,
    RelationshipType.FRIEND_OF,
    RelationshipType.COWORKER_OF,
    RelationshipType.EMPLOYER_OF,
    RelationshipType.EMPLOYEE_OF,
    RelationshipType.NEIGHBOUR_OF,
    RelationshipType.KNOWS,
    RelationshipType.CUSTOM,
)

package io.github.hamzatadlaoui.socialgraph.model

/**
 * The seven things a person picks between when adding a tie, standing over
 * the sixteen [RelationshipType]s the database actually stores.
 *
 * Sixteen chips in five groups read as a form to fill in; seven read as a
 * question. Most of the sixteen are one of a handful of things said more
 * precisely - a twin is a sibling, a spouse or a fiancé is a partner at some
 * point in the story - so each category has a [default] kind and, where it
 * has more than one, the rest as a second choice under it. With genders known
 * the words come out as "father" or "wife" by themselves, which is what used
 * to take a chip of its own.
 *
 * Nothing stored changes: a category is only ever a way of arriving at a
 * [RelationshipType].
 */
enum class TieCategory(val kinds: List<RelationshipType>) {
    PARENT(listOf(RelationshipType.PARENT_OF)),
    CHILD(listOf(RelationshipType.CHILD_OF)),
    SIBLING(listOf(RelationshipType.SIBLING_OF, RelationshipType.TWIN_OF)),
    PARTNER(
        listOf(
            RelationshipType.SPOUSE_OF,
            RelationshipType.PARTNER_OF,
            RelationshipType.FIANCE_OF,
            RelationshipType.EX_PARTNER_OF,
            RelationshipType.WIDOWED_OF,
        ),
    ),
    FRIEND(listOf(RelationshipType.FRIEND_OF, RelationshipType.NEIGHBOUR_OF, RelationshipType.KNOWS)),
    WORK(listOf(RelationshipType.COWORKER_OF, RelationshipType.EMPLOYER_OF, RelationshipType.EMPLOYEE_OF)),
    OTHER(listOf(RelationshipType.CUSTOM));

    /** What picking the category alone records: married for a partner, a plain sibling, a friend. */
    val default: RelationshipType get() = kinds.first()

    /** True where the words differ for a man and a woman enough to be worth asking about here. */
    val isFamily: Boolean get() = this == PARENT || this == CHILD || this == SIBLING || this == PARTNER

    companion object {
        fun of(type: RelationshipType): TieCategory = entries.first { type in it.kinds }
    }
}

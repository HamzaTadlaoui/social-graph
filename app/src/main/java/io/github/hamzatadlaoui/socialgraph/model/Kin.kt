package io.github.hamzatadlaoui.socialgraph.model

import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.CHILD_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.COWORKER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.EMPLOYEE_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.EMPLOYER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.EX_PARTNER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.FIANCE_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.FRIEND_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.KNOWS
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.NEIGHBOUR_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARENT_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.PARTNER_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SIBLING_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.SPOUSE_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.TWIN_OF
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType.WIDOWED_OF

/**
 * What a new person is *to* the one whose page it is: "Karim's father".
 *
 * A tie used to be picked the other way round - "Karim is the father of…" -
 * which is how it is stored and not how anyone says it: tapping "Father" on
 * Karim's page to add his father recorded Karim as one. [type] is still the
 * stored tie, said of Karim; only the button is turned to face the person
 * reading it. The word brings the new person's gender along for nothing.
 */
enum class Kin(val type: RelationshipType, val gender: Gender = Gender.UNKNOWN) {
    FATHER(CHILD_OF, Gender.MAN),
    MOTHER(CHILD_OF, Gender.WOMAN),
    BROTHER(SIBLING_OF, Gender.MAN),
    SISTER(SIBLING_OF, Gender.WOMAN),
    HUSBAND(SPOUSE_OF, Gender.MAN),
    WIFE(SPOUSE_OF, Gender.WOMAN),
    SON(PARENT_OF, Gender.MAN),
    DAUGHTER(PARENT_OF, Gender.WOMAN),
    FRIEND(FRIEND_OF),

    PARTNER(PARTNER_OF),
    FIANCE(FIANCE_OF),
    EX(EX_PARTNER_OF),
    LATE_SPOUSE(WIDOWED_OF),
    TWIN(TWIN_OF),
    NEIGHBOUR(NEIGHBOUR_OF),
    COLLEAGUE(COWORKER_OF),
    BOSS(EMPLOYEE_OF),
    EMPLOYEE(EMPLOYER_OF),
    ACQUAINTANCE(KNOWS),
    OTHER(RelationshipType.CUSTOM);

    companion object {
        /** The ones nearly every family needs, two by two. */
        val CLOSE = listOf(FATHER, MOTHER, BROTHER, SISTER, HUSBAND, WIFE, SON, DAUGHTER, FRIEND)

        val MORE = entries - CLOSE.toSet()
    }
}

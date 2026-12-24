package io.github.hamzatadlaoui.socialgraph.ui.person

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.RelationshipEntity
import io.github.hamzatadlaoui.socialgraph.graph.PeopleGraph
import io.github.hamzatadlaoui.socialgraph.graph.impliedKin
import io.github.hamzatadlaoui.socialgraph.graph.parentLineOf
import io.github.hamzatadlaoui.socialgraph.model.Gender
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TieCategory
import io.github.hamzatadlaoui.socialgraph.ui.firstName
import io.github.hamzatadlaoui.socialgraph.ui.phrase

/** One person along the way from "you", and what they are to the person before them. */
data class PathStep(val person: PersonEntity, val type: RelationshipType, val customLabel: String) {
    /** Said of [person]: the tie points at them, so it is read from its other end. */
    @get:StringRes
    val label: Int
        get() = type.inverse.let { said ->
            val category = TieCategory.of(said)
            if (category.isFamily) category.label(person.effectiveGender) else said.shortLabel(person.effectiveGender)
        }
}

/**
 * Who somebody is, as a few plain phrases: what they are to "you" and by
 * which way, whose child, whose husband, whose mother. Only ever what is
 * recorded; anything not known is not mentioned.
 */
data class About(
    val person: PersonEntity,
    val isMe: Boolean = false,
    /** False when nobody has said which of these people is the one holding the phone. */
    val meIsKnown: Boolean = false,
    /** The one word for it, when there is one. */
    @param:StringRes val kinship: Int? = null,
    /** From "you" to them; empty when nothing recorded joins the two. */
    val steps: List<PathStep> = emptyList(),
    /** What the last person before them is to "you", for "daughter of Leïla, your cousin". */
    @param:StringRes val throughKinship: Int? = null,
    val parents: List<PersonEntity> = emptyList(),
    val partner: PersonEntity? = null,
    val partnerType: RelationshipType? = null,
    val children: List<PersonEntity> = emptyList(),
) {
    val isEmpty: Boolean get() = !isMe && steps.isEmpty() && parents.isEmpty() && partner == null && children.isEmpty()

    companion object {
        fun of(personId: String, people: List<PersonEntity>, ties: List<RelationshipEntity>): About? {
            val byId = people.associateBy { it.id }
            val person = byId[personId] ?: return null
            val graph = PeopleGraph.of(ties)
            val genderOf = { id: String? -> byId[id]?.effectiveGender ?: Gender.UNKNOWN }
            val me = people.firstOrNull { it.isMe }

            fun others(type: RelationshipType) =
                graph.neighbours(personId).filter { it.type == type }.mapNotNull { byId[it.toId] }.distinctBy { it.id }

            val partnerType = STANDING.firstOrNull { others(it).isNotEmpty() }
            val about = About(
                person = person,
                isMe = person.isMe,
                meIsKnown = me != null,
                parents = others(RelationshipType.CHILD_OF).sortedBy { it.effectiveGender != Gender.MAN },
                partner = partnerType?.let { others(it).first() },
                partnerType = partnerType,
                children = others(RelationshipType.PARENT_OF).sortedBy { it.birth.year ?: Int.MAX_VALUE },
            )
            if (me == null || person.isMe) return about

            val labels = ties.associate { (it.pairId to it.toId) to it.customLabel }
            val implied = impliedKin(graph, me.id).associateBy { it.personId }
            fun kinshipOf(id: String): Int? = implied[id]?.let { found ->
                found.kinship.label(genderOf(id), genderOf(parentLineOf(graph, me.id, found)), genderOf(found.throughId))
            }
            val steps = graph.shortestPath(me.id, personId).mapNotNull { edge ->
                byId[edge.toId]?.let { PathStep(it, edge.type, labels[edge.pairId to edge.toId].orEmpty()) }
            }.throughSiblings()
            val before = steps.getOrNull(steps.size - 2)
            return about.copy(
                kinship = kinshipOf(personId) ?: steps.singleOrNull()?.takeIf { it.type != RelationshipType.CUSTOM }?.label,
                steps = steps,
                throughKinship = before?.let { kinshipOf(it.person.id) ?: it.label.takeIf { _ -> steps.size == 2 } },
            )
        }

        /** How a couple stands, the ones that say most first; an ex is not who somebody is. */
        private val STANDING =
            listOf(RelationshipType.SPOUSE_OF, RelationshipType.PARTNER_OF, RelationshipType.FIANCE_OF, RelationshipType.WIDOWED_OF)
    }
}

/**
 * Up to a parent and down to their other child is a brother or a sister, said
 * the way people say it: "Mourad › Naïma (Sœur)", not by way of their father.
 */
fun List<PathStep>.throughSiblings(): List<PathStep> {
    val said = mutableListOf<PathStep>()
    for (step in this) {
        if (step.type == RelationshipType.PARENT_OF && said.lastOrNull()?.type == RelationshipType.CHILD_OF) {
            said[said.lastIndex] = step.copy(type = RelationshipType.SIBLING_OF)
        } else {
            said += step
        }
    }
    return said
}

/** "Your cousin", "Daughter of Leïla, your cousin", or null when there is nothing to say. */
@Composable
fun About.toYou(): String? {
    if (isMe) return stringResource(R.string.about_you)
    if (steps.isEmpty()) return null
    kinship?.let { return stringResource(R.string.about_your, stringResource(it).lowercase()) }
    val last = steps.last()
    val word = last.customLabel.ifBlank { stringResource(last.label) }
    val before = steps.getOrNull(steps.size - 2) ?: return word
    val said = phrase(R.string.about_through, word, before.person.firstName())
    return throughKinship?.let { stringResource(R.string.about_through_your, said, stringResource(it).lowercase()) } ?: said
}

/** "Daughter of Farid and Naïma. Married to Thomas. Children: Lina, Noé." */
@Composable
fun About.family(): String {
    val gender = person.effectiveGender
    val said = mutableListOf<String>()
    if (parents.isNotEmpty()) {
        said += childOf(person, parents)
    }
    partner?.let { other ->
        val lost = partnerType == RelationshipType.WIDOWED_OF ||
            (partnerType == RelationshipType.SPOUSE_OF && other.death.isKnown && !person.death.isKnown)
        said += phrase(
            when {
                lost -> gendered(gender, R.string.about_widowed, R.string.about_widowed_m, R.string.about_widowed_f)
                partnerType == RelationshipType.PARTNER_OF -> R.string.about_with
                partnerType == RelationshipType.FIANCE_OF -> gendered(gender, R.string.about_engaged, R.string.about_engaged_m, R.string.about_engaged_f)
                else -> gendered(gender, R.string.about_married, R.string.about_married_m, R.string.about_married_f)
            },
            other.firstName(),
        )
    }
    if (children.isNotEmpty()) {
        val names = children.take(MOST_CHILDREN).map { it.firstName() }.joinToString(stringResource(R.string.list_comma))
        val left = children.size - MOST_CHILDREN
        said += stringResource(R.string.about_children, if (left > 0) "$names +$left" else names)
    }
    return said.joinToString(". ")
}

private fun gendered(gender: Gender, neutral: Int, man: Int, woman: Int) = when (gender) {
    Gender.MAN -> man
    Gender.WOMAN -> woman
    Gender.UNKNOWN -> neutral
}

private const val MOST_CHILDREN = 5

/**
 * The answer to "who is this?", in words first. The way from one to the
 * other, person by person, is one tap underneath for whoever wants it.
 */
@Composable
fun AboutBlock(about: About, modifier: Modifier = Modifier) {
    var open by rememberSaveable(about.person.id) { mutableStateOf(false) }
    val canOpen = about.steps.size > 1
    Column(modifier = modifier.fillMaxWidth()) {
        val toYou = about.toYou()
        if (toYou != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (canOpen) Modifier.clickable(onClickLabel = stringResource(R.string.about_show_way)) { open = !open }.heightIn(min = 48.dp) else Modifier)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = toYou,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (canOpen) {
                    Icon(
                        if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            if (open) Way(about)
        } else if (about.meIsKnown) {
            Text(
                text = stringResource(R.string.connection_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        val family = about.family()
        if (family.isNotEmpty()) {
            Text(
                text = family,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp),
            )
        }
    }
}

/** "Vous › Mourad (Père) › Naïma (Sœur) › Leïla (Fille)". */
@Composable
private fun Way(about: About) {
    var line = stringResource(R.string.connection_you)
    for (step in about.steps) {
        val said = step.customLabel.ifBlank { stringResource(step.label) }
        line += " › " + stringResource(R.string.connection_step, step.person.firstName(), said)
    }
    Text(
        text = line,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
    )
}

/** "Daughter of Farid and Naïma". */
@Composable
fun childOf(person: PersonEntity, parents: List<PersonEntity>): String = phrase(
    gendered(person.effectiveGender, R.string.about_child_of, R.string.about_son_of, R.string.about_daughter_of),
    if (parents.size >= 2) {
        stringResource(R.string.occasion_pair, parents[0].firstName(), parents[1].firstName())
    } else {
        parents.first().firstName()
    },
)

/** "Married to Thomas". */
@Composable
fun marriedTo(person: PersonEntity, partner: PersonEntity): String = phrase(
    gendered(person.effectiveGender, R.string.about_married, R.string.about_married_m, R.string.about_married_f),
    partner.firstName(),
)

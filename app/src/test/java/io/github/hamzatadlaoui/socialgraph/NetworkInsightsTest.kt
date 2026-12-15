package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.graph.Edge
import io.github.hamzatadlaoui.socialgraph.graph.networkInsights
import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkInsightsTest {

    private fun tie(pair: String, from: String, to: String, type: RelationshipType) =
        listOf(Edge(pair, from, to, type), Edge(pair, to, from, type.inverse))

    private val edges =
        tie("1", "mum", "me", RelationshipType.PARENT_OF) +
            tie("2", "mum", "dad", RelationshipType.PARTNER_OF) +
            tie("3", "me", "ana", RelationshipType.FRIEND_OF) +
            tie("4", "x", "y", RelationshipType.KNOWS)

    private val ids = listOf("me", "mum", "dad", "ana", "x", "y", "loner")

    @Test
    fun `each tie counts once although it is stored twice`() {
        val insights = networkInsights(ids, edges)
        assertEquals(4, insights.ties)
        assertEquals(2, insights.familyTies)
        assertEquals(2, insights.otherTies)
    }

    @Test
    fun `people with no ties are listed and not counted as a cluster`() {
        val insights = networkInsights(ids, edges)
        assertEquals(listOf("loner"), insights.unconnected)
        assertEquals(2, insights.clusters)
        assertEquals(4, insights.largestCluster)
    }

    @Test
    fun `the hub is who has the most distinct neighbours`() {
        val top = networkInsights(ids, edges).mostConnected.first()
        assertEquals(2, top.ties)
        assertEquals("me", top.personId) // ties with "mum" first in id order would also be 2; "me" is listed first
    }

    @Test
    fun `parent and child are one kind of tie`() {
        val byType = networkInsights(ids, edges).tiesByType
        assertEquals(1, byType[RelationshipType.PARENT_OF])
        assertEquals(null, byType[RelationshipType.CHILD_OF])
    }

    @Test
    fun `ties to people who are not in the list are ignored`() {
        val insights = networkInsights(listOf("a"), tie("1", "a", "ghost", RelationshipType.KNOWS))
        assertEquals(0, insights.ties)
        assertEquals(listOf("a"), insights.unconnected)
    }
}

package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.model.RelationshipType
import io.github.hamzatadlaoui.socialgraph.model.TieCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TieCategoryTest {

    @Test
    fun `every stored kind falls under exactly one category`() {
        for (type in RelationshipType.entries) {
            assertEquals(type.name, 1, TieCategory.entries.count { type in it.kinds })
            assertTrue(type.name, type in TieCategory.of(type).kinds)
        }
    }

    @Test
    fun `picking a category alone records the plainest kind under it`() {
        assertEquals(RelationshipType.PARENT_OF, TieCategory.PARENT.default)
        assertEquals(RelationshipType.CHILD_OF, TieCategory.CHILD.default)
        assertEquals(RelationshipType.SIBLING_OF, TieCategory.SIBLING.default)
        assertEquals(RelationshipType.SPOUSE_OF, TieCategory.PARTNER.default)
        assertEquals(RelationshipType.FRIEND_OF, TieCategory.FRIEND.default)
        assertEquals(RelationshipType.COWORKER_OF, TieCategory.WORK.default)
        assertEquals(RelationshipType.CUSTOM, TieCategory.OTHER.default)
    }

    @Test
    fun `a twin is a sibling, and a widow or an ex was a partner`() {
        assertEquals(TieCategory.SIBLING, TieCategory.of(RelationshipType.TWIN_OF))
        assertEquals(TieCategory.PARTNER, TieCategory.of(RelationshipType.WIDOWED_OF))
        assertEquals(TieCategory.PARTNER, TieCategory.of(RelationshipType.EX_PARTNER_OF))
        assertEquals(TieCategory.PARTNER, TieCategory.of(RelationshipType.FIANCE_OF))
        assertEquals(TieCategory.FRIEND, TieCategory.of(RelationshipType.NEIGHBOUR_OF))
        assertEquals(TieCategory.WORK, TieCategory.of(RelationshipType.EMPLOYEE_OF))
    }

    @Test
    fun `only family ties ask whether it is a man or a woman`() {
        assertTrue(TieCategory.PARENT.isFamily)
        assertTrue(TieCategory.CHILD.isFamily)
        assertTrue(TieCategory.SIBLING.isFamily)
        assertTrue(TieCategory.PARTNER.isFamily)
        assertFalse(TieCategory.FRIEND.isFamily)
        assertFalse(TieCategory.WORK.isFamily)
        assertFalse(TieCategory.OTHER.isFamily)
    }
}

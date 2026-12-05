package com.hencalo.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FamilyModelsTest {

    @Test
    fun inviteCodeGenerate_hasValidLengthAndNoAmbiguousChars() {
        val code = FamilyInviteCodeHelper.generate(Random(42))
        assertEquals(FamilyInviteCodeHelper.CODE_LENGTH, code.length)
        assertTrue(FamilyInviteCodeHelper.isValidFormat(code))
        assertFalse(code.contains('0'))
        assertFalse(code.contains('O'))
        assertFalse(code.contains('1'))
        assertFalse(code.contains('I'))
        assertFalse(code.contains('L'))
    }

    @Test
    fun inviteCodeNormalize_stripsWhitespaceAndPunctuation() {
        assertEquals("HN4K8P", FamilyInviteCodeHelper.normalize("  hn4k-8p "))
        assertTrue(FamilyInviteCodeHelper.isValidFormat("hn4k-8p"))
        assertFalse(FamilyInviteCodeHelper.isValidFormat("ab"))
    }

    @Test
    fun familyGroupState_filtersOtherMembersAndOwnerCorrectly() {
        val state = FamilyGroupState(
            familyId = "HN4K8P",
            familyName = "Nhà Henry",
            createdByUid = "uid_1",
            currentUid = "uid_1",
            members = listOf(
                FamilyMember(uid = "uid_1", name = "Henry", weightKg = 68.0, role = "OWNER"),
                FamilyMember(uid = "uid_2", name = "Linh", weightKg = 52.0, role = "MEMBER"),
                FamilyMember(uid = "uid_3", name = "Minh", weightKg = 60.0, role = "MEMBER"),
            ),
        )
        assertTrue(state.isInFamily)
        assertTrue(state.isCurrentUserOwner)
        assertEquals(2, state.otherMembers.size)
        assertEquals(listOf("uid_2", "uid_3"), state.otherMembers.map { it.uid })
    }
}

package com.example

import com.example.data.model.ActionType
import com.example.data.model.CheckResultCode
import com.example.data.model.GameAction
import com.example.data.model.MafiaRole
import com.example.data.model.RoomPlayer
import com.example.data.model.WinnerTeam
import com.example.game.MafiaEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MafiaEngineTest {

    private fun makePlayers(count: Int): List<RoomPlayer> =
        (1..count).map { i ->
            RoomPlayer(id = "u$i", userId = "u$i", displayName = "Player $i", seatNumber = i.toLong(), alive = true)
        }

    @Test
    fun dealRoles_alwaysIncludesCoreRoles() {
        val ids = (1..8).map { "u$it" }
        val roles = MafiaEngine.dealRoles(ids, includeManiac = true, includeLover = true, random = Random(42))
        assertEquals(8, roles.size)
        assertTrue(roles.values.contains(MafiaRole.DON))
        assertTrue(roles.values.contains(MafiaRole.MAFIA))
        assertTrue(roles.values.contains(MafiaRole.COMMISSAR))
        assertTrue(roles.values.contains(MafiaRole.DOCTOR))
        assertTrue(roles.values.contains(MafiaRole.MANIAC))
        assertTrue(roles.values.contains(MafiaRole.LOVER))
    }

    @Test
    fun resolveNight_donAppearsInnocentToCommissar_andDoctorSavesTarget() {
        val players = makePlayers(5)
        val roles = mapOf(
            "u1" to MafiaRole.DON,
            "u2" to MafiaRole.COMMISSAR,
            "u3" to MafiaRole.DOCTOR,
            "u4" to MafiaRole.CITIZEN,
            "u5" to MafiaRole.MAFIA,
        )
        val actions = listOf(
            GameAction(actorId = "u1", targetId = "u4", actionType = ActionType.MAFIA_KILL.name, roundNumber = 1L),
            GameAction(actorId = "u3", targetId = "u4", actionType = ActionType.DOCTOR_HEAL.name, roundNumber = 1L),
            GameAction(actorId = "u2", targetId = "u1", actionType = ActionType.COMMISSAR_CHECK.name, roundNumber = 1L),
            GameAction(actorId = "u1", targetId = "u2", actionType = ActionType.DON_CHECK.name, roundNumber = 1L),
        )

        val res = MafiaEngine.resolveNight(players, roles, actions)
        assertNull(res.eliminatedId)
        assertTrue(res.savedByDoctor)

        val commVerdict = res.investigationVerdicts.first { it.recipientId == "u2" }
        assertEquals(CheckResultCode.INNOCENT, commVerdict.resultCode)

        val donVerdict = res.investigationVerdicts.first { it.recipientId == "u1" }
        assertEquals(CheckResultCode.COMMISSAR, donVerdict.resultCode)
    }

    @Test
    fun resolveVoting_tieEliminatesNobody() {
        val players = makePlayers(4)
        val roles = mapOf(
            "u1" to MafiaRole.DON,
            "u2" to MafiaRole.COMMISSAR,
            "u3" to MafiaRole.DOCTOR,
            "u4" to MafiaRole.CITIZEN,
        )
        val actions = listOf(
            GameAction(actorId = "u1", targetId = "u2", actionType = ActionType.VOTE.name, roundNumber = 1L),
            GameAction(actorId = "u2", targetId = "u1", actionType = ActionType.VOTE.name, roundNumber = 1L),
        )
        val res = MafiaEngine.resolveVoting(players, roles, actions)
        assertTrue(res.isTie)
        assertNull(res.eliminatedId)
    }

    @Test
    fun checkWinner_detectsCitizensMafiaAndManiac() {
        val roles = mapOf(
            "u1" to MafiaRole.DON,
            "u2" to MafiaRole.COMMISSAR,
            "u3" to MafiaRole.DOCTOR,
            "u4" to MafiaRole.MANIAC,
        )
        assertEquals(WinnerTeam.CITIZENS, MafiaEngine.checkWinner(setOf("u2", "u3"), roles))
        assertEquals(WinnerTeam.MAFIA, MafiaEngine.checkWinner(setOf("u1", "u2"), roles))
        assertEquals(WinnerTeam.MANIAC, MafiaEngine.checkWinner(setOf("u4", "u2"), roles))
        assertEquals(WinnerTeam.NONE, MafiaEngine.checkWinner(setOf("u1", "u2", "u3"), roles))
    }
}

package companion.ui

import companion.core.ReplyMotion
import kotlin.test.Test
import kotlin.test.assertEquals

class AvatarStateTest {
    @Test fun focusGesturesRespectPauseAndTouchDoesNotReplaceTheTimerCue() {
        for (stage in FocusStage.entries) {
            assertEquals(stage !in listOf(FocusStage.READY, FocusStage.PAUSED, FocusStage.COMPLETE), stage.running())
            assertEquals(ReplyMotion.WAVE, touchState(Reaction.NOD, 1, stage).motion)
            for (part in AvatarPart.entries) {
                val reaction = Touch(part, true).reaction
                assertEquals(stage.name, touchState(reaction, 1, stage).cue)
            }
        }
        assertEquals(false, (null as FocusStage?).running())
    }

    @Test fun vectorHitZonesFollowTheSharedViewport() {
        assertEquals(AvatarPart.FACE, vectorPart(150, 110))
        assertEquals(AvatarPart.SHOULDER, vectorPart(177, 163))
        assertEquals(AvatarPart.HAIR, vectorPart(223, 216))
        assertEquals(AvatarPart.CHEST, vectorPart(150, 193))
        assertEquals(AvatarPart.BELLY, vectorPart(150, 220))
        assertEquals(AvatarPart.ARM, vectorPart(104, 232))
        assertEquals(AvatarPart.ARM, vectorPart(196, 232))
        assertEquals(AvatarPart.HAND, vectorPart(90, 247))
        assertEquals(AvatarPart.LEG, vectorPart(130, 300))
        assertEquals(AvatarPart.FOOT, vectorPart(130, 334))
    }

    @Test fun focusControlsBothRenderersAndKeepsTheMotionCue() {
        assertEquals(AvatarState(cue = "THINKING"), waitingAvatar(null, false, true))
        for (thinking in listOf(true, false)) {
            assertEquals(AvatarState(), waitingAvatar(null, true, thinking))
            assertEquals("START", waitingAvatar(FocusStage.START, true, thinking).cue)
        }
        for (part in AvatarPart.entries) for (stroke in listOf(false, true)) {
            val state = touchState(Touch(part, stroke).reaction, 1, null)
            assertEquals(false, state.expression in listOf(Reaction.SHY, Reaction.CONCERN))
        }
        assertEquals(AvatarState(Reaction.DELIGHT, "COMPLETE"), avatarState(FocusStage.COMPLETE, Reaction.IDLE))
        assertEquals(AvatarState(Reaction.CURIOUS, "FINAL_MINUTE"), avatarState(FocusStage.FINAL_MINUTE, Reaction.NOD))
        assertEquals(AvatarState(Reaction.IDLE, "START"), avatarState(FocusStage.START, Reaction.SHY))
    }
}

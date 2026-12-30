package com.aqua_ix.youbimiku

import companion.ui.Reaction
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionTest {
    @Test fun eachReactionHasItsOwnFace() {
        val faces = Reaction.entries.flatMap { listOf(it.face, it.lenFace) }
        assertEquals(faces.size, faces.distinct().size)
    }

    @Test fun everyReplyExpressionHasAFace() {
        for (expression in companion.core.ReplyExpression.entries) {
            Reaction.valueOf(expression.name).face
        }
    }
}

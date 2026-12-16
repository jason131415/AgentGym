package com.jason.agentgym.data.practice

import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.domain.model.QuestionSnapshotCodec

/** Unknown legacy sessions retain history, but must not trap the current practice entry. */
object SessionSnapshotPolicy {
    fun canResume(session: PracticeSessionEntity, activeKeys: Set<String>? = null): Boolean {
        val current = StringListCodec.decode(session.questionIdsJson).getOrNull(session.currentQuestionIndex) ?: return false
        val snapshot = QuestionSnapshotCodec.decodeList(session.questionSnapshotsJson).firstOrNull { it.question.questionId == current } ?: return false
        return activeKeys == null || snapshot.question.assessmentKey in activeKeys
    }
}

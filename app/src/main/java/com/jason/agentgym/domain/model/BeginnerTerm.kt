package com.jason.agentgym.domain.model

/**
 * One glossary term of the beginner pilot course (AG-BEG-02).
 *
 * Terms ship as a bundled asset (content/beginner/beginner-terms.json) and are
 * loaded into memory by [com.jason.agentgym.data.beginner.BeginnerTermsRepository];
 * they are static teaching content, not user data.
 */
data class BeginnerTerm(
    val id: String,
    val term: String,
    val en: String,
    val definition: String,
    val knowledgePointId: String,
    val knowledgePointTitle: String,
)

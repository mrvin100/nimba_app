package com.nimba.analysissheet.internal

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue

/** Reads the analyst's answers out of the observations section's content (`{"reponses":{"<id>":"…"}}`). */
internal object FaObservationAnswers {
    private data class Content(
        val reponses: Map<String, String?> = emptyMap(),
    )

    fun parse(
        objectMapper: ObjectMapper,
        json: String?,
    ): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching { objectMapper.readValue<Content>(json) }
            .getOrNull()
            ?.reponses
            .orEmpty()
            .mapNotNull { (id, text) -> text?.takeIf { it.isNotBlank() }?.let { id to it } }
            .toMap()
    }
}

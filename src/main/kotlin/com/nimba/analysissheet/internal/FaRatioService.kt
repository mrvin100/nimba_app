package com.nimba.analysissheet.internal

import com.nimba.analysissheet.FaRatio
import com.nimba.analysissheet.FaRatioInfo
import com.nimba.analysissheet.FaSectionKey
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * The ratio synthesis of a case's FA and the norms it is judged against: the
 * bank's usual thresholds, overridden per ratio by an admin, and frozen on a
 * sheet when it is published so a later change of norm never rewrites a
 * published FA.
 */
@Service
class FaRatioService(
    private val norms: FaRatioNormRepository,
    private val sheets: AnalysisSheetRepository,
    private val sections: AnalysisSheetSectionRepository,
    private val objectMapper: ObjectMapper,
) {
    private val calculator = FaRatioCalculator(objectMapper)

    /** The thresholds in force today, one per ratio. */
    @Transactional(readOnly = true)
    fun currentThresholds(): Map<FaRatio, BigDecimal> {
        val overrides = norms.findAll().associate { it.ratio to it.threshold }
        return FaRatio.entries.associateWith { overrides[it] ?: it.defaultThreshold }
    }

    @Transactional
    fun updateThresholds(thresholds: Map<FaRatio, BigDecimal>): Map<FaRatio, BigDecimal> {
        thresholds.forEach { (ratio, threshold) ->
            val norm = norms.findById(ratio).orElse(null)
            if (norm == null) {
                norms.save(FaRatioNorm(ratio, threshold))
            } else {
                norm.threshold = threshold
                norm.updatedAt = Instant.now()
            }
        }
        return currentThresholds()
    }

    /** The ratios of a case's FA, with the norms frozen at publication when it is published. */
    @Transactional(readOnly = true)
    fun ratiosFor(creditCaseId: UUID): List<FaRatioInfo> {
        val sheet = sheets.findByCreditCaseId(creditCaseId)
        val stored = sheet?.id?.let { id -> sections.findByAnalysisSheetId(id).associateBy { it.sectionKey } }.orEmpty()
        return calculator.compute(
            stored[FaSectionKey.PILIER1_BILAN]?.contentJson,
            stored[FaSectionKey.PILIER1_COMPTE_RESULTAT]?.contentJson,
            sheet?.ratioNormsJson?.let { frozen(it) } ?: currentThresholds(),
        )
    }

    /** The JSON a sheet stores at publication: today's thresholds. */
    fun snapshot(): String = objectMapper.writeValueAsString(currentThresholds().mapKeys { it.key.name })

    private fun frozen(json: String): Map<FaRatio, BigDecimal> =
        runCatching { objectMapper.readValue<Map<String, BigDecimal>>(json) }
            .getOrDefault(emptyMap())
            .mapNotNull { (code, value) -> FaRatio.entries.find { it.name == code }?.let { it to value } }
            .toMap()
}

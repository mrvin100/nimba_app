package com.nimba.analysissheet.internal

import com.nimba.analysissheet.FaRatio
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal

/**
 * The norms of the FA's ratio synthesis, platform-admin only (the admin
 * rule): the bank's usual values by default, overridable per ratio. A change
 * applies to every FA computed afterwards; a published FA keeps its own.
 */
@RestController
@RequestMapping("/admin/fa-ratio-norms")
class FaRatioNormController(
    private val ratios: FaRatioService,
) {
    @GetMapping
    fun list(): List<FaRatioNormResponse> = ratios.currentThresholds().toResponse()

    @PutMapping
    fun update(
        @Valid @RequestBody request: FaRatioNormsRequest,
    ): List<FaRatioNormResponse> = ratios.updateThresholds(request.thresholds).toResponse()

    private fun Map<FaRatio, BigDecimal>.toResponse(): List<FaRatioNormResponse> =
        FaRatio.entries.map { ratio ->
            FaRatioNormResponse(ratio, ratio.designation, ratio.comparator, ratio.defaultThreshold, getValue(ratio))
        }
}

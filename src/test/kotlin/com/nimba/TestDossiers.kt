package com.nimba

import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.UpdateConditionsDeBanqueCommand
import com.nimba.guarantee.CreateGuaranteeCommand
import com.nimba.guarantee.GuaranteeKind
import com.nimba.guarantee.GuaranteeModuleApi
import java.math.BigDecimal
import java.util.UUID

/**
 * Fills what the completeness check asks for beyond the FA and the schedule: an
 * interest rate in the conditions de banque and one guarantee. Leaves anything a
 * test already captured untouched, so its own values still drive its assertions.
 */
fun completeForSubmission(
    creditCases: CreditCaseModuleApi,
    guarantees: GuaranteeModuleApi,
    creditCaseId: UUID,
    driId: UUID,
) {
    if (creditCases.findById(creditCaseId)?.conditionsDeBanque?.tauxInteretPct == null) {
        creditCases.updateConditionsDeBanque(creditCaseId, UpdateConditionsDeBanqueCommand(tauxInteretPct = BigDecimal("9.5")))
    }
    if (guarantees.listByCase(creditCaseId).isEmpty()) {
        guarantees.create(CreateGuaranteeCommand(creditCaseId, GuaranteeKind.DETENUE, "Nantissement du matériel", driId))
    }
}

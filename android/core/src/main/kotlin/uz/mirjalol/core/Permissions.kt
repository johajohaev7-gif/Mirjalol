package uz.mirjalol.core

/** Amal xavf darajasi (arxitektura hujjatidagi jadval bilan bir xil). */
enum class RiskLevel { READ, LOCAL_WRITE, EXTERNAL_CHANGE, CRITICAL }

enum class ConfirmationRule { NONE, LOG_ONLY, CONFIRM_ONCE, CONFIRM_WITH_AUTH }

data class ActionRequest(
    val toolId: String,
    val risk: RiskLevel,
    val summary: String,
)

sealed interface PermissionDecision {
    data object Allowed : PermissionDecision
    data class NeedsConfirmation(val rule: ConfirmationRule, val summary: String) : PermissionDecision
}

/**
 * Har bir vosita chaqiruvidan oldin ishlaydi. Moliyaviy, xarid, real savdo va
 * qaytarib bo'lmaydigan amallar hech qachon tasdiqsiz o'tmaydi.
 */
object PermissionPolicy {
    fun ruleFor(risk: RiskLevel): ConfirmationRule = when (risk) {
        RiskLevel.READ -> ConfirmationRule.NONE
        RiskLevel.LOCAL_WRITE -> ConfirmationRule.LOG_ONLY
        RiskLevel.EXTERNAL_CHANGE -> ConfirmationRule.CONFIRM_ONCE
        RiskLevel.CRITICAL -> ConfirmationRule.CONFIRM_WITH_AUTH
    }

    fun evaluate(request: ActionRequest): PermissionDecision {
        val rule = ruleFor(request.risk)
        return if (rule == ConfirmationRule.NONE || rule == ConfirmationRule.LOG_ONLY) {
            PermissionDecision.Allowed
        } else {
            PermissionDecision.NeedsConfirmation(rule, request.summary)
        }
    }
}

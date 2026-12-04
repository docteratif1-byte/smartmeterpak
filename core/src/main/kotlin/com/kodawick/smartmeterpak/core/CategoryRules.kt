package com.kodawick.smartmeterpak.core

/** What the consumer's last bill printed (asked once when a meter is added). */
enum class PrintedStatus { PROTECTED, UNPROTECTED, LIFELINE, NOT_SURE }

enum class CategoryReason {
    /** This month's units are above the protected limit. */
    OVER_LIMIT_THIS_MONTH,
    /** One of the last six months was above the limit. */
    OVER_LIMIT_RECENTLY,
    /** Six recorded months all within the limit. */
    SIX_MONTHS_WITHIN_LIMIT,
    /** Not enough recorded months, so the status printed on the bill is used. */
    FROM_BILL,
    /** Not enough history and the user was not sure: the higher (unprotected) rates are assumed. */
    ASSUMED,
    /** Lifeline consumer within the lifeline limits. */
    LIFELINE_LIMITS,
    /** Gas: last winter's (Nov–Feb) average was within the protected limit. */
    GAS_WINTER_WITHIN,
    /** Gas: last winter's average was above the protected limit. */
    GAS_WINTER_ABOVE,
    /** Gas: protected consumer, but this month is above 0.9 hm³, so it is billed at non-protected rates. */
    GAS_OVER_LIMIT_THIS_MONTH,
}

data class CategoryDecision(
    val tier: Tier,
    val reason: CategoryReason,
    /** For OVER_LIMIT_RECENTLY: months under the limit still needed before protected rates return. */
    val monthsUntilProtected: Int = 0,
)

/**
 * Protected / un-protected status per NEPRA's schedule: a home is protected when it used 200 units
 * or less in each of the last six months. One month above 200 makes the next six bills un-protected.
 */
object CategoryRules {

    /**
     * @param history completed months, most recent first (the current month is not included).
     */
    fun resolve(
        res: Residential,
        printed: PrintedStatus,
        history: List<Int>,
        units: Int,
        loadKw: Double,
    ): CategoryDecision {
        val months = res.protectedHistoryMonths
        val limit = res.protectedMaxUnits
        val recent = history.take(months)

        // This bill plus the next six are then billed un-protected.
        if (units > limit) return CategoryDecision(Tier.UNPROTECTED, CategoryReason.OVER_LIMIT_THIS_MONTH, months + 1)

        val lastOver = recent.indexOfFirst { it > limit }
        if (lastOver >= 0) {
            // lastOver = 0 means last month: this bill and the next five stay un-protected.
            return CategoryDecision(Tier.UNPROTECTED, CategoryReason.OVER_LIMIT_RECENTLY, months - lastOver)
        }

        val lifelineOk = printed == PrintedStatus.LIFELINE && units <= res.lifelineMaxUnits && loadKw <= res.lifelineMaxLoadKw
        if (lifelineOk) return CategoryDecision(Tier.LIFELINE, CategoryReason.LIFELINE_LIMITS)

        if (recent.size >= months) return CategoryDecision(Tier.PROTECTED, CategoryReason.SIX_MONTHS_WITHIN_LIMIT)

        return when (printed) {
            PrintedStatus.PROTECTED, PrintedStatus.LIFELINE -> CategoryDecision(Tier.PROTECTED, CategoryReason.FROM_BILL)
            PrintedStatus.UNPROTECTED -> {
                // Bill said un-protected: it stays so until six clean months are on record.
                CategoryDecision(Tier.UNPROTECTED, CategoryReason.FROM_BILL, months - recent.size)
            }
            PrintedStatus.NOT_SURE -> CategoryDecision(Tier.UNPROTECTED, CategoryReason.ASSUMED)
        }
    }
}

package com.kodawick.smartmeterpak.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object Projection {
    /**
     * Straight-line projection of units for a full billing cycle.
     * @param daysElapsed days between the last bill reading and the latest reading.
     */
    fun project(unitsSoFar: Int, daysElapsed: Double, cycleDays: Double): Int {
        if (unitsSoFar <= 0) return max(unitsSoFar, 0)
        if (daysElapsed < 0.5) return unitsSoFar
        if (daysElapsed >= cycleDays) return unitsSoFar
        return max(unitsSoFar, ceil(unitsSoFar * cycleDays / daysElapsed - 1e-9).toInt())
    }
}

/** A point where one more unit costs much more than the units before it (a slab or category change). */
data class CostJump(
    /** First unit count that is billed at the costlier rate. */
    val atUnits: Int,
    /** Bill at [atUnits] minus bill at atUnits - 1, beyond a normal unit's cost. */
    val extraCost: Double,
    val tierBefore: Tier,
    val tierAfter: Tier,
) {
    val losesProtected: Boolean get() = tierBefore == Tier.PROTECTED && tierAfter == Tier.UNPROTECTED
    val losesLifeline: Boolean get() = tierBefore == Tier.LIFELINE && tierAfter != Tier.LIFELINE
    val losesGasProtected: Boolean get() = tierBefore == Tier.GAS_PROTECTED && tierAfter == Tier.GAS_NON_PROTECTED
}

enum class AlertLevel { NONE, NEAR, WILL_CROSS }

data class SlabAlert(
    val level: AlertLevel,
    val jump: CostJump?,
    /** Units that can still be used this cycle without reaching the jump. */
    val unitsLeft: Int?,
    /** Units per day allowed for the remaining days to stay under the jump. */
    val dailyBudget: Double?,
)

/** Everything the app shows for one meter's current cycle. */
data class Forecast(
    val unitsSoFar: Int,
    val projectedUnits: Int,
    val daysElapsed: Double,
    val daysLeft: Double,
    /** Category for the projected month's units (what the coming bill will use). */
    val category: CategoryDecision,
    /** Category for the units used so far. */
    val categoryNow: CategoryDecision,
    val projectedBill: BillEstimate,
    val billSoFar: BillEstimate,
    val alert: SlabAlert,
)

data class ForecastInput(
    val conn: Connection,
    val printed: PrintedStatus,
    /** Completed months' units, most recent first. */
    val history: List<Int>,
    val offPeakSoFar: Int,
    val peakSoFar: Int = 0,
    val daysElapsed: Double,
    val cycleDays: Double = 30.0,
    val adjustments: Adjustments,
    /** Gas: protected consumer by last winter's average (null = not known, use [printed]). */
    val gasProtected: Boolean? = null,
)

class Forecaster(private val tariff: Tariff) {
    private val calc = BillCalculator(tariff)

    fun billFor(input: ForecastInput, usage: Usage): Pair<CategoryDecision, BillEstimate> {
        if (input.conn.utility == Utility.GAS) {
            val protectedConsumer = input.gasProtected ?: (input.printed == PrintedStatus.PROTECTED)
            val est = calc.estimate(input.conn, usage, if (protectedConsumer) Tier.GAS_PROTECTED else Tier.GAS_NON_PROTECTED, input.adjustments)
            val reason = when {
                protectedConsumer && est.tier == Tier.GAS_NON_PROTECTED -> CategoryReason.GAS_OVER_LIMIT_THIS_MONTH
                input.gasProtected == true -> CategoryReason.GAS_WINTER_WITHIN
                input.gasProtected == false -> CategoryReason.GAS_WINTER_ABOVE
                input.printed == PrintedStatus.NOT_SURE -> CategoryReason.ASSUMED
                else -> CategoryReason.FROM_BILL
            }
            return CategoryDecision(est.tier, reason) to est
        }
        val decision = CategoryRules.resolve(tariff.residential, input.printed, input.history, usage.total, input.conn.loadKw)
        return decision to calc.estimate(input.conn, usage, decision.tier, input.adjustments)
    }

    fun forecast(input: ForecastInput): Forecast {
        val soFar = input.offPeakSoFar + input.peakSoFar
        val projected = Projection.project(soFar, input.daysElapsed, input.cycleDays)
        val projUsage = scaleUsage(input.offPeakSoFar, input.peakSoFar, projected)
        val (decision, projectedBill) = billFor(input, projUsage)
        val (decisionNow, soFarBill) = billFor(input, Usage(input.offPeakSoFar, input.peakSoFar))

        val daysLeft = max(input.cycleDays - input.daysElapsed, 0.0)
        var jump = nextJump(input, soFar)
        if (input.conn.utility == Utility.GAS) {
            // Gas has small steps at every slab and two big ones (losing protected rates, the higher fixed charge):
            // warn about the costliest step this month reaches or comes near.
            var j = jump
            var guard = 0
            while (j != null && guard++ < 12) {
                val margin = max(10, (j.atUnits * 0.08).roundToInt())
                if (j.atUnits > projected + margin) break
                if (jump == null || j.extraCost > jump.extraCost) jump = j
                j = nextJump(input, j.atUnits)
            }
        }
        val alert = alertFor(soFar, projected, daysLeft, jump)
        return Forecast(soFar, projected, input.daysElapsed, daysLeft, decision, decisionNow, projectedBill, soFarBill, alert)
    }

    private fun scaleUsage(off: Int, peak: Int, total: Int): Usage {
        val now = off + peak
        if (now <= 0 || peak == 0) return Usage(total, 0)
        val p = (peak.toDouble() * total / now).roundToInt()
        return Usage(total - p, p)
    }

    /** Scans upward from [from] units for the next unit where the bill jumps. */
    fun nextJump(input: ForecastInput, from: Int, maxScan: Int = 1500): CostJump? {
        val peakShare = if (input.offPeakSoFar + input.peakSoFar > 0) input.peakSoFar.toDouble() / (input.offPeakSoFar + input.peakSoFar) else 0.0
        val cache = HashMap<Int, Pair<Tier, Double>>()
        fun bill(u: Int): Pair<Tier, Double> = cache.getOrPut(u) {
            val p = (u * peakShare).roundToInt()
            val (_, est) = billFor(input, Usage(u - p, p))
            est.tier to est.exactTotal
        }
        val start = max(from, 0)
        var minStep = Double.MAX_VALUE
        for (k in 1..5) minStep = min(minStep, bill(start + k).second - bill(start + k - 1).second)
        if (minStep < 0) minStep = 0.0
        for (u in start + 1..start + maxScan) {
            val step = bill(u).second - bill(u - 1).second
            if (step > minStep * 2 + 40) {
                return CostJump(u, step - minStep, bill(u - 1).first, bill(u).first)
            }
        }
        return null
    }

    private fun alertFor(soFar: Int, projected: Int, daysLeft: Double, jump: CostJump?): SlabAlert {
        if (jump == null) return SlabAlert(AlertLevel.NONE, null, null, null)
        val left = jump.atUnits - 1 - soFar
        val budget = if (daysLeft >= 1) left / daysLeft else null
        val nearMargin = max(10, (jump.atUnits * 0.08).roundToInt())
        val level = when {
            projected >= jump.atUnits -> AlertLevel.WILL_CROSS
            projected >= jump.atUnits - nearMargin -> AlertLevel.NEAR
            else -> AlertLevel.NONE
        }
        return SlabAlert(level, jump, left, budget)
    }
}

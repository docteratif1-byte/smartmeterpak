package com.kodawick.smartmeterpak.core

import kotlin.math.max
import kotlin.math.roundToLong

enum class ConsumerType { HOME, SHOP, INDUSTRY }

/** The tariff row a bill is worked out on. */
enum class Tier {
    LIFELINE, PROTECTED, UNPROTECTED, HOME_TOU, SHOP_SMALL, SHOP_LARGE, SHOP_TOU, IND_B1, IND_B1_TOU, IND_B2, IND_B2_TOU, IND_B3_TOU,
    /** Gas: protected domestic rates (winter average and this month within 0.9 hm³). */
    GAS_PROTECTED,
    GAS_NON_PROTECTED,
}

data class Connection(
    val type: ConsumerType = ConsumerType.HOME,
    /** Gas connections are billed by [GasCalculator]; only [gcv] of the fields below matters for them. */
    val utility: Utility = Utility.ELECTRICITY,
    /** Gas: gross calorific value from the bill; 0 = the company's usual value. */
    val gcv: Double = 0.0,
    val loadKw: Double = 1.0,
    val threePhase: Boolean = false,
    /** Meter with separate peak and off-peak registers (required from 5 kW). */
    val timeOfUse: Boolean = false,
    /** On FBR's Active Taxpayer List. */
    val filer: Boolean = false,
    /** Has a sales-tax registration (shops). */
    val salesTaxRegistered: Boolean = false,
    /** Bill carries the 1.5% provincial electricity duty. */
    val electricityDuty: Boolean = false,
    /** Meter rent or other fixed monthly DISCO charge printed on the bill. */
    val meterRent: Double = 0.0,
)

/** Units in a billing month. For time-of-use meters [offPeak] and [peak] are separate; otherwise all units go in [offPeak]. */
data class Usage(val offPeak: Int, val peak: Int = 0) {
    val total: Int get() = offPeak + peak
}

/** Per-unit adjustments in Rs/kWh. [fpaUnits] = units of the month the fuel adjustment refers to (null = this bill's units). */
data class Adjustments(val fpaPerUnit: Double, val qtaPerUnit: Double, val fpaUnits: Int? = null) {
    companion object {
        fun bundled(t: Tariff) = Adjustments(t.fpa.perUnit, t.qta.perUnit)
    }
}

enum class LineCode {
    ENERGY, ENERGY_OFF_PEAK, ENERGY_PEAK, MINIMUM_CHARGE, FIXED, FC_SURCHARGE, QTA, FPA, METER_RENT,
    ELECTRICITY_DUTY, GST, ED_ON_FPA, GST_ON_FPA, FURTHER_TAX, EXTRA_TAX, INCOME_TAX,
    /** Gas used, in MMBTU at the slab rate. */
    GAS,
    /** Monthly fixed charge on gas. */
    GAS_FIXED,
}

/** One printed line. [units]/[rate] explain how it was worked out where that applies. */
data class BillLine(val code: LineCode, val amount: Double, val units: Double? = null, val rate: Double? = null)

data class BillEstimate(
    val tier: Tier,
    val units: Int,
    /** Slab the units land in (null for flat/TOU tariffs). */
    val slab: Slab?,
    val slabLower: Int,
    /** Energy lines (one per rate used). */
    val energyLines: List<BillLine>,
    /** Every other line in bill order. */
    val chargeLines: List<BillLine>,
    val taxLines: List<BillLine>,
    val electricityCharges: Double,
    val governmentCharges: Double,
    /** Unrounded total, for comparisons. */
    val exactTotal: Double,
) {
    val total: Long get() = exactTotal.roundToLong()
    val allLines: List<BillLine> get() = energyLines + chargeLines + taxLines
    fun amount(code: LineCode): Double = allLines.filter { it.code == code }.sumOf { it.amount }
    val averagePerUnit: Double get() = if (units > 0) exactTotal / units else 0.0

    /** Amount payable after the due date: total plus the late payment surcharge on it. */
    fun afterDueDate(lps: LateSurcharge, daysLate: Int = lps.graceDays + 1): Double {
        if (daysLate <= 0) return exactTotal
        val rate = if (daysLate <= lps.graceDays) lps.withinGrace else lps.afterGrace
        return exactTotal * (1 + rate)
    }
}

/**
 * Works out an estimated bill from NEPRA's uniform schedule (S.R.O. 279(I)/2026) plus surcharges and taxes.
 * Mirrors how DISCO bills are printed: GST lines are rounded to whole rupees, the fuel adjustment carries its own duty and GST.
 */
class BillCalculator(val tariff: Tariff) {

    fun tierFor(conn: Connection, domestic: Tier): Tier = when (conn.type) {
        ConsumerType.HOME -> if (conn.timeOfUse) Tier.HOME_TOU else domestic
        ConsumerType.SHOP -> when {
            conn.timeOfUse -> Tier.SHOP_TOU
            conn.loadKw >= tariff.commercial.smallMaxLoadKw -> Tier.SHOP_LARGE
            else -> Tier.SHOP_SMALL
        }
        ConsumerType.INDUSTRY -> {
            val ind = tariff.industrial
            when {
                conn.loadKw > ind.b2MaxLoadKw -> Tier.IND_B3_TOU
                conn.loadKw > ind.b1MaxLoadKw -> if (conn.timeOfUse) Tier.IND_B2_TOU else Tier.IND_B2
                else -> if (conn.timeOfUse) Tier.IND_B1_TOU else Tier.IND_B1
            }
        }
    }

    /**
     * @param domesticTier for homes on normal meters: LIFELINE, PROTECTED or UNPROTECTED (see [CategoryRules]).
     *                     Ignored for shops and time-of-use meters.
     */
    fun estimate(conn: Connection, usage: Usage, domesticTier: Tier, adj: Adjustments): BillEstimate {
        if (conn.utility == Utility.GAS) return GasCalculator(tariff).estimate(conn, usage.total, domesticTier == Tier.GAS_PROTECTED)
        val tier = tierFor(conn, domesticTier)
        val u = usage.total
        val res = tariff.residential
        val com = tariff.commercial
        val load = max(conn.loadKw, 0.0)

        val energy = ArrayList<BillLine>()
        var fixed = 0.0
        // kW the fixed charge is billed on and its rate, for the printed explanation (null = flat per connection).
        var fixedKw: Double? = null
        var fixedRate: Double? = null
        var slab: Slab? = null
        var slabLower = 0
        var minTopUp = 0.0

        when (tier) {
            Tier.LIFELINE -> {
                val (s, lower) = landing(res.lifelineSlabs, u)
                slab = s; slabLower = lower
                energy += BillLine(LineCode.ENERGY, u * s.rate, u.toDouble(), s.rate)
                val min = if (conn.threePhase) res.minChargeThreePhase else res.minChargeSinglePhase
                val e = u * s.rate
                if (e < min) minTopUp = min - e
            }
            Tier.PROTECTED -> {
                val slabs = res.protectedSlabs
                val idx = landingIndex(slabs, u)
                val s = slabs[idx]
                slab = s
                slabLower = if (idx == 0) 0 else slabs[idx - 1].upTo!!
                if (idx == 0) {
                    energy += BillLine(LineCode.ENERGY, u * s.rate, u.toDouble(), s.rate)
                } else {
                    // Benefit of one previous slab: units up to the previous limit at the previous slab's rate.
                    val prev = slabs[idx - 1]
                    val prevUnits = prev.upTo!!
                    energy += BillLine(LineCode.ENERGY, prevUnits * prev.rate, prevUnits.toDouble(), prev.rate)
                    energy += BillLine(LineCode.ENERGY, (u - prevUnits) * s.rate, (u - prevUnits).toDouble(), s.rate)
                }
                fixed = s.fixedPerKw * load
                fixedKw = load; fixedRate = s.fixedPerKw
            }
            Tier.UNPROTECTED -> {
                val (s, lower) = landing(res.unprotectedSlabs, u)
                slab = s; slabLower = lower
                energy += BillLine(LineCode.ENERGY, u * s.rate, u.toDouble(), s.rate)
                fixed = s.fixedPerKw * load
                fixedKw = load; fixedRate = s.fixedPerKw
            }
            Tier.HOME_TOU -> {
                energy += BillLine(LineCode.ENERGY_PEAK, usage.peak * res.tou.peakRate, usage.peak.toDouble(), res.tou.peakRate)
                energy += BillLine(LineCode.ENERGY_OFF_PEAK, usage.offPeak * res.tou.offPeakRate, usage.offPeak.toDouble(), res.tou.offPeakRate)
                fixedKw = load * res.tou.fixedLoadShare; fixedRate = res.tou.fixedPerKw
                fixed = fixedRate * fixedKw
            }
            Tier.SHOP_SMALL -> {
                energy += BillLine(LineCode.ENERGY, u * com.smallRate, u.toDouble(), com.smallRate)
                fixed = com.smallFixedPerConnection
            }
            Tier.SHOP_LARGE -> {
                energy += BillLine(LineCode.ENERGY, u * com.largeRate, u.toDouble(), com.largeRate)
                fixedKw = load * com.largeFixedLoadShare; fixedRate = com.largeFixedPerKw
                fixed = fixedRate * fixedKw
            }
            Tier.SHOP_TOU -> {
                energy += BillLine(LineCode.ENERGY_PEAK, usage.peak * com.tou.peakRate, usage.peak.toDouble(), com.tou.peakRate)
                energy += BillLine(LineCode.ENERGY_OFF_PEAK, usage.offPeak * com.tou.offPeakRate, usage.offPeak.toDouble(), com.tou.offPeakRate)
                fixedKw = load * com.tou.fixedLoadShare; fixedRate = com.tou.fixedPerKw
                fixed = fixedRate * fixedKw
            }
            Tier.IND_B1 -> {
                val ind = tariff.industrial
                energy += BillLine(LineCode.ENERGY, u * ind.b1Rate, u.toDouble(), ind.b1Rate)
                fixed = ind.b1FixedPerConnection
            }
            Tier.IND_B2 -> {
                val ind = tariff.industrial
                energy += BillLine(LineCode.ENERGY, u * ind.b2Rate, u.toDouble(), ind.b2Rate)
                fixedKw = load * ind.b2FixedLoadShare; fixedRate = ind.b2FixedPerKw
                fixed = fixedRate * fixedKw
            }
            Tier.IND_B1_TOU, Tier.IND_B2_TOU, Tier.IND_B3_TOU -> {
                val ind = tariff.industrial
                val t = when (tier) { Tier.IND_B1_TOU -> ind.b1Tou; Tier.IND_B2_TOU -> ind.b2Tou; else -> ind.b3Tou }
                energy += BillLine(LineCode.ENERGY_PEAK, usage.peak * t.peakRate, usage.peak.toDouble(), t.peakRate)
                energy += BillLine(LineCode.ENERGY_OFF_PEAK, usage.offPeak * t.offPeakRate, usage.offPeak.toDouble(), t.offPeakRate)
                if (tier == Tier.IND_B1_TOU) {
                    fixed = t.fixedPerKw
                } else {
                    fixedKw = load * t.fixedLoadShare; fixedRate = t.fixedPerKw
                    fixed = fixedRate * fixedKw
                }
            }
            Tier.GAS_PROTECTED, Tier.GAS_NON_PROTECTED -> error("gas is billed by GasCalculator")
        }

        val energyAmount = energy.sumOf { it.amount }
        val lifeline = tier == Tier.LIFELINE

        val fcsRate = when (tier) {
            Tier.LIFELINE -> tariff.fcs.lifeline
            Tier.PROTECTED -> tariff.fcs.protectedRate
            Tier.UNPROTECTED, Tier.HOME_TOU -> tariff.fcs.unprotected
            else -> tariff.fcs.commercial
        }
        val fcs = u * fcsRate
        val qta = if (lifeline) 0.0 else u * adj.qtaPerUnit
        val fpaRate = when {
            lifeline -> 0.0
            adj.fpaPerUnit < 0 && tier == Tier.PROTECTED -> 0.0 // negative FCA is not passed to protected consumers
            else -> adj.fpaPerUnit
        }
        val fpaUnits = adj.fpaUnits ?: u
        val fpa = fpaUnits * fpaRate

        val charges = ArrayList<BillLine>()
        if (minTopUp > 0) charges += BillLine(LineCode.MINIMUM_CHARGE, minTopUp)
        if (fixed > 0) charges += BillLine(LineCode.FIXED, fixed, fixedKw, fixedRate)
        if (fcs != 0.0) charges += BillLine(LineCode.FC_SURCHARGE, fcs, u.toDouble(), fcsRate)
        if (qta != 0.0) charges += BillLine(LineCode.QTA, qta, u.toDouble(), adj.qtaPerUnit)
        if (fpa != 0.0) charges += BillLine(LineCode.FPA, fpa, fpaUnits.toDouble(), fpaRate)
        if (conn.meterRent > 0) charges += BillLine(LineCode.METER_RENT, conn.meterRent)

        val tx = tariff.taxes
        val taxes = ArrayList<BillLine>()
        val edRate = if (conn.electricityDuty) tx.electricityDuty else 0.0
        val ed = edRate * (energyAmount + minTopUp + qta)
        val edFpa = edRate * fpa
        if (ed != 0.0) taxes += BillLine(LineCode.ELECTRICITY_DUTY, ed, null, edRate)

        val gstBase = energyAmount + minTopUp + fixed + fcs + qta + conn.meterRent + ed
        val gst = Math.round(tx.gst * gstBase).toDouble()
        taxes += BillLine(LineCode.GST, gst, null, tx.gst)
        if (edFpa != 0.0) taxes += BillLine(LineCode.ED_ON_FPA, edFpa, null, edRate)
        if (fpa != 0.0) taxes += BillLine(LineCode.GST_ON_FPA, Math.round(tx.gst * (fpa + edFpa)).toDouble(), null, tx.gst)

        val isShop = conn.type == ConsumerType.SHOP || conn.type == ConsumerType.INDUSTRY
        val supplyValue = gstBase + fpa + edFpa
        if (isShop && !conn.salesTaxRegistered) {
            taxes += BillLine(LineCode.FURTHER_TAX, tx.furtherTax * supplyValue, null, tx.furtherTax)
            val extraRate = tx.extraTaxBands.rateFor(supplyValue)
            taxes += BillLine(LineCode.EXTRA_TAX, extraRate * supplyValue, null, extraRate)
        }

        val gross = energyAmount + charges.sumOf { it.amount } + taxes.sumOf { it.amount }
        if (isShop) {
            var it = tx.incomeTaxCommercialBands.taxFor(gross)
            if (!conn.filer) it *= tx.nonFilerMultiplier
            if (it > 0) taxes += BillLine(LineCode.INCOME_TAX, it)
        } else if (!conn.filer && gross >= tx.incomeTaxDomesticThreshold) {
            taxes += BillLine(LineCode.INCOME_TAX, tx.incomeTaxDomesticRate * gross, null, tx.incomeTaxDomesticRate)
        }

        val electricity = energyAmount + charges.sumOf { it.amount }
        val government = taxes.sumOf { it.amount }
        return BillEstimate(
            tier = tier,
            units = u,
            slab = slab,
            slabLower = slabLower,
            energyLines = energy,
            chargeLines = charges,
            taxLines = taxes,
            electricityCharges = electricity,
            governmentCharges = government,
            exactTotal = electricity + government,
        )
    }

    private fun landingIndex(slabs: List<Slab>, units: Int): Int {
        val idx = slabs.indexOfFirst { it.upTo == null || units <= it.upTo }
        return if (idx < 0) slabs.lastIndex else idx
    }

    private fun landing(slabs: List<Slab>, units: Int): Pair<Slab, Int> {
        val idx = landingIndex(slabs, units)
        val lower = if (idx == 0) 0 else slabs[idx - 1].upTo ?: 0
        return slabs[idx] to lower
    }
}

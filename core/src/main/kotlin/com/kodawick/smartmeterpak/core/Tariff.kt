package com.kodawick.smartmeterpak.core

data class TariffSource(val id: String, val title: String, val publisher: String, val url: String, val date: String)

data class Company(
    val code: String,
    val name: String,
    val nameUr: String,
    val area: String,
    val province: String,
    val electricityDutyDefault: Boolean,
    val utility: Utility = Utility.ELECTRICITY,
    /** Gas only: usual gross calorific value printed on the bill (BTU per cubic foot). */
    val gcv: Double = 0.0,
)

/** One slab of a schedule. [upTo] null = no upper limit. */
data class Slab(val upTo: Int?, val rate: Double, val fixedPerKw: Double) {
    fun contains(units: Int, lower: Int): Boolean = units > lower && (upTo == null || units <= upTo)
}

data class TouRates(
    val minLoadKw: Double,
    val peakRate: Double,
    val offPeakRate: Double,
    val fixedPerKw: Double,
    val fixedLoadShare: Double,
)

data class Residential(
    val lifelineMaxUnits: Int,
    val lifelineMaxLoadKw: Double,
    val lifelineSlabs: List<Slab>,
    val protectedMaxUnits: Int,
    val protectedHistoryMonths: Int,
    val protectedSlabs: List<Slab>,
    val unprotectedSlabs: List<Slab>,
    val tou: TouRates,
    val minChargeSinglePhase: Double,
    val minChargeThreePhase: Double,
)

data class Commercial(
    val smallMaxLoadKw: Double,
    val smallRate: Double,
    val smallFixedPerConnection: Double,
    val largeRate: Double,
    val largeFixedPerKw: Double,
    val largeFixedLoadShare: Double,
    val tou: TouRates,
)

data class Industrial(
    val b1MaxLoadKw: Double,
    val b1Rate: Double,
    val b1FixedPerConnection: Double,
    val b1Tou: TouRates,
    val b2MaxLoadKw: Double,
    val b2Rate: Double,
    val b2FixedPerKw: Double,
    val b2FixedLoadShare: Double,
    val b2Tou: TouRates,
    val b3Tou: TouRates,
)

/** Late payment surcharge: [withinGrace] of the current bill if paid within [graceDays] after the due date, [afterGrace] later. */
data class LateSurcharge(val graceDays: Int, val withinGrace: Double, val afterGrace: Double)

data class FcSurcharge(val unprotected: Double, val protectedRate: Double, val lifeline: Double, val commercial: Double)

data class Adjustment(val perUnit: Double, val billingMonths: List<String>, val sourceId: String, val label: String)

data class PendingAdjustment(val what: String, val requestedPerUnit: Double, val billingMonths: List<String>, val sourceId: String)

/** Tax band: applies when amount <= [upTo] (null = no limit). tax = fixed + rate * (amount - over). */
data class Band(val upTo: Double?, val rate: Double, val fixed: Double = 0.0, val over: Double = 0.0)

data class Taxes(
    val gst: Double,
    val electricityDuty: Double,
    val incomeTaxDomesticRate: Double,
    val incomeTaxDomesticThreshold: Double,
    val incomeTaxCommercialBands: List<Band>,
    val nonFilerMultiplier: Double,
    val furtherTax: Double,
    val extraTaxBands: List<Band>,
)

data class Tariff(
    val version: String,
    val checkedOn: String,
    val validFrom: String,
    val companies: List<Company>,
    val gasCompanies: List<Company> = emptyList(),
    val gas: GasTariff? = null,
    val residential: Residential,
    val commercial: Commercial,
    val industrial: Industrial,
    val lateSurcharge: LateSurcharge,
    val fcs: FcSurcharge,
    val fpa: Adjustment,
    val qta: Adjustment,
    val pending: List<PendingAdjustment>,
    val taxes: Taxes,
    val sources: List<TariffSource>,
    val upcoming: List<String>,
) {
    fun company(code: String): Company =
        companies.firstOrNull { it.code == code } ?: gasCompanies.firstOrNull { it.code == code } ?: companies.first()

    fun isGas(code: String): Boolean = gasCompanies.any { it.code == code }
    fun source(id: String): TariffSource? = sources.firstOrNull { it.id == id }

    companion object {
        const val RESOURCE = "/tariff/pk-tariff.json"

        /** Loads the tariff bundled with the app/library. */
        fun bundled(): Tariff {
            val stream = Tariff::class.java.getResourceAsStream(RESOURCE)
                ?: error("Tariff resource missing: $RESOURCE")
            return parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        }

        fun parse(json: String): Tariff {
            val root = MiniJson.parse(json).obj()

            fun slabs(list: Any?): List<Slab> = list.list().map {
                val m = it.obj()
                Slab(m.dOrNull("upTo")?.toInt(), m.d("rate"), m.dOrNull("fixedPerKw") ?: 0.0)
            }

            fun tou(m: Map<String, Any?>) = TouRates(
                m.d("minLoadKw"), m.d("peakRate"), m.d("offPeakRate"), m.d("fixedPerKw"), m.d("fixedLoadShare"),
            )

            fun bands(list: Any?): List<Band> = list.list().map {
                val m = it.obj()
                Band(m.dOrNull("upTo"), m.d("rate"), m.dOrNull("fixed") ?: 0.0, m.dOrNull("over") ?: 0.0)
            }

            val res = root.o("residential")
            val life = res.o("lifeline")
            val prot = res.o("protected")
            val minCh = res.o("minimumCharge")
            val residential = Residential(
                lifelineMaxUnits = life.d("maxUnits").toInt(),
                lifelineMaxLoadKw = life.d("maxLoadKw"),
                lifelineSlabs = slabs(life["slabs"]),
                protectedMaxUnits = prot.d("maxUnits").toInt(),
                protectedHistoryMonths = prot.d("historyMonths").toInt(),
                protectedSlabs = slabs(prot["slabs"]),
                unprotectedSlabs = slabs(res.o("unprotected")["slabs"]),
                tou = tou(res.o("timeOfUse")),
                minChargeSinglePhase = minCh.d("singlePhase"),
                minChargeThreePhase = minCh.d("threePhase"),
            )

            val com = root.o("commercial")
            val small = com.o("small")
            val large = com.o("large")
            val commercial = Commercial(
                smallMaxLoadKw = small.d("maxLoadKw"),
                smallRate = small.d("rate"),
                smallFixedPerConnection = small.d("fixedPerConnection"),
                largeRate = large.d("rate"),
                largeFixedPerKw = large.d("fixedPerKw"),
                largeFixedLoadShare = large.d("fixedLoadShare"),
                tou = tou(com.o("timeOfUse")),
            )

            val ind = root.o("industrial")
            fun touFlat(m: Map<String, Any?>, perConnection: Boolean) = TouRates(
                minLoadKw = 0.0,
                peakRate = m.d("peakRate"),
                offPeakRate = m.d("offPeakRate"),
                fixedPerKw = if (perConnection) m.d("fixedPerConnection") else m.d("fixedPerKw"),
                fixedLoadShare = if (perConnection) 0.0 else m.d("fixedLoadShare"),
            )
            val industrial = Industrial(
                b1MaxLoadKw = ind.o("b1").d("maxLoadKw"),
                b1Rate = ind.o("b1").d("rate"),
                b1FixedPerConnection = ind.o("b1").d("fixedPerConnection"),
                b1Tou = touFlat(ind.o("b1Tou"), true),
                b2MaxLoadKw = ind.o("b2").d("maxLoadKw"),
                b2Rate = ind.o("b2").d("rate"),
                b2FixedPerKw = ind.o("b2").d("fixedPerKw"),
                b2FixedLoadShare = ind.o("b2").d("fixedLoadShare"),
                b2Tou = touFlat(ind.o("b2Tou"), false),
                b3Tou = touFlat(ind.o("b3Tou"), false),
            )
            val lpsM = root.o("lateSurcharge")
            val lps = LateSurcharge(lpsM.d("graceDays").toInt(), lpsM.d("withinGrace"), lpsM.d("afterGrace"))

            val fc = root.o("surcharges").o("fcSurcharge")
            val fcs = FcSurcharge(fc.d("unprotected"), fc.d("protected"), fc.d("lifeline"), fc.d("commercial"))

            val adj = root.o("adjustments")
            val fpaM = adj.o("fpa")
            val qtaM = adj.o("qta")
            val fpa = Adjustment(
                fpaM.d("perUnit"), fpaM["billingMonths"].list().map { it as String }, fpaM.s("source"),
                fpaM.sOr("referenceMonth", ""),
            )
            val qta = Adjustment(
                qtaM.d("perUnit"), qtaM["billingMonths"].list().map { it as String }, qtaM.s("source"),
                qtaM.sOr("quarter", ""),
            )
            val pending = adj["pending"].list().map {
                val m = it.obj()
                PendingAdjustment(m.s("what"), m.d("requestedPerUnit"), m["billingMonths"].list().map { x -> x as String }, m.s("source"))
            }

            val tx = root.o("taxes")
            val itc = tx.o("incomeTaxCommercial")
            val taxes = Taxes(
                gst = tx.o("gst").d("rate"),
                electricityDuty = tx.o("electricityDuty").d("rate"),
                incomeTaxDomesticRate = tx.o("incomeTaxDomestic").d("rate"),
                incomeTaxDomesticThreshold = tx.o("incomeTaxDomestic").d("threshold"),
                incomeTaxCommercialBands = bands(itc["bands"]),
                nonFilerMultiplier = itc.d("nonFilerMultiplier"),
                furtherTax = tx.o("furtherTax").d("rate"),
                extraTaxBands = bands(tx.o("extraTax")["bands"]),
            )

            val companies = root["companies"].list().map {
                val m = it.obj()
                Company(m.s("code"), m.s("name"), m.s("nameUr"), m.s("area"), m.s("province"), m.b("electricityDutyDefault"))
            }
            val gasRoot: Map<String, Any?>? = if (root["gas"] is Map<*, *>) root.o("gas") else null
            val gas = gasRoot?.let { g ->
                fun slabs(k: String) = g[k].list().map { x -> val m = x.obj(); GasSlab(m.dOrNull("upToHm3"), m.d("rate")) }
                GasTariff(
                    source = g.s("source"),
                    effective = g.s("effective"),
                    mmbtuDivisor = g.d("mmbtuDivisor"),
                    protectedWinterMaxHm3 = g.d("protectedWinterMaxHm3"),
                    protectedSlabs = slabs("protected"),
                    nonProtectedSlabs = slabs("nonProtected"),
                    noPrecedingAboveHm3 = g.d("noPrecedingAboveHm3"),
                    fixedProtected = g.d("fixedProtected"),
                    fixedNonProtected = g.d("fixedNonProtected"),
                    fixedNonProtectedHigh = g.d("fixedNonProtectedHigh"),
                    fixedHighAboveHm3 = g.d("fixedHighAboveHm3"),
                    meterRent = g.d("meterRent"),
                    gst = g.d("gst"),
                    lateSurcharge = g.d("lateSurcharge"),
                    defaultGcv = g.d("defaultGcv"),
                )
            }
            val gasCompanies = (gasRoot?.get("companies")?.list() ?: emptyList()).map {
                val m = it.obj()
                Company(m.s("code"), m.s("name"), m.s("nameUr"), m.s("area"), m.s("province"), false, Utility.GAS, m.d("gcv"))
            }
            val sources = root["sources"].list().map {
                val m = it.obj()
                TariffSource(m.s("id"), m.s("title"), m.s("publisher"), m.s("url"), m.s("date"))
            }

            return Tariff(
                version = root.s("tariffVersion"),
                checkedOn = root.s("checkedOn"),
                validFrom = root.s("validFrom"),
                companies = companies,
                gasCompanies = gasCompanies,
                gas = gas,
                residential = residential,
                commercial = commercial,
                industrial = industrial,
                lateSurcharge = lps,
                fcs = fcs,
                fpa = fpa,
                qta = qta,
                pending = pending,
                taxes = taxes,
                sources = sources,
                upcoming = root["upcoming"].list().map { it as String },
            )
        }
    }
}

/** Finds the band for [amount] and returns the tax. */
internal fun List<Band>.taxFor(amount: Double): Double {
    if (amount <= 0) return 0.0
    val band = firstOrNull { it.upTo == null || amount <= it.upTo } ?: last()
    return band.fixed + band.rate * (amount - band.over)
}

internal fun List<Band>.rateFor(amount: Double): Double {
    if (amount <= 0) return 0.0
    val band = firstOrNull { it.upTo == null || amount <= it.upTo } ?: last()
    return band.rate
}

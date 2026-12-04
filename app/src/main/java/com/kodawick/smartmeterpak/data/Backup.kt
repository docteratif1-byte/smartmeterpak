package com.kodawick.smartmeterpak.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

/** Whole-app backup as one JSON file the user saves where they like (phone, Google Drive, WhatsApp). */
object Backup {
    const val FORMAT = "smartmeterpak-backup"

    suspend fun export(db: AppDatabase): String {
        val root = JSONObject().put("format", FORMAT).put("version", 1).put("createdAt", System.currentTimeMillis())
        root.put("meters", JSONArray().apply {
            db.meters().all().forEach { m ->
                put(
                    JSONObject().put("id", m.id).put("name", m.name).put("company", m.company).put("type", m.type)
                        .put("loadKw", m.loadKw).put("threePhase", m.threePhase).put("timeOfUse", m.timeOfUse)
                        .put("printedStatus", m.printedStatus).put("filer", m.filer).put("salesTaxRegistered", m.salesTaxRegistered)
                        .put("electricityDuty", m.electricityDuty).put("meterRent", m.meterRent).put("cycleDays", m.cycleDays)
                        .put("referenceNo", m.referenceNo).put("customerId", m.customerId).put("meterNo", m.meterNo)
                        .put("budgetUnits", m.budgetUnits).put("sortOrder", m.sortOrder)
                        .put("utility", m.utility).put("gcv", m.gcv),
                )
            }
        })
        root.put("readings", JSONArray().apply {
            db.readings().all().forEach { r ->
                put(
                    JSONObject().put("meterId", r.meterId).put("epochDay", r.epochDay).put("value", r.value)
                        .put("peakValue", r.peakValue ?: JSONObject.NULL).put("isBill", r.isBill).put("note", r.note),
                )
            }
        })
        root.put("months", JSONArray().apply {
            db.months().all().forEach { m ->
                put(JSONObject().put("meterId", m.meterId).put("yearMonth", m.yearMonth).put("units", m.units).put("fromReadings", m.fromReadings))
            }
        })
        root.put("bills", JSONArray().apply {
            db.bills().all().forEach { b ->
                val o = JSONObject().put("meterId", b.meterId).put("billMonth", b.billMonth).put("amount", b.amount)
                    .put("consumerName", b.consumerName).put("source", b.source).put("retrievedAt", b.retrievedAt)
                fun opt(k: String, v: Any?) { o.put(k, v ?: JSONObject.NULL) }
                opt("units", b.units); opt("payableAfterDue", b.payableAfterDue); opt("dueDay", b.dueDay); opt("issueDay", b.issueDay)
                opt("readingDay", b.readingDay); opt("previousReading", b.previousReading); opt("presentReading", b.presentReading)
                opt("currentBill", b.currentBill); opt("arrears", b.arrears); opt("taxes", b.taxes); opt("fpa", b.fpa)
                opt("lateSurcharge", b.lateSurcharge); opt("paidAmount", b.paidAmount)
                put(o)
            }
        })
        return root.toString(1)
    }

    /** Largest backup file accepted (a few years of several meters is well under 1 MB). */
    const val MAX_BYTES = 8 * 1024 * 1024
    private const val MAX_METERS = 200
    private const val MAX_ROWS = 50_000

    private val TYPES = setOf("HOME", "SHOP", "INDUSTRY")
    private val UTILITIES = setOf("ELECTRICITY", "GAS")
    private val SOURCES = setOf("PITC", "MANUAL", "HISTORY", "SNGPL", "SSGC")
    private val STATUSES = setOf("PROTECTED", "UNPROTECTED", "NOT_SURE", "LIFELINE", "GAS_PROTECTED", "GAS_NON_PROTECTED")

    private fun digits(s: String, max: Int) = s.filter { it in '0'..'9' }.take(max)
    private fun text(s: String, max: Int) = s.filter { it >= ' ' }.trim().take(max)
    private fun money(v: Double?): Double? = v?.takeIf { it.isFinite() && it >= 0 && it < 1e9 }
    private fun count(v: Long?): Long? = v?.takeIf { it in 0..9_999_999_999L }
    private fun day(v: Long?): Long? = v?.takeIf { it in 0..200_000L } // 1970 to about 2500
    private fun month(s: String): String? = runCatching { java.time.YearMonth.parse(s).toString() }.getOrNull()

    /**
     * Replaces all data with the backup. Returns the number of meters restored.
     * The whole file is read and checked first; only then is the old data replaced, in one transaction,
     * so a damaged or hostile file leaves the current data untouched.
     * [companies] = company codes the app knows; a connection with any other code is skipped.
     */
    suspend fun restore(db: AppDatabase, json: String, companies: Set<String>? = null): Int {
        require(json.length <= MAX_BYTES) { "Backup too large" }
        val root = JSONObject(json)
        require(root.optString("format") == FORMAT) { "Not a Smart Meter Pak backup" }
        val meterRows = root.getJSONArray("meters")
        require(meterRows.length() <= MAX_METERS) { "Too many connections" }

        // 1. Read and clean every row. Nothing is written yet.
        val meters = ArrayList<Pair<Long, MeterEntity>>()
        for (i in 0 until meterRows.length()) {
            val o = meterRows.getJSONObject(i)
            val company = o.getString("company").uppercase().take(10)
            if (companies != null && company !in companies) continue
            val name = text(o.getString("name"), 60).ifBlank { company }
            meters += o.getLong("id") to MeterEntity(
                name = name, company = company, type = o.optString("type", "HOME").takeIf { it in TYPES } ?: "HOME",
                loadKw = o.optDouble("loadKw", 1.0).takeIf { it.isFinite() && it > 0 && it <= 10_000 } ?: 1.0,
                threePhase = o.optBoolean("threePhase"), timeOfUse = o.optBoolean("timeOfUse"),
                printedStatus = o.optString("printedStatus", "NOT_SURE").takeIf { it in STATUSES } ?: "NOT_SURE",
                filer = o.optBoolean("filer"), salesTaxRegistered = o.optBoolean("salesTaxRegistered"),
                electricityDuty = o.optBoolean("electricityDuty"),
                meterRent = money(o.optDouble("meterRent", 0.0))?.coerceAtMost(100_000.0) ?: 0.0,
                cycleDays = o.optInt("cycleDays", 30).coerceIn(20, 45),
                referenceNo = digits(o.optString("referenceNo"), 14), customerId = digits(o.optString("customerId"), 11),
                meterNo = text(o.optString("meterNo"), 20),
                budgetUnits = o.optInt("budgetUnits").coerceIn(0, 1_000_000), sortOrder = o.optInt("sortOrder").coerceIn(0, 10_000),
                utility = o.optString("utility", "ELECTRICITY").takeIf { it in UTILITIES } ?: "ELECTRICITY",
                gcv = o.optDouble("gcv", 0.0).takeIf { it.isFinite() && it in 0.0..2_000.0 } ?: 0.0,
            )
        }
        val known = meters.map { it.first }.toSet()

        val readingRows = root.optJSONArray("readings") ?: JSONArray()
        val monthRows = root.optJSONArray("months") ?: JSONArray()
        val billRows = root.optJSONArray("bills") ?: JSONArray()
        require(readingRows.length() + monthRows.length() + billRows.length() <= MAX_ROWS) { "Too many rows" }

        val readings = ArrayList<Pair<Long, ReadingEntity>>()
        for (i in 0 until readingRows.length()) {
            val o = readingRows.getJSONObject(i)
            val mid = o.getLong("meterId").takeIf { it in known } ?: continue
            val value = count(o.getLong("value")) ?: continue
            val epochDay = day(o.getLong("epochDay")) ?: continue
            readings += mid to ReadingEntity(
                meterId = 0, epochDay = epochDay, value = value,
                peakValue = if (o.isNull("peakValue")) null else count(o.getLong("peakValue")),
                isBill = o.optBoolean("isBill"), note = text(o.optString("note"), 200),
            )
        }
        val months = ArrayList<Pair<Long, MonthEntity>>()
        for (i in 0 until monthRows.length()) {
            val o = monthRows.getJSONObject(i)
            val mid = o.getLong("meterId").takeIf { it in known } ?: continue
            val ym = month(o.getString("yearMonth")) ?: continue
            val units = o.getInt("units").takeIf { it in 0..10_000_000 } ?: continue
            months += mid to MonthEntity(meterId = 0, yearMonth = ym, units = units, fromReadings = o.optBoolean("fromReadings"))
        }
        val bills = ArrayList<Pair<Long, BillEntity>>()
        for (i in 0 until billRows.length()) {
            val o = billRows.getJSONObject(i)
            val mid = o.getLong("meterId").takeIf { it in known } ?: continue
            val ym = month(o.getString("billMonth")) ?: continue
            val amount = money(o.getDouble("amount")) ?: continue
            fun d(k: String): Double? = if (o.isNull(k) || !o.has(k)) null else money(o.optDouble(k, Double.NaN))
            fun l(k: String): Long? = if (o.isNull(k) || !o.has(k)) null else o.optLong(k)
            bills += mid to BillEntity(
                meterId = 0, billMonth = ym, units = count(l("units"))?.takeIf { it <= 10_000_000 }?.toInt(), amount = amount,
                payableAfterDue = d("payableAfterDue"), dueDay = day(l("dueDay")), issueDay = day(l("issueDay")), readingDay = day(l("readingDay")),
                previousReading = count(l("previousReading")), presentReading = count(l("presentReading")), currentBill = d("currentBill"),
                arrears = o.optDouble("arrears").takeIf { !o.isNull("arrears") && o.has("arrears") && it.isFinite() && kotlin.math.abs(it) < 1e9 },
                taxes = d("taxes"), fpa = o.optDouble("fpa").takeIf { !o.isNull("fpa") && o.has("fpa") && it.isFinite() && kotlin.math.abs(it) < 1e9 },
                lateSurcharge = d("lateSurcharge"), consumerName = text(o.optString("consumerName"), 120),
                source = o.optString("source", "MANUAL").takeIf { it in SOURCES } ?: "MANUAL",
                retrievedAt = o.optLong("retrievedAt", System.currentTimeMillis()).coerceIn(0, Long.MAX_VALUE / 2), paidAmount = d("paidAmount"),
            )
        }

        // 2. Replace everything in one transaction: any failure leaves the old data as it was.
        db.withTransaction {
            db.bills().deleteAll(); db.months().deleteAll(); db.readings().deleteAll(); db.meters().deleteAll()
            val idMap = HashMap<Long, Long>()
            for ((oldId, m) in meters) idMap[oldId] = db.meters().insert(m)
            for ((mid, r) in readings) db.readings().insert(r.copy(meterId = idMap.getValue(mid)))
            for ((mid, m) in months) db.months().upsert(m.copy(meterId = idMap.getValue(mid)))
            for ((mid, b) in bills) db.bills().upsert(b.copy(meterId = idMap.getValue(mid)))
        }
        return meters.size
    }
}

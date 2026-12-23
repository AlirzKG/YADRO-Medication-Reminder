package com.yadro.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.yadro.app.data.db.YadroDatabase
import com.yadro.app.data.db.entity.DoseHistory
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.data.model.ScheduleType
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.domain.schedule.DoseStatusReconciler
import com.yadro.app.notifications.ReminderScheduler
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate

/**
 * Local backup / restore (JSON) and intake-history export (CSV) through the
 * Storage Access Framework. Nothing ever leaves the device on its own.
 */
class BackupRepository(
    private val context: Context,
    private val db: YadroDatabase,
    private val medicationRepository: MedicationRepository,
    private val scheduler: ReminderScheduler
) {

    data class RestoreResult(val medications: Int, val doses: Int, val history: Int)

    // ---------- JSON backup ----------

    suspend fun exportBackup(out: OutputStream) {
        val meds = db.medicationDao().getAll()
        val times = db.medicationTimeDao().all()
        val doses = db.doseDao().all()
        val history = db.doseHistoryDao().recent(Int.MAX_VALUE)

        val root = JSONObject()
        root.put("app", "YADRO")
        root.put("schema", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val medArray = JSONArray()
        for (med in meds) {
            val o = JSONObject()
            o.put("id", med.id)
            o.put("name", med.name)
            o.put("dosage", med.dosage)
            o.put("notes", med.notes)
            o.put("iconKey", med.iconKey)
            o.put("colorHex", med.colorHex)
            o.put("startDateEpochDay", med.startDateEpochDay)
            o.put("endDateEpochDay", med.endDateEpochDay ?: JSONObject.NULL)
            o.put("scheduleType", med.scheduleType.name)
            o.put("intervalDays", med.intervalDays)
            o.put("weekdays", med.weekdays)
            o.put("reminderEnabled", med.reminderEnabled)
            o.put("isActive", med.isActive)
            o.put("createdAtMillis", med.createdAtMillis)
            o.put("updatedAtMillis", med.updatedAtMillis)

            val tArr = JSONArray()
            times.filter { it.medicationId == med.id }.forEach { t ->
                val tObj = JSONObject()
                tObj.put("minutesOfDay", t.minutesOfDay)
                tObj.put("weekday", t.weekday ?: JSONObject.NULL)
                tArr.put(tObj)
            }
            o.put("times", tArr)

            val dArr = JSONArray()
            doses.filter { it.medicationId == med.id }.forEach { d ->
                val dObj = JSONObject()
                dObj.put("dateEpochDay", d.dateEpochDay)
                dObj.put("minutesOfDay", d.minutesOfDay)
                dObj.put("status", d.status.name)
                dObj.put("confirmedAtMillis", d.confirmedAtMillis ?: JSONObject.NULL)
                dArr.put(dObj)
            }
            o.put("doses", dArr)

            val hArr = JSONArray()
            history.filter { it.medicationId == med.id }.forEach { h ->
                val hObj = JSONObject()
                hObj.put("doseId", h.doseId ?: JSONObject.NULL)
                hObj.put("dateEpochDay", h.dateEpochDay)
                hObj.put("minutesOfDay", h.minutesOfDay)
                hObj.put("previousStatus", h.previousStatus?.name ?: JSONObject.NULL)
                hObj.put("newStatus", h.newStatus.name)
                hObj.put("source", h.source)
                hObj.put("actionAtMillis", h.actionAtMillis)
                hArr.put(hObj)
            }
            o.put("history", hArr)
            medArray.put(o)
        }
        root.put("medications", medArray)

        out.write(root.toString().toByteArray(StandardCharsets.UTF_8))
        out.flush()
    }

    suspend fun restoreBackup(input: InputStream): RestoreResult {
        val text = input.readBytes().toString(StandardCharsets.UTF_8)
        val root = JSONObject(text)
        if (root.optString("app") != "YADRO") {
            throw IllegalArgumentException("فایل پشتیبان معتبر نیست")
        }
        val medArray = root.optJSONArray("medications") ?: JSONArray()
        var medCount = 0
        var doseCount = 0
        var histCount = 0
        val today = LocalDate.now()

        db.withTransaction {
            db.doseHistoryDao().deleteAll()
            db.doseDao().deleteAll()
            db.medicationTimeDao().deleteAll()
            db.medicationDao().deleteAll()

            for (i in 0 until medArray.length()) {
                val o = medArray.getJSONObject(i)
                val med = Medication(
                    id = o.getLong("id"),
                    name = o.optString("name", ""),
                    dosage = o.optString("dosage", ""),
                    notes = o.optString("notes", ""),
                    iconKey = o.optString("iconKey", "pill"),
                    colorHex = o.optString("colorHex", "#247D5B"),
                    startDateEpochDay = o.getLong("startDateEpochDay"),
                    endDateEpochDay = if (o.isNull("endDateEpochDay")) null
                        else o.getLong("endDateEpochDay"),
                    scheduleType = runCatching {
                        ScheduleType.valueOf(o.optString("scheduleType", "EVERY_DAY"))
                    }.getOrDefault(ScheduleType.EVERY_DAY),
                    intervalDays = o.optInt("intervalDays", 1),
                    weekdays = o.optString("weekdays", ""),
                    reminderEnabled = o.optBoolean("reminderEnabled", true),
                    isActive = o.optBoolean("isActive", true),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
                db.medicationDao().insert(med)
                medCount++

                val tArr = o.optJSONArray("times") ?: JSONArray()
                val timeRows = mutableListOf<MedicationTime>()
                for (j in 0 until tArr.length()) {
                    val t = tArr.getJSONObject(j)
                    timeRows.add(
                        MedicationTime(
                            medicationId = med.id,
                            minutesOfDay = t.getInt("minutesOfDay"),
                            weekday = if (t.isNull("weekday")) null else t.getInt("weekday")
                        )
                    )
                }
                db.medicationTimeDao().insertAllRaw(timeRows)

                val dArr = o.optJSONArray("doses") ?: JSONArray()
                val doseRows = mutableListOf<ScheduledDose>()
                for (j in 0 until dArr.length()) {
                    val d = dArr.getJSONObject(j)
                    doseRows.add(
                        ScheduledDose(
                            medicationId = med.id,
                            dateEpochDay = d.getLong("dateEpochDay"),
                            minutesOfDay = d.getInt("minutesOfDay"),
                            status = runCatching {
                                DoseStatus.valueOf(d.optString("status", "SCHEDULED"))
                            }.getOrDefault(DoseStatus.SCHEDULED),
                            confirmedAtMillis = if (d.isNull("confirmedAtMillis")) null
                                else d.getLong("confirmedAtMillis")
                        )
                    )
                }
                db.doseDao().insertAll(doseRows)
                doseCount += doseRows.size

                val hArr = o.optJSONArray("history") ?: JSONArray()
                val histRows = mutableListOf<DoseHistory>()
                for (j in 0 until hArr.length()) {
                    val h = hArr.getJSONObject(j)
                    histRows.add(
                        DoseHistory(
                            medicationId = med.id,
                            doseId = if (h.isNull("doseId")) null else h.getLong("doseId"),
                            dateEpochDay = h.getLong("dateEpochDay"),
                            minutesOfDay = h.getInt("minutesOfDay"),
                            previousStatus = if (h.isNull("previousStatus")) null
                                else runCatching { DoseStatus.valueOf(h.getString("previousStatus")) }
                                    .getOrNull(),
                            newStatus = runCatching {
                                DoseStatus.valueOf(h.optString("newStatus", "SCHEDULED"))
                            }.getOrDefault(DoseStatus.SCHEDULED),
                            source = h.optString("source", "RESTORE"),
                            actionAtMillis = h.optLong("actionAtMillis", 0L)
                        )
                    )
                }
                db.doseHistoryDao().insertAll(histRows)
                histCount += histRows.size
            }
        }

        // Regenerate future doses & restore alarms for the imported data
        for (med in db.medicationDao().getActive()) {
            medicationRepository.generateDoses(med, db.medicationTimeDao().forMedication(med.id), today)
        }
        DoseStatusReconciler.reconcile(db.doseDao(), db.doseHistoryDao(), today, source = "RESTORE")
        scheduler.rescheduleFromDb()

        return RestoreResult(medCount, doseCount, histCount)
    }

    // ---------- CSV intake-history export ----------

    private fun csvField(value: String): String =
        "\"" + value.replace("\"", "\"\"") + "\""

    suspend fun exportHistoryCsv(out: OutputStream) {
        val meds = db.medicationDao().getAll().associateBy { it.id }
        val doses = db.doseDao().all().sortedWith(
            compareByDescending<ScheduledDose> { it.dateEpochDay }.thenByDescending { it.minutesOfDay }
        )
        val sb = StringBuilder()
        sb.append("\uFEFF") // BOM so Excel shows Persian correctly
        sb.append("تاریخ شمسی;ساعت;دارو;دوز;وضعیت;زمان ثبت")
        sb.append('\n')
        for (d in doses) {
            val med = meds[d.medicationId] ?: continue
            val date = LocalDate.ofEpochDay(d.dateEpochDay)
            val confirmed = d.confirmedAtMillis?.let {
                val cDate = java.time.Instant.ofEpochMilli(it)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                JalaliCalendar.formatDateWithWeekday(cDate)
            } ?: ""
            sb.append(csvField(JalaliCalendar.formatDateWithWeekday(date)))
            sb.append(';')
            sb.append(csvField(JalaliCalendar.formatTime(d.minutesOfDay)))
            sb.append(';')
            sb.append(csvField(med.name))
            sb.append(';')
            sb.append(csvField(med.dosage))
            sb.append(';')
            sb.append(csvField(statusLabel(d.status)))
            sb.append(';')
            sb.append(csvField(confirmed))
            sb.append('\n')
        }
        out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
        out.flush()
    }

    fun statusLabel(status: DoseStatus): String = when (status) {
        DoseStatus.SCHEDULED -> "در انتظار"
        DoseStatus.TAKEN -> "مصرف شد"
        DoseStatus.SKIPPED -> "رد شد"
        DoseStatus.UNCONFIRMED -> "تأیید نشده"
    }
}

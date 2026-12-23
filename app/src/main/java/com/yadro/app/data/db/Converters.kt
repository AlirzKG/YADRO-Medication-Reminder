package com.yadro.app.data.db

import androidx.room.TypeConverter
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.data.model.ScheduleType

class Converters {
    @TypeConverter
    fun doseStatusToString(value: DoseStatus?): String? = value?.name

    @TypeConverter
    fun stringToDoseStatus(value: String?): DoseStatus? =
        value?.let { runCatching { DoseStatus.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun scheduleTypeToString(value: ScheduleType?): String? = value?.name

    @TypeConverter
    fun stringToScheduleType(value: String?): ScheduleType? =
        value?.let { runCatching { ScheduleType.valueOf(it) }.getOrNull() }
}

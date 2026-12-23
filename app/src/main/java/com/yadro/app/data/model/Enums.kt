package com.yadro.app.data.model

/** Status of a single scheduled dose. */
enum class DoseStatus {
    /** Waiting for its scheduled time (در انتظار). */
    SCHEDULED,

    /** Confirmed taken by the user (مصرف شد). */
    TAKEN,

    /** Marked skipped by the user (رد شد). */
    SKIPPED,

    /** Scheduled time passed without any confirmation (تأیید نشده). */
    UNCONFIRMED
}

/** How often a medication repeats. */
enum class ScheduleType {
    /** Every day. */
    EVERY_DAY,

    /** Every other day (2 calendar days apart, counted from the start date). */
    EVERY_OTHER_DAY,

    /** Every N days (counted from the start date). */
    EVERY_N_DAYS,

    /** Only on the selected weekdays of the week (custom weekly schedule). */
    SPECIFIC_WEEKDAYS
}

/** App theme preference. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

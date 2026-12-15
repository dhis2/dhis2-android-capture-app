package org.dhis2.commons.date

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import kotlinx.datetime.TimeZone
import kotlinx.datetime.periodUntil
import kotlinx.datetime.toLocalDateTime
import org.dhis2.commons.R
import org.dhis2.commons.resources.ResourceManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import org.hisp.dhis.android.core.period.PeriodType as Dhis2PeriodType

val defaultCurrentDate: Date
    get() = Date()

fun Date?.toDateSpan(
    context: Context,
    currentDate: Date = defaultCurrentDate,
): String =
    when {
        this == null -> ""
        this.after(currentDate) -> SimpleDateFormat("d/M/yyyy", Locale.getDefault()).format(this)
        else -> {
            val elapsed = elapsedUntil(currentDate)
            when {
                elapsed.inWholeMinutes < 1 -> {
                    context.getString(R.string.interval_now)
                }

                elapsed.inWholeMinutes < 60 -> {
                    context
                        .getString(R.string.interval_minute_ago)
                        .format(elapsed.inWholeMinutes.toInt())
                }

                elapsed.inWholeHours < 24 -> {
                    context
                        .getString(R.string.interval_hour_ago)
                        .format(elapsed.inWholeHours.toInt())
                }

                elapsed.inWholeDays < 2 -> {
                    context.getString(R.string.interval_yesterday)
                }

                else -> {
                    SimpleDateFormat("d/M/yyyy", Locale.getDefault()).format(this)
                }
            }
        }
    }

fun Date?.toUiText(
    context: Context,
    currentDate: Date = defaultCurrentDate,
): String =
    when {
        this == null -> ""
        this.after(currentDate) -> SimpleDateFormat("d/M/yyyy", Locale.getDefault()).format(this)
        else -> {
            val elapsed = elapsedUntil(currentDate)
            when {
                elapsed.inWholeHours < 24 -> {
                    context.getString(R.string.filter_period_today)
                }

                elapsed.inWholeDays < 2 -> {
                    context.getString(R.string.filter_period_yesterday)
                }

                localYear() == currentDate.localYear() -> {
                    SimpleDateFormat("dd MMM", Locale.getDefault()).format(this)
                }

                else -> {
                    SimpleDateFormat("d/M/yyyy", Locale.getDefault()).format(this)
                }
            }
        }
    }

fun Date?.toOverdueOrScheduledUiText(
    resourceManager: ResourceManager,
    currentDate: Date = defaultCurrentDate,
    isScheduling: Boolean = false,
): String {
    fun getOverdueDaysString(
        days: Int,
        isOverdue: Boolean,
    ): String =
        getString(
            resourceManager,
            R.plurals.overdue_days,
            R.plurals.schedule_days,
            days,
            isOverdue,
        )

    val currentDay =
        with(DateUtils.getInstance()) {
            setCurrentDate(currentDate)
            calendar.time
        }

    if (this == null) return ""
    val isOverdue = this.time <= currentDay.time
    val (start, end) = if (isOverdue) this to currentDay else currentDay to this

    val period =
        start
            .toKotlinInstant()
            .periodUntil(end.toKotlinInstant(), TimeZone.currentSystemDefault())

    return when {
        period.days == 0 && period.months == 0 && period.years == 0 -> {
            if (isScheduling) {
                resourceManager.getString(R.string.overdue_due_today)
            } else {
                resourceManager.getString(R.string.overdue_today)
            }
        }

        period.years >= 1 -> {
            getString(
                resourceManager,
                R.plurals.overdue_years,
                R.plurals.schedule_years,
                period.years,
                isOverdue,
            )
        }

        period.months >= 3 && period.years < 1 -> {
            getString(
                resourceManager,
                R.plurals.overdue_months,
                R.plurals.schedule_months,
                period.months,
                isOverdue,
            )
        }

        period.days in 0..89 && period.months in 0..2 -> {
            val intervalDays = start.elapsedUntil(end).inWholeDays.toInt()

            getOverdueDaysString(intervalDays, isOverdue)
        }

        else -> {
            getOverdueDaysString(period.days, isOverdue)
        }
    }
}

private fun Date.toKotlinInstant(): Instant = Instant.fromEpochMilliseconds(time)

private fun Date.elapsedUntil(other: Date): Duration = (other.time - time).milliseconds

private fun Date.localYear(): Int = toKotlinInstant().toLocalDateTime(TimeZone.currentSystemDefault()).year

private fun getString(
    resourceManager: ResourceManager,
    @PluralsRes overduePluralResource: Int,
    @PluralsRes scheduledPluralResource: Int,
    duration: Int,
    isOverdue: Boolean = true,
): String =
    resourceManager.getPlural(
        if (isOverdue) overduePluralResource else scheduledPluralResource,
        duration,
        duration,
    )

fun Date?.toUi(): String? = this?.let { DateUtils.uiDateFormat().format(this) }

@StringRes
fun Dhis2PeriodType.toUiStringResource() =
    when (this) {
        Dhis2PeriodType.Weekly,
        Dhis2PeriodType.WeeklyWednesday,
        Dhis2PeriodType.WeeklyThursday,
        Dhis2PeriodType.WeeklyFriday,
        Dhis2PeriodType.WeeklySaturday,
        Dhis2PeriodType.WeeklySunday,
        -> R.string.period_weekly_title

        Dhis2PeriodType.BiWeekly -> R.string.period_biweekly_title
        Dhis2PeriodType.Monthly -> R.string.period_monthly_title
        Dhis2PeriodType.BiMonthly -> R.string.period_bi_monthly_title
        Dhis2PeriodType.Quarterly,
        Dhis2PeriodType.QuarterlyNov,
        -> R.string.period_quarter_title

        Dhis2PeriodType.SixMonthly,
        Dhis2PeriodType.SixMonthlyApril,
        Dhis2PeriodType.SixMonthlyNov,
        -> R.string.period_six_monthly_title

        Dhis2PeriodType.Yearly -> R.string.period_yearly_title
        Dhis2PeriodType.FinancialFeb,
        Dhis2PeriodType.FinancialApril,
        Dhis2PeriodType.FinancialJuly,
        Dhis2PeriodType.FinancialAug,
        Dhis2PeriodType.FinancialSep,
        Dhis2PeriodType.FinancialOct,
        Dhis2PeriodType.FinancialNov,
        -> R.string.period_financial_year_title

        Dhis2PeriodType.Daily -> R.string.period_daily_title
    }

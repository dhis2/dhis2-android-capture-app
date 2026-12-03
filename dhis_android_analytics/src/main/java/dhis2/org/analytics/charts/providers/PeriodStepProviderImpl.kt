package dhis2.org.analytics.charts.providers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.monthsUntil
import kotlinx.datetime.yearsUntil
import org.apache.commons.text.WordUtils
import org.dhis2.commons.viewmodel.DispatcherProvider
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.period.Period
import org.hisp.dhis.android.core.period.PeriodType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

class PeriodStepProviderImpl(
    val d2: D2,
    val dispatcherProvider: DispatcherProvider,
) : PeriodStepProvider,
    CoroutineScope {
    private var job = Job()
    override val coroutineContext: CoroutineContext
        get() = job + dispatcherProvider.io()

    override fun periodStep(periodType: PeriodType?): Long {
        val currentDate = Date()
        val result =
            async(dispatcherProvider.io()) {
                val initialPeriodDate =
                    getPeriodForPeriodTypeAndDate(
                        periodType ?: PeriodType.Daily,
                        currentDate,
                        -1,
                    ).startDate()?.time ?: 0L

                val currentPeriodDate =
                    getPeriodForPeriodTypeAndDate(
                        periodType ?: PeriodType.Daily,
                        currentDate,
                        0,
                    ).startDate()?.time ?: 0L

                initialPeriodDate - currentPeriodDate
            }

        return runBlocking { result.await() }
    }

    private suspend fun getPeriodForPeriodTypeAndDate(
        periodType: PeriodType,
        currentDate: Date,
        offset: Int,
    ): Period =
        withContext(dispatcherProvider.io()) {
            d2.periodModule().periodHelper().blockingGetPeriodForPeriodTypeAndDate(
                periodType,
                currentDate,
                offset,
            )
        }

    override fun periodUIString(
        locale: Locale,
        period: Period,
    ): String {
        val formattedDate: String
        var periodString = DEFAULT_PERIOD
        when (period.periodType()) {
            PeriodType.Weekly,
            PeriodType.WeeklyWednesday,
            PeriodType.WeeklyThursday,
            PeriodType.WeeklyFriday,
            PeriodType.WeeklySaturday,
            PeriodType.WeeklySunday,
            -> {
                periodString = DEFAULT_PERIOD_WEEK
                formattedDate =
                    periodString.format(
                        weekOfTheYear(period.periodType()!!, period.periodId()!!),
                        SimpleDateFormat(
                            DATE_FORMAT_EXPRESSION,
                            locale,
                        ).format(period.startDate()!!),
                        SimpleDateFormat(
                            DATE_FORMAT_EXPRESSION,
                            locale,
                        ).format(period.endDate()!!),
                    )
            }

            PeriodType.BiWeekly -> {
                formattedDate = ""
            }

            PeriodType.Monthly ->
                formattedDate =
                    SimpleDateFormat(
                        MONTHLY_FORMAT_EXPRESSION,
                        locale,
                    ).format(period.startDate()!!)

            PeriodType.BiMonthly,
            PeriodType.Quarterly,
            PeriodType.QuarterlyNov,
            PeriodType.SixMonthly,
            PeriodType.SixMonthlyApril,
            PeriodType.FinancialFeb,
            PeriodType.FinancialApril,
            PeriodType.FinancialJuly,
            PeriodType.FinancialAug,
            PeriodType.FinancialSep,
            PeriodType.FinancialOct,
            PeriodType.FinancialNov,
            ->
                formattedDate =
                    periodString.format(
                        SimpleDateFormat(
                            MONTHLY_FORMAT_EXPRESSION,
                            locale,
                        ).format(period.startDate()!!),
                        SimpleDateFormat(
                            MONTHLY_FORMAT_EXPRESSION,
                            locale,
                        ).format(period.endDate()!!),
                    )

            PeriodType.Yearly ->
                formattedDate =
                    SimpleDateFormat(
                        YEARLY_FORMAT_EXPRESSION,
                        locale,
                    ).format(period.startDate()!!)

            else ->
                formattedDate =
                    SimpleDateFormat(
                        SIMPLE_DATE_FORMAT,
                        locale,
                    ).format(period.startDate()!!)
        }
        return WordUtils.capitalize(formattedDate)
    }

    private fun weekOfTheYear(
        periodType: PeriodType,
        periodId: String,
    ): Int {
        val pattern =
            Pattern.compile(periodType.pattern)
        val matcher = pattern.matcher(periodId)
        var weekNumber = 0
        if (matcher.find()) {
            weekNumber = matcher.group(2)?.toInt() ?: 0
        }
        return weekNumber
    }

    override fun getPeriodDiff(
        initialPeriod: Period,
        currentPeriod: Period,
    ): Int {
        val timeZone = TimeZone.currentSystemDefault()
        val start = initialPeriod.startDate().toInstantOrNow()
        val end = currentPeriod.startDate().toInstantOrNow()
        return when (initialPeriod.periodType()) {
            PeriodType.Daily -> start.daysUntil(end, timeZone)

            PeriodType.Weekly,
            PeriodType.WeeklyWednesday,
            PeriodType.WeeklyThursday,
            PeriodType.WeeklyFriday,
            PeriodType.WeeklySaturday,
            PeriodType.WeeklySunday,
            -> start.daysUntil(end, timeZone) / DAYS_PER_WEEK

            PeriodType.BiWeekly -> start.daysUntil(end, timeZone) / DAYS_PER_WEEK / 2

            PeriodType.Monthly -> start.monthsUntil(end, timeZone)

            PeriodType.BiMonthly -> start.monthsUntil(end, timeZone) / 2

            PeriodType.Quarterly,
            PeriodType.QuarterlyNov,
            -> start.monthsUntil(end, timeZone) / 3

            PeriodType.SixMonthly,
            PeriodType.SixMonthlyApril,
            PeriodType.SixMonthlyNov,
            -> start.monthsUntil(end, timeZone) / 6

            PeriodType.Yearly,
            PeriodType.FinancialFeb,
            PeriodType.FinancialApril,
            PeriodType.FinancialJuly,
            PeriodType.FinancialAug,
            PeriodType.FinancialSep,
            PeriodType.FinancialOct,
            PeriodType.FinancialNov,
            -> start.yearsUntil(end, timeZone)

            null -> 0
        }
    }

    /** A period without a start date counts from now, as it did with Joda's `DateTime(null)`. */
    private fun Date?.toInstantOrNow(): Instant = Instant.fromEpochMilliseconds((this ?: Date()).time)

    // TODO:Some of these strings need to be localized
    companion object {
        const val DAYS_PER_WEEK = 7
        const val DATE_FORMAT_EXPRESSION = "yyyy-MM-dd"
        const val MONTHLY_FORMAT_EXPRESSION = "MMM yyyy"
        const val YEARLY_FORMAT_EXPRESSION = "yyyy"
        const val SIMPLE_DATE_FORMAT = "d/M/yyyy"
        const val DEFAULT_PERIOD = "%s - %s"
        const val DEFAULT_PERIOD_WEEK = "Week %d %s to %s"
        const val DEFAULT_PERIOD_BI_WEEK = "%d %s - %d %s"
    }
}

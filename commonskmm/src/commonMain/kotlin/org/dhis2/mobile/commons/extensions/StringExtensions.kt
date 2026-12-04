package org.dhis2.mobile.commons.extensions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import org.dhis2.mobile.commons.data.ValueParser
import org.dhis2.mobile.commons.dates.dateFormat
import org.dhis2.mobile.commons.dates.dateTimeFormat
import org.dhis2.mobile.commons.dates.timeFormat
import org.dhis2.mobile.commons.model.internal.ValueInfo
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.koin.mp.KoinPlatform.getKoin

expect fun String.toImageBitmap(): ImageBitmap?

suspend fun String.userFriendlyValue(
    uid: String,
    addPercentageSymbol: Boolean = true,
): String = toUserFriendlyValue(addPercentageSymbol) { value -> getValueInfo(uid, value) }

/**
 * Formats this value for display, using [getValueInfo] to describe the field it belongs to.
 */
internal suspend fun String.toUserFriendlyValue(
    addPercentageSymbol: Boolean,
    getValueInfo: suspend ValueParser.(value: String) -> ValueInfo,
): String {
    return try {
        val valueParser = getKoin().get<ValueParser>()
        val valueInfo = valueParser.getValueInfo(this)

        return when {
            valueInfo.isMultiText ->
                valueParser.valueFromMultiTextAsOptionNames(valueInfo.optionSetUid!!, this)

            valueInfo.parseToOptionName() ->
                valueParser.valueFromOptionSetAsOptionName(valueInfo.optionSetUid!!, this)

            valueInfo.parseToOrgUnitName() ->
                valueParser.valueFromOrgUnitAsOrgUnitName(this)

            valueInfo.parseToFileName() ->
                valueParser.valueToFileName(this)

            valueInfo.isDate -> this.toDateFormat()

            valueInfo.isDateTime -> this.toDateTimeFormat()

            valueInfo.isTime -> this.toTimeFormat()

            valueInfo.isPercentage -> {
                if (addPercentageSymbol) {
                    "$this%"
                } else {
                    this
                }
            }

            valueInfo.isBooleanType -> {
                valueParser
                    .valueFromBooleanType(this)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }

            valueInfo.isTrueOnlyType -> {
                valueParser
                    .valueFromTrueOnlyType(this)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }

            valueInfo.isCoordinate ->
                valueParser.valueFromCoordinateAsLatLong(this)

            else -> this
        }
    } catch (e: IllegalStateException) {
        this
    }
}

/**
 * Returns the local path of the file resource whose uid is this string,
 * or null if it is not stored locally.
 */
suspend fun String.fileResourcePath(): String? = getKoin().get<ValueParser>().valueToFilePath(this)

private fun String.toDateTimeFormat(crashReportController: CrashReportController = getKoin().get<CrashReportController>()) =
    try {
        LocalDateTime.parse(this).format(dateTimeFormat)
    } catch (e: Exception) {
        crashReportController.trackUnparseableValue("date-time")
        this
    }

private fun String.toDateFormat(crashReportController: CrashReportController = getKoin().get<CrashReportController>()) =
    try {
        LocalDate.parse(this).format(dateFormat)
    } catch (e: Exception) {
        crashReportController.trackUnparseableValue("date")
        this
    }

private fun String.toTimeFormat(crashReportController: CrashReportController = getKoin().get<CrashReportController>()) =
    try {
        LocalTime.parse(this).format(timeFormat)
    } catch (e: Exception) {
        crashReportController.trackUnparseableValue("time")
        this
    }

/**
 * Reports a value that could not be parsed as [format] without the value or the parser's message,
 * which contains it, so no personal data (e.g. a birth date) reaches the crash report.
 */
private fun CrashReportController.trackUnparseableValue(format: String) =
    trackError(IllegalArgumentException("Value could not be parsed as a $format"), null)

fun String.toColor(): Color {
    val color = this.replace("#", "")
    val colorLong =
        when (color.length) {
            6 -> {
                (0xFF shl 24).toLong() or color.toLong(16)
            }

            8 -> color.toLong(16)
            else -> throw IllegalArgumentException("Unknown color: $this")
        }
    return Color(colorLong)
}

fun String.toColorInt(): Int {
    val color = toColor()
    return color.toArgb()
}

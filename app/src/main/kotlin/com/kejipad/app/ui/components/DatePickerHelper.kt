package com.kejipad.app.ui.components

import android.app.DatePickerDialog
import android.content.Context
import com.kejipad.app.data.AppRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 调起系统原生日期选择器，并在选中日期后自动对齐为所在周的周一（yyyy-MM-dd）。
 */
internal fun showWeekMondayDatePicker(
    context: Context,
    currentDateStr: String,
    onPickedMonday: (String) -> Unit
) {
    val baseDate = AppRepository.normalizeAndAlignMonday(currentDateStr, alignToMonday = false)
        .mapCatching { LocalDate.parse(it, DateTimeFormatter.ISO_LOCAL_DATE) }
        .getOrElse { LocalDate.now() }

    DatePickerDialog(
        context,
        { _, year, monthZeroBased, dayOfMonth ->
            val pickedRaw = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, dayOfMonth)
            val mondayStr = AppRepository.normalizeAndAlignMonday(pickedRaw, alignToMonday = true)
                .getOrDefault(pickedRaw)
            onPickedMonday(mondayStr)
        },
        baseDate.year,
        baseDate.monthValue - 1,
        baseDate.dayOfMonth
    ).show()
}

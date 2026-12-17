package com.kejipad.app.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.ClassNote
import java.time.LocalDate

internal data class LectureRange(
    val label: String = "全部时间",
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val weeks: IntRange? = null,
    val unconfirmedOnly: Boolean = false
) {
    val isFiltered: Boolean
        get() = unconfirmedOnly || from != null || weeks != null

    fun contains(note: ClassNote, start: String): Boolean {
        if (!isFiltered) return true
        val lesson = parseDate(note.lessonDate)
        if (unconfirmedOnly) return lesson == null

        // Existing date and week filters still allow legacy records by creation date.
        val effective = lesson ?: parseDate(note.createdAtText) ?: return false
        val teachingWeeks = weeks
        return if (teachingWeeks != null) runCatching {
            Math.floorDiv(effective.toEpochDay() - LocalDate.parse(start).toEpochDay(), 7L).toInt() + 1 in teachingWeeks
        }.getOrDefault(false) else effective >= from!! && effective <= to!!
    }

    companion object {
        val unconfirmedLessonDate = LectureRange("日期待确认", unconfirmedOnly = true)

        private fun parseDate(value: String): LocalDate? {
            val fields = value.trim().substringBefore(' ').substringBefore('T').split('-', '/')
            if (fields.size != 3) return null
            return runCatching {
                LocalDate.of(fields[0].toInt(), fields[1].toInt(), fields[2].toInt())
            }.getOrNull()
        }
    }
}

@Composable
internal fun DateScope(range:LectureRange, change:(LectureRange)->Unit) {
    var open by remember { mutableStateOf(false) }
    var weeks by remember { mutableStateOf(false) }
    val ctx=LocalContext.current
    val now=LocalDate.now()
    val mon=now.minusDays(now.dayOfWeek.value-1L)
    fun choose(date:LocalDate, action:(LocalDate)->Unit) {
        DatePickerDialog(ctx,{_,y,m,d -> action(LocalDate.of(y,m+1,d))},date.year,date.monthValue-1,date.dayOfMonth).show()
    }
    Box {
        FilterChip(range.isFiltered,{open=true},{Text(range.label+" ▾",maxLines=1)})
        DropdownMenu(open,{open=false}) {
            listOf(LectureRange(),LectureRange("今天",now,now),LectureRange("最近7天",now.minusDays(6),now),
                LectureRange("最近30天",now.minusDays(29),now),LectureRange("本周",mon,mon.plusDays(6)),
                LectureRange("上周",mon.minusWeeks(1),mon.minusDays(1)),LectureRange("本月",now.withDayOfMonth(1),now.withDayOfMonth(now.lengthOfMonth()))).forEach { r ->
                DropdownMenuItem({Text(r.label)},{open=false;change(r)})
            }
            DropdownMenuItem({Text(LectureRange.unconfirmedLessonDate.label)}, {
                open = false
                change(LectureRange.unconfirmedLessonDate)
            })
            DropdownMenuItem({Text("自定义日期范围")},{
                open=false
                choose(range.from ?: now) { a ->
                    choose(maxOf(a,range.to ?: now)) { b ->
                        val l=minOf(a,b); val h=maxOf(a,b)
                        change(LectureRange("${l.toString().takeLast(5)} 至 ${h.toString().takeLast(5)}",l,h))
                    }
                }
            })
            DropdownMenuItem({Text("选择教学周范围")},{open=false;weeks=true})
        }
    }
    if(weeks){
        var first by remember { mutableStateOf(range.weeks?.first?.toString() ?: "1") }
        var last by remember { mutableStateOf(range.weeks?.last?.toString() ?: "16") }
        val a=first.toIntOrNull() ?: 0
        val b=last.toIntOrNull() ?: 0
        AlertDialog(onDismissRequest={weeks=false},title={Text("选择教学周范围")},text={
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(first,{first=it.filter(Char::isDigit).take(2)},Modifier.weight(1f),label={Text("起始周")})
                OutlinedTextField(last,{last=it.filter(Char::isDigit).take(2)},Modifier.weight(1f),label={Text("结束周")})
            }
        },confirmButton={TextButton(enabled=a in 1..b && b<=53,onClick={change(LectureRange("第${a}–${b}周",weeks=a..b));weeks=false}){Text("应用")}})
    }
}

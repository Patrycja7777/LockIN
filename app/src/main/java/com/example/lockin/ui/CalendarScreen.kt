package com.example.lockin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.lockin.data.CourseSummary
import com.example.lockin.data.StudyDate
import com.example.lockin.data.studyDeadlineLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarScreen(
    courses: List<CourseSummary>, selectedDay: Long, visibleMonth: Long, busy: Boolean,
    onDaySelected: (Long) -> Unit, onMonthChanged: (Int) -> Unit,
    onSetDeadlines: (List<String>, Long?) -> Unit, onOpenCourse: (String) -> Unit,
) {
    val active = remember(courses) { courses.filterNot { it.archived } }
    val dayCourses = remember(active, selectedDay) { active.filter { it.deadlineEpochDay == selectedDay } }
    val available = remember(active, selectedDay) { active.filter { it.deadlineEpochDay != selectedDay } }
    val otherDeadlines = remember(active, selectedDay) {
        active.filter { it.deadlineEpochDay != null && it.deadlineEpochDay != selectedDay }
            .sortedWith(compareBy<CourseSummary> { it.deadlineEpochDay }.thenBy { it.title })
    }
    val counts = remember(active) { active.mapNotNull { it.deadlineEpochDay }.groupingBy { it }.eachCount() }
    val month = StudyDate.fromEpochDay(visibleMonth).firstOfMonth()
    val selectedDate = StudyDate.fromEpochDay(selectedDay)
    val today = StudyDate.today()
    val listState = rememberLazyListState()
    var showAssignment by rememberSaveable { mutableStateOf(false) }
    var editCourseId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedDay) { listState.scrollToItem(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(), state = listState,
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "month") {
            MonthGrid(month, selectedDay, today.epochDay, counts, busy, onDaySelected, onMonthChanged)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Wybrano: ${selectedDate.formatted()}", Modifier.weight(1f))
                TextButton(onClick = { onDaySelected(today.epochDay) }, enabled = !busy) { Text("Dzisiaj") }
            }
        }
        item(key = "assignment") {
            Button(
                onClick = { showAssignment = true }, enabled = available.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(LockInIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Przypisz kurs do daty")
            }
            if (active.isEmpty()) Text("Dodaj kurs, aby przypisać termin nauki.", Modifier.padding(top = 8.dp))
            else if (available.isEmpty()) Text("Wszystkie aktualne kursy są już przypisane do tej daty.", Modifier.padding(top = 8.dp))
        }
        item(key = "day-heading") {
            Text("Terminy na ${selectedDate.formatted()}", style = MaterialTheme.typography.titleLarge)
            if (dayCourses.isEmpty()) Text("Brak kursów z terminem na ten dzień.", Modifier.padding(top = 8.dp))
        }
        items(dayCourses, key = { "deadline-${it.id}" }) { course ->
            DeadlineCard(
                course, today.epochDay, busy,
                onOpen = { onOpenCourse(course.id) }, onChange = { editCourseId = course.id },
                onRemove = { onSetDeadlines(listOf(course.id), null) },
            )
        }
        if (otherDeadlines.isNotEmpty()) {
            item(key = "other-heading") { Text("Pozostałe terminy", style = MaterialTheme.typography.titleLarge) }
            items(otherDeadlines, key = { "planned-${it.id}" }) { course ->
                val deadline = requireNotNull(course.deadlineEpochDay)
                Column(
                    Modifier.fillMaxWidth().clickable(enabled = !busy, role = Role.Button) { onDaySelected(deadline) }
                        .padding(vertical = 12.dp).testTag("planned-course-${course.id}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(course.title, style = MaterialTheme.typography.titleMedium)
                    Text("${StudyDate.fromEpochDay(deadline).formatted()} • ${studyDeadlineLabel(deadline, course.isComplete(), today.epochDay)}")
                    Text("Pokaż dzień", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (showAssignment) AssignCoursesDialog(
        courses = available, selectedDate = selectedDate, busy = busy,
        onDismiss = { if (!busy) showAssignment = false },
        onAssign = { ids -> onSetDeadlines(ids, selectedDay); showAssignment = false },
    )

    active.firstOrNull { it.id == editCourseId }?.let { course ->
        key(course.id) {
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = (course.deadlineEpochDay ?: selectedDay) * StudyDate.MILLIS_PER_DAY,
            )
            DatePickerDialog(
                onDismissRequest = { if (!busy) editCourseId = null },
                confirmButton = {
                    TextButton(
                        enabled = !busy && pickerState.selectedDateMillis != null,
                        onClick = {
                            pickerState.selectedDateMillis?.let { millis ->
                                val day = millis / StudyDate.MILLIS_PER_DAY
                                onDaySelected(day)
                                onSetDeadlines(listOf(course.id), day)
                                editCourseId = null
                            }
                        },
                    ) { Text("Zapisz termin") }
                },
                dismissButton = { TextButton(onClick = { editCourseId = null }, enabled = !busy) { Text("Anuluj") } },
            ) { DatePicker(state = pickerState) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthGrid(
    month: StudyDate, selectedDay: Long, today: Long, counts: Map<Long, Int>, busy: Boolean,
    onDaySelected: (Long) -> Unit, onMonthChanged: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonthChanged(-1) }, enabled = !busy && (month.year > 1900 || month.month > 1)) {
                Icon(LockInIcons.Previous, contentDescription = "Poprzedni miesiąc")
            }
            Text(month.monthTitle, Modifier.weight(1f).testTag("calendar-month"), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            IconButton(onClick = { onMonthChanged(1) }, enabled = !busy && (month.year < 2100 || month.month < 12)) {
                Icon(LockInIcons.Next, contentDescription = "Następny miesiąc")
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { name ->
                Text(name, Modifier.weight(1f).padding(vertical = 8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
        val weeks = (month.firstWeekday + month.daysInMonth + 6) / 7
        repeat(weeks) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { weekday ->
                    val day = week * 7 + weekday - month.firstWeekday + 1
                    Box(Modifier.weight(1f).height(52.dp).padding(2.dp)) {
                        if (day in 1..month.daysInMonth) {
                            val date = month.copy(day = day)
                            val epochDay = date.epochDay
                            val isSelected = epochDay == selectedDay
                            val count = counts[epochDay] ?: 0
                            Surface(
                                onClick = { onDaySelected(epochDay) }, enabled = !busy,
                                modifier = Modifier.fillMaxSize().testTag("calendar-day-$epochDay").semantics(mergeDescendants = true) {
                                    contentDescription = "${date.formatted()}. Terminy kursów: $count"
                                    role = Role.Button
                                    selected = isSelected
                                },
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                border = if (epochDay == today) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            ) {
                                Column(
                                    Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(day.toString(), fontWeight = if (isSelected || epochDay == today) FontWeight.Bold else FontWeight.Normal)
                                    if (count > 0) Box(
                                        Modifier.padding(top = 3.dp).size(5.dp).background(
                                            if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        ),
                                    ) else Spacer(Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeadlineCard(course: CourseSummary, today: Long, busy: Boolean, onOpen: () -> Unit, onChange: () -> Unit, onRemove: () -> Unit) {
    val deadline = requireNotNull(course.deadlineEpochDay)
    Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(course.title, style = MaterialTheme.typography.titleLarge)
                    Text("Naucz się do: ${StudyDate.fromEpochDay(deadline).formatted()}")
                    Text(
                        studyDeadlineLabel(deadline, course.isComplete(), today),
                        color = if (deadline < today && !course.isComplete()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CourseProgressRing(course.percent())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpen, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Otwórz kurs") }
                TextButton(onClick = onChange, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Zmień termin") }
            }
            TextButton(onClick = onRemove, enabled = !busy, modifier = Modifier.align(Alignment.End)) { Text("Usuń termin") }
        }
    }
}

@Composable
private fun AssignCoursesDialog(courses: List<CourseSummary>, selectedDate: StudyDate, busy: Boolean, onDismiss: () -> Unit, onAssign: (List<String>) -> Unit) {
    var selectedIds by rememberSaveable(selectedDate.epochDay) { mutableStateOf(emptyList<String>()) }
    val validIds = selectedIds.filter { id -> courses.any { it.id == id } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Przypisz kursy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Termin nauki: ${selectedDate.formatted()}")
                Text("Wybierz jeden lub kilka kursów. Każdy kurs ma jeden termin nauki.")
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    courses.forEach { course ->
                        val checked = course.id in selectedIds
                        Row(
                            Modifier.fillMaxWidth().testTag("assign-course-${course.id}")
                                .toggleable(value = checked, enabled = !busy, role = Role.Checkbox) {
                                    selectedIds = if (checked) selectedIds - course.id else selectedIds + course.id
                                }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked, onCheckedChange = null, enabled = !busy)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(course.title)
                                course.deadlineEpochDay?.let {
                                    Text("Przeniesie termin z ${StudyDate.fromEpochDay(it).formatted()}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAssign(validIds) }, enabled = !busy && validIds.isNotEmpty()) { Text("Przypisz") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Anuluj") } },
    )
}

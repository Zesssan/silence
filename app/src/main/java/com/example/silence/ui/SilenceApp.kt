package com.example.silence.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.silence.ui.courses.CourseEditorScreen
import com.example.silence.ui.courses.CourseListScreen
import com.example.silence.ui.importer.ImportPreviewScreen
import com.example.silence.ui.settings.PeriodSettingsScreen
import com.example.silence.ui.settings.SilenceSettingsScreen
import com.example.silence.ui.settings.TimetableSettingsScreen
import com.example.silence.ui.weekly.ImportKind
import com.example.silence.ui.weekly.WeekScreen

@Composable
fun SilenceApp(viewModel: AppViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::parseExcel) }
    val htmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::parseHtml) }
    val calendarImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::parseIcs) }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::importBackup) }
    val icsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri -> uri?.let(viewModel::exportIcs) }
    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(viewModel::exportBackup) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }
    LaunchedEffect(state.pendingImport) {
        if (state.pendingImport.isNotEmpty() && nav.currentDestination?.route != "import_preview") nav.navigate("import_preview")
    }

    Box(Modifier.fillMaxSize()) {
        when {
            state.loading || state.snapshot == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                val snapshot = checkNotNull(state.snapshot)
                NavHost(navController = nav, startDestination = "week") {
                    composable("week") {
                        WeekScreen(
                            snapshot = snapshot,
                            onCourse = { nav.navigate("course_edit?courseId=$it") },
                            onAddCourse = { nav.navigate("course_edit?courseId=-1") },
                            onImport = { kind ->
                                when (kind) {
                                    ImportKind.CALENDAR -> calendarImportLauncher.launch(arrayOf("text/calendar", "text/plain", "application/octet-stream"))
                                    ImportKind.EXCEL -> excelLauncher.launch(arrayOf("application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream"))
                                    ImportKind.HTML -> htmlLauncher.launch(arrayOf("text/html", "text/plain", "application/octet-stream"))
                                    ImportKind.BACKUP -> backupImportLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                }
                            },
                            onExport = { icsLauncher.launch("silence课程表.ics") },
                            onCourses = { nav.navigate("course_list") },
                            onSettings = { nav.navigate("settings") },
                            onPeriods = { nav.navigate("periods") },
                            onSilence = { nav.navigate("silence") },
                            onSilenceEnabledChange = { enabled -> viewModel.updateSilence(enabled = enabled) },
                            onSelectTimetable = viewModel::selectTimetable,
                            onCreateTimetable = viewModel::createTimetable,
                            onWeekChange = { viewModel.saveTimetable(snapshot.active.copy(currentWeek = it)) },
                            onSaveEvent = viewModel::saveEvent,
                            onDeleteEvent = viewModel::deleteEvent
                        )
                    }
                    composable("course_list") {
                        CourseListScreen(
                            courses = snapshot.courses,
                            onBack = { nav.popBackStack() },
                            onCourse = { nav.navigate("course_edit?courseId=$it") },
                            onAdd = { nav.navigate("course_edit?courseId=-1") },
                            onDelete = viewModel::deleteCourse,
                            onClear = viewModel::clearCourses
                        )
                    }
                    composable(
                        route = "course_edit?courseId={courseId}",
                        arguments = listOf(navArgument("courseId") { type = NavType.LongType; defaultValue = -1L })
                    ) { entry ->
                        val id = entry.arguments?.getLong("courseId") ?: -1L
                        CourseEditorScreen(
                            existing = snapshot.courses.firstOrNull { it.course.id == id },
                            timetable = snapshot.active,
                            onBack = { nav.popBackStack() },
                            onSave = { course, sessions -> viewModel.saveCourse(course, sessions); nav.popBackStack() }
                        )
                    }
                    composable("settings") {
                        TimetableSettingsScreen(
                            snapshot = snapshot,
                            onBack = { nav.popBackStack() },
                            onSave = viewModel::saveTimetable,
                            onDefault = viewModel::setDefaultTimetable,
                            onPeriods = { nav.navigate("periods") },
                            onCourses = { nav.navigate("course_list") },
                            onBackup = { backupExportLauncher.launch("silence完整备份.json") },
                            onDeleteTimetable = viewModel::deleteTimetable
                        )
                    }
                    composable("periods") {
                        PeriodSettingsScreen(
                            timetable = snapshot.active,
                            initial = snapshot.periods,
                            onBack = { nav.popBackStack() },
                            onSave = { viewModel.savePeriods(it); nav.popBackStack() }
                        )
                    }
                    composable("silence") {
                        SilenceSettingsScreen(
                            settings = snapshot.settings,
                            onBack = { nav.popBackStack() },
                            onUpdate = viewModel::updateSilence,
                            onAutoStartChange = viewModel::updateAutoStart
                        )
                    }
                    composable("import_preview") {
                        ImportPreviewScreen(
                            title = state.importTitle,
                            courses = state.pendingImport,
                            onBack = { viewModel.cancelImport(); nav.popBackStack() },
                            onConfirm = { viewModel.confirmImport(); nav.popBackStack() }
                        )
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(20.dp))
    }
}

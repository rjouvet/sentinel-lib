package io.idnow.sentinel.sample.ui.report

import androidx.lifecycle.ViewModel
import io.idnow.sentinel.SecurityReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the most recent [SecurityReport] for display.
 * In this sample app the report is passed directly from the nav graph,
 * but a real integration would produce the report here and expose it as state.
 */
class ReportViewModel : ViewModel() {
    private val _report = MutableStateFlow<SecurityReport?>(null)
    val report: StateFlow<SecurityReport?> = _report.asStateFlow()

    fun setReport(report: SecurityReport?) {
        _report.value = report
    }
}

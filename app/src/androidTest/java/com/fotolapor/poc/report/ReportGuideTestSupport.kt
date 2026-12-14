package com.fotolapor.poc.report

import android.os.SystemClock
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick

/** Also supports a previously acknowledged guide, or a fixture with a plain gallery editor. */
internal fun continuePastReportGuideIfShown(
    ui: SemanticsNodeInteractionsProvider,
    skip: () -> Unit = { ui.onNodeWithTag("report-guide-skip").performClick() },
) {
    val nextScreen = hasTestTag("design-families") or hasTestTag("beta-editor") or
        hasTestTag("auto-begin") or hasTestTag("report-creation-gateway")
    val deadline = SystemClock.elapsedRealtime() + 15_000
    while (SystemClock.elapsedRealtime() < deadline) {
        if (ui.onAllNodesWithTag("report-guide-skip").fetchSemanticsNodes().isNotEmpty()) {
            skip()
            return
        }
        if (ui.onAllNodes(nextScreen).fetchSemanticsNodes().isNotEmpty()) return
        SystemClock.sleep(60)
    }
    error("Report guide or new report configuration did not appear")
}

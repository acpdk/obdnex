package com.acpdk.obdnex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.ClearOutcome
import com.acpdk.obdnex.core.ClearReason
import com.acpdk.obdnex.core.ClearReply
import com.acpdk.obdnex.core.CodeKind
import com.acpdk.obdnex.core.TroubleCode
import com.acpdk.obdnex.core.clearReason
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.DkButton
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.Sheet
import com.acpdk.obdnex.ui.kit.SheetFoot
import com.acpdk.obdnex.ui.kit.SheetHead
import com.acpdk.obdnex.ui.kit.Tone

val ClearReason.label
    get() = when (this) {
        ClearReason.Conditions -> R.string.clear_reason_conditions
        ClearReason.Tool -> R.string.clear_reason_tool
        ClearReason.Unsupported -> R.string.clear_reason_unsupported
        ClearReason.Pending -> R.string.clear_reason_pending
        ClearReason.Other -> R.string.clear_reason_other
    }

@Composable
fun ClearSheet(replies: List<ClearReply>, codes: List<TroubleCode>, onDismiss: () -> Unit) = Sheet(onDismiss) {
    val failed = replies.filter { it.outcome != ClearOutcome.Cleared }
    val back = codes.any { it.kind != CodeKind.Permanent }
    val permanent = codes.any { it.kind == CodeKind.Permanent }
    val (title, body) = when {
        replies.none { it.outcome == ClearOutcome.Cleared } -> R.string.clear_failed_title to R.string.clear_failed_text
        failed.isNotEmpty() || back -> R.string.clear_partial_title to R.string.clear_partial_text
        else -> R.string.clear_done_title to R.string.clear_done_text
    }
    SheetHead(stringResource(title), stringResource(body))
    Column(Modifier.padding(horizontal = DkSpace.s5, vertical = DkSpace.s3), Arrangement.spacedBy(DkSpace.s2)) {
        failed.forEach { reply ->
            val where = reply.module?.let { stringResource(it.role.label, it.id) } ?: stringResource(R.string.clear_obd)
            val reason = clearReason(reply.reason)
            val text = when {
                reply.outcome == ClearOutcome.Silent -> stringResource(R.string.clear_silent)
                reason == ClearReason.Other -> stringResource(R.string.clear_reason_other, reply.reason ?: 0)
                else -> stringResource(reason.label)
            }
            Banner(text, tone = Tone.Danger, title = where)
        }
        if (back) Banner(stringResource(R.string.clear_codes_back), tone = Tone.Warn)
        if (permanent) Banner(stringResource(R.string.clear_codes_permanent))
    }
    SheetFoot { DkButton(stringResource(R.string.done), onDismiss) }
}

@Composable
fun <T> ClearResult(model: ReadViewModel<Report<T>>, codes: (T) -> List<TroubleCode>) {
    val replies by model.cleared.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    val ready = state
    val shown = replies
    if (ready !is Load.Ready || shown == null) return
    ClearSheet(shown, codes(ready.value.scan), model::dismissCleared)
}

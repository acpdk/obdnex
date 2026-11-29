package com.acpdk.obdnex.drive

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.DRIVE_TESTS
import com.acpdk.obdnex.core.DriveTestKind
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.Tone

@Composable
fun DriveTestsScreen(onBack: () -> Unit, onTest: (DriveTestKind) -> Unit) {
    Page(stringResource(R.string.drive_tests), onBack) {
        item { Banner(stringResource(R.string.drive_tests_safety), tone = Tone.Warn) }
        item {
            Group(stringResource(R.string.choose_test)) {
                DRIVE_TESTS.forEach { test ->
                    row {
                        RowItem(
                            stringResource(test.kind.title),
                            sub = stringResource(test.kind.summary),
                            meta = stringResource(if (test.kind.driving) R.string.while_driving else R.string.parked),
                            onClick = { onTest(test.kind) },
                        )
                    }
                }
            }
        }
    }
}

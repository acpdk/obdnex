package app.obdmain.drive

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.obdmain.R
import app.obdmain.core.DRIVE_TESTS
import app.obdmain.core.DriveTestKind
import app.obdmain.ui.kit.Banner
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.Page
import app.obdmain.ui.kit.RowItem
import app.obdmain.ui.kit.Tone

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

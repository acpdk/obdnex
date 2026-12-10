package com.acpdk.obdnex.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code the app runs from launch to its first screen, so it is compiled ahead of time on install.
 * Run with `./gradlew :app:generateBaselineProfile`; the profile lands in `app/src/release/generated/baselineProfiles`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = "com.acpdk.obdnex", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
    }
}

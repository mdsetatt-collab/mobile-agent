package com.mobileagent.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MobileAgentUiAutomatorTest {
    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = UiDevice.getInstance(instrumentation)
        device.pressHome()
        val context = instrumentation.targetContext
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        intent?.let(context::startActivity)
        device.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), 5_000)
    }

    @Test
    fun appShowsAccessibilityEntryPoint() {
        assertTrue(device.hasObject(By.text("Mobile Agent")))
        assertTrue(
            device.hasObject(By.text("Open Accessibility settings")) ||
                device.hasObject(By.text("What should I do?"))
        )
    }
}

package com.jiitsphere.app

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

class DemoFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    private fun await(id: String, ms: Long = 90_000) =
        assertNotNull("missing $id", device.wait(Until.findObject(By.res(id)), ms))

    private fun click(id: String) {
        var node = device.findObject(By.res(id))
        if (node == null && id.startsWith("chip-")) {
            val y = device.findObject(By.res("chip-Attendance"))?.visibleCenter?.y ?: device.findObject(By.res("chip-Grades"))?.visibleCenter?.y
            if (y != null) repeat(3) {
                if (device.findObject(By.res(id)) == null) device.swipe(device.displayWidth * 9 / 10, y, device.displayWidth / 10, y, 20)
            }
        }
        node = device.wait(Until.findObject(By.res(id)), 30_000)
        assertNotNull("missing $id", node)
        node.click()
    }

    @Test
    fun demoSignInBrowsePortalAndSignOut() {
        val context = instrumentation.targetContext
        val intent = Intent(context, MainActivity::class.java).putExtra("resetSession", true)
        ActivityScenario.launch<MainActivity>(intent).use {
            await("materials-list")
            assertNotNull(device.wait(Until.findObject(By.textContains("Sem")), 90_000))
            Thread.sleep(2000)
            shot("01-study-material")

            click("tab-portal")
            await("try-demo")
            shot("02-login")
            click("try-demo")

            await("chip-Attendance")
            assertNotNull(device.wait(Until.findObject(By.text("Demo")), 30_000))
            await("target-menu", 60_000)
            Thread.sleep(1500)
            shot("03-attendance")

            for (chip in listOf("Grades", "Exams", "Subjects", "Fees", "Profile")) {
                click("chip-$chip")
                device.wait(Until.gone(By.res("loading")), 60_000)
                Thread.sleep(1500)
                shot("04-${chip.lowercase()}")
            }
            assertNotNull(device.wait(Until.findObject(By.text("Dhirender Choudhary")), 60_000))

            click("sign-out")
            await("try-demo", 15_000)
        }
    }

    private fun shot(name: String) {
        val file = File(instrumentation.targetContext.getExternalFilesDir("shots"), "$name.png")
        file.parentFile?.mkdirs()
        device.takeScreenshot(file)
    }
}

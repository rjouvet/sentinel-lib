package io.idnow.sentinel

import android.app.Activity
import android.view.View
import android.view.Window
import android.view.WindowManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class UISecurityHelperTest {

    @Test
    fun `secureWindow adds FLAG_SECURE to window`() {
        val mockWindow = mockk<Window>(relaxed = true)
        val mockActivity = mockk<Activity>(relaxed = true)
        every { mockActivity.window } returns mockWindow

        UISecurityHelper.secureWindow(mockActivity)

        verify { mockWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    @Test
    fun `secureView sets filterTouchesWhenObscured to true`() {
        val mockView = mockk<View>(relaxed = true)

        UISecurityHelper.secureView(mockView)

        verify { mockView.filterTouchesWhenObscured = true }
    }
}

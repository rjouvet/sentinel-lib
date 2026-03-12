package io.idnow.sentinel

import android.app.Activity
import android.view.View
import android.view.WindowManager

/**
 * UI hardening utilities. Separated from [SecurityEvaluatorContract] —
 * UI hardening has no relation to evaluation logic.
 */
object UISecurityHelper {

    /**
     * Apply [WindowManager.LayoutParams.FLAG_SECURE] to the given Activity's window.
     * Must be called before [Activity.setContentView].
     */
    fun secureWindow(activity: Activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    /**
     * Enable touch filtering on a security-sensitive [View] to prevent tapjacking.
     * Sets [View.setFilterTouchesWhenObscured] to true.
     */
    fun secureView(view: View) {
        view.filterTouchesWhenObscured = true
    }
}

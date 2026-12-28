package com.twetf.dividend.ui.common

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Requests a gentle one-time Google Play In-App Review once the user records their 3rd transaction.
 */
object InAppReviewHelper {
    private const val PREFS_NAME = "review_prefs"
    private const val KEY_HAS_REQUESTED = "has_requested_review"
    private const val MIN_TX_COUNT_FOR_REVIEW = 3

    fun maybeRequestReview(activity: Activity?, totalTransactionCount: Int) {
        if (activity == null || totalTransactionCount < MIN_TX_COUNT_FOR_REVIEW) return
        val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_HAS_REQUESTED, false)) return

        prefs.edit().putBoolean(KEY_HAS_REQUESTED, true).apply()

        runCatching {
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { requestTask ->
                if (requestTask.isSuccessful) {
                    val reviewInfo = requestTask.result
                    manager.launchReviewFlow(activity, reviewInfo)
                }
            }
        }
    }
}

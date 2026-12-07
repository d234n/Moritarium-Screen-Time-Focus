package com.project.moritarium

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val username: String,
    @SerialName("auth_id") val authId: String,
    @SerialName("display_name") val displayName: String,
    val email: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("total_trees") val totalTrees: Int = 0,
    @SerialName("is_strict_mode") val isStrictMode: Boolean = false,
    @SerialName("strict_mode_activated_at") val strictModeActivatedAt: String? = null,
    @SerialName("is_dark_theme") val isDarkTheme: Boolean = false,
    @SerialName("is_english") val isEnglish: Boolean = false,
    @SerialName("haptic_feedback") val hapticFeedback: Boolean = true
)

@Serializable
data class ShieldRecord(
    @SerialName("shield_id") val shieldId: Long? = null,
    val username: String,
    @SerialName("package_name") val packageName: String,
    @SerialName("app_name") val appName: String,
    @SerialName("daily_limit_minutes") val dailyLimitMinutes: Int = 90,
    @SerialName("is_active") val isActive: Boolean = true
)

@Serializable
data class StoreItemRecord(
    @SerialName("item_id") val itemId: String,
    @SerialName("item_name") val itemName: String,
    val description: String? = null,
    @SerialName("price_idr") val priceIdr: Double,
    @SerialName("is_available") val isAvailable: Boolean = true
)

@Serializable
data class StoreTransactionRecord(
    @SerialName("transaction_id") val transactionId: String? = null,
    val username: String,
    @SerialName("item_id") val itemId: String,
    @SerialName("target_calendar_date") val targetCalendarDate: String,
    @SerialName("payment_gateway_ref") val paymentGatewayRef: String,
    @SerialName("amount_paid") val amountPaid: Double,
    @SerialName("payment_status") val paymentStatus: String = "SUCCESS",
    @SerialName("payment_provider") val paymentProvider: String = "SANDBOX"
)

@Serializable
data class ForestCalendarRecord(
    @SerialName("calendar_id") val calendarId: Long? = null,
    val username: String,
    @SerialName("log_date") val logDate: String,
    @SerialName("tree_type") val treeType: String,
    @SerialName("drawable_res_name") val drawableResName: String,
    @SerialName("transaction_id") val transactionId: String? = null
)

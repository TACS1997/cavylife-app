package com.cavylife

import android.content.Context
import android.net.Uri

/**
 * Money left in PocketSafe (the owner's budget app), read only. PocketSafe answers only this app, and only with the budgets
 * switched on in its settings (its ShareProvider). [left] as PocketSafe last worked it out, at [at].
 */
data class PocketBudget(val id: String, val name: String, val left: Double, val currency: String, val at: Long)

object PocketSafe {
    private const val PKG = "com.pocketsafe.app"

    fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(PKG, 0) }.isSuccess

    /** The shared budgets; empty when sharing is off, or PocketSafe is missing or too old. */
    fun budgets(ctx: Context): List<PocketBudget> = runCatching {
        ctx.contentResolver.query(Uri.parse("content://$PKG.share/budgets"), null, null, null, null)?.use { c ->
            List(c.count) { c.moveToPosition(it); PocketBudget(c.getString(0), c.getString(1), c.getDouble(2), c.getString(3), c.getLong(4)) }
        }
    }.getOrNull().orEmpty()

    fun open(ctx: Context) { ctx.packageManager.getLaunchIntentForPackage(PKG)?.let { runCatching { ctx.startActivity(it) } } }
}

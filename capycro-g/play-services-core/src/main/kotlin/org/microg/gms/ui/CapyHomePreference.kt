/*
 * SPDX-FileCopyrightText: 2026 Capy team
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.gms.R
import org.microg.gms.auth.AuthConstants
import org.microg.gms.ui.updater.CapyApps

/**
 * The card at the top of Capycro-G: which Google account CapyTube can use, whether CapyTube is
 * installed, and a button for each of the two things people come here for.
 */
class CapyHomePreference @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : Preference(context, attrs) {
    init {
        layoutResource = R.layout.preference_capy_home
        isSelectable = false
        isPersistent = false
    }

    /** Reads the accounts and CapyTube again, after coming back from signing in. */
    fun refresh() = notifyChanged()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.isClickable = false
        val accounts = AccountManager.get(context).getAccountsByType(AuthConstants.DEFAULT_ACCOUNT_TYPE)
        (holder.findViewById(R.id.capy_home_account) as TextView).text = when {
            accounts.isEmpty() -> context.getString(R.string.capy_home_no_account)
            accounts.size == 1 -> context.getString(R.string.capy_home_signed_in, accounts[0].name)
            else -> context.getString(R.string.capy_home_signed_in_more, accounts[0].name, accounts.size - 1)
        }
        val tube = CapyApps.installed(context, CapyApps.TUBE)
        (holder.findViewById(R.id.capy_home_tube) as TextView).setText(if (tube) R.string.capy_home_tube_ready else R.string.capy_home_tube_missing)
        (holder.findViewById(R.id.capy_home_open) as TextView).apply {
            setText(if (tube) R.string.capy_home_open else R.string.capy_home_get)
            setOnClickListener { CapyApps.open(context, CapyApps.TUBE) }
        }
        holder.findViewById(R.id.capy_home_add).setOnClickListener {
            AccountManager.get(context).addAccount(AuthConstants.DEFAULT_ACCOUNT_TYPE, null, null, null, context as? Activity, null, null)
        }
    }
}

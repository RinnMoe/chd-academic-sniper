package com.chd.academicsniper.core

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地多账号凭据库（支持多个学号之间快速切换）。
 *
 * 仅保存在本机应用私有 SharedPreferences 中，不上传任何服务器。
 */
data class SavedAccount(
    val accountId: String,
    val name: String,
    val token: String,
    val profileJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

class AccountStore(context: Context) {

    private val prefs = context.getSharedPreferences("sniper_accounts", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ACCOUNTS = "accounts_json"

        fun accountKeyOf(profile: UserProfile): String =
            profile.xh?.trim()?.takeIf { it.isNotEmpty() }
                ?: profile.id.trim()

        internal fun serialize(accounts: List<SavedAccount>): String {
            val arr = JSONArray()
            accounts.forEach { a ->
                arr.put(
                    JSONObject().apply {
                        put("accountId", a.accountId)
                        put("name", a.name)
                        put("token", a.token)
                        put("profileJson", a.profileJson)
                        put("updatedAt", a.updatedAt)
                    }
                )
            }
            return arr.toString()
        }

        internal fun deserialize(raw: String?): List<SavedAccount> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = ArrayList<SavedAccount>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("accountId").trim()
                    val token = obj.optString("token").trim()
                    if (id.isEmpty() || token.isEmpty()) continue
                    out.add(
                        SavedAccount(
                            accountId = id,
                            name = obj.optString("name").trim().ifEmpty { id },
                            token = token,
                            profileJson = obj.optString("profileJson").trim(),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
                out.sortedByDescending { it.updatedAt }
            }.getOrDefault(emptyList())
        }

        internal fun upsertList(
            existing: List<SavedAccount>,
            account: SavedAccount
        ): List<SavedAccount> {
            val filtered = existing.filterNot { it.accountId == account.accountId }
            return (listOf(account) + filtered).sortedByDescending { it.updatedAt }
        }

        internal fun removeFromList(
            existing: List<SavedAccount>,
            accountId: String
        ): List<SavedAccount> = existing.filterNot { it.accountId == accountId }
    }

    @Synchronized
    fun loadAll(): List<SavedAccount> = deserialize(prefs.getString(KEY_ACCOUNTS, null))

    @Synchronized
    fun upsert(profile: UserProfile, token: String): List<SavedAccount> {
        val id = accountKeyOf(profile)
        val cleanToken = token.trim()
        if (id.isEmpty() || cleanToken.isEmpty()) return loadAll()
        val item = SavedAccount(
            accountId = id,
            name = profile.name.trim().ifEmpty { id },
            token = cleanToken,
            profileJson = profile.json.toString(),
            updatedAt = System.currentTimeMillis()
        )
        val updated = upsertList(loadAll(), item)
        prefs.edit { putString(KEY_ACCOUNTS, serialize(updated)) }
        return updated
    }

    @Synchronized
    fun remove(accountId: String): List<SavedAccount> {
        val updated = removeFromList(loadAll(), accountId)
        prefs.edit { putString(KEY_ACCOUNTS, serialize(updated)) }
        return updated
    }
}

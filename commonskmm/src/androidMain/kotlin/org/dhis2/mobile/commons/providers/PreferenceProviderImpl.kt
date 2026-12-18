package org.dhis2.mobile.commons.providers

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.SerializationException
import org.dhis2.mobile.commons.biometrics.CiphertextWrapper
import org.dhis2.mobile.commons.serialization.appJson
import org.hisp.dhis.android.core.arch.storage.internal.AndroidSecureStore
import org.hisp.dhis.android.core.arch.storage.internal.ChunkedSecureStore
import org.hisp.dhis.android.core.arch.storage.internal.SecureStore
import timber.log.Timber

const val PREF_URLS = "PREF_URLS"

class PreferenceProviderImpl internal constructor(
    private val sharedPreferences: SharedPreferences,
    secureStore: SecureStore,
) : PreferenceProvider {
    constructor(context: Context) : this(
        context.getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE),
        AndroidSecureStore(context),
    )

    private val css = ChunkedSecureStore(secureStore)

    init {
        sharedPreferences.edit { remove(SECURE_PASS) }
    }

    override fun getSecureValue(
        key: String,
        default: String?,
    ): String? = css.getData(key) ?: default

    override fun secureValue(
        key: String,
        value: Any?,
    ) {
        if (value is String) {
            css.setData(key, value)
        } else {
            setValue(key, value)
        }
    }

    override fun setValue(
        key: String,
        value: Any?,
    ) {
        value?.let {
            when (it) {
                is String -> {
                    sharedPreferences.edit { putString(key, it) }
                }

                is Boolean -> {
                    sharedPreferences.edit { putBoolean(key, it) }
                }

                is Int -> {
                    sharedPreferences.edit { putInt(key, it) }
                }

                is Long -> {
                    sharedPreferences.edit { putLong(key, it) }
                }

                is Float -> {
                    sharedPreferences.edit { putFloat(key, it) }
                }

                is Set<*> -> {
                    if (it.all { element -> element is String }) {
                        @Suppress("UNCHECKED_CAST")
                        val stringSet = it as Set<String>
                        sharedPreferences.edit { putStringSet(key, stringSet) }
                    } else {
                        Timber.e("Attempted to save a Set for key '$key' that does not exclusively contain Strings. Skipping.")
                    }
                }
            }
        } ?: removeValue(key)
    }

    override fun updateLoginServers(serverUrl: String) {
        (getSet(PREF_URLS, HashSet()) as HashSet).apply {
            if (!contains(serverUrl)) {
                add(serverUrl)
            }
            setValue(PREF_URLS, this)
        }
    }

    override fun removeValue(key: String) {
        if (contains(key)) {
            sharedPreferences.edit { remove(key) }
        }
    }

    override fun getString(
        key: String,
        default: String?,
    ): String? = sharedPreferences.getString(key, default)

    override fun getBoolean(
        key: String,
        default: Boolean,
    ): Boolean = sharedPreferences.getBoolean(key, default)

    override fun getInt(
        key: String,
        default: Int,
    ): Int = sharedPreferences.getInt(key, default)

    override fun getLong(
        key: String,
        default: Long,
    ): Long? = sharedPreferences.getLong(key, default)

    override fun getFloat(
        key: String,
        default: Float,
    ): Float? = sharedPreferences.getFloat(key, default)

    override fun getSet(
        key: String,
        default: Set<String>,
    ): Set<String>? =
        sharedPreferences.getStringSet(
            key,
            default,
        )

    override fun getList(
        key: String,
        default: List<String>,
    ): List<String> = getString(key, null)?.let { appJson.decodeFromString<List<String>>(it) } ?: default

    override fun contains(vararg keys: String): Boolean =
        keys.all { key ->
            sharedPreferences.contains(key) or
                css
                    .getAllKeys()
                    .any { storedKey -> storedKey.startsWith(key) }
        }

    override fun saveUserCredentials(
        serverUrl: String,
        userName: String,
        pass: String?,
    ) {
        setValue(SECURE_CREDENTIALS, true)
        setValue(SECURE_SERVER_URL, serverUrl)
        setValue(SECURE_USER_NAME, userName)
        pass?.let { secureValue(SECURE_PASS, it) }
    }

    override fun saveBiometricCredentials(ciphertextWrapper: CiphertextWrapper) {
        saveAsJson(BIOMETRIC_CREDENTIALS, ciphertextWrapper)
    }

    /** Credentials that can't be read give null; the keys old release builds stored are read by [CiphertextWrapper]. */
    override fun getBiometricCredentials(): CiphertextWrapper? =
        try {
            getObjectFromJson<CiphertextWrapper?>(BIOMETRIC_CREDENTIALS, null)
        } catch (_: SerializationException) {
            null
        }

    override fun areCredentialsSet(): Boolean = getBoolean(SECURE_CREDENTIALS, false)

    override fun areSameCredentials(
        serverUrl: String?,
        userName: String?,
    ): Boolean =
        getString(SECURE_SERVER_URL, "") == serverUrl &&
            getString(SECURE_USER_NAME, "") == userName

    override fun clear() {
        sharedPreferences.edit { clear() }
    }
    // endregion
}

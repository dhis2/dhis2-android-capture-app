package org.dhis2.data.server

import android.content.Context
import android.os.Build
import org.conscrypt.Conscrypt
import timber.log.Timber
import java.security.NoSuchAlgorithmException
import java.security.Security
import javax.net.ssl.SSLContext

object SSLContextInitializer {
    fun initializeSSLContext(context: Context?) {
        try {
            SSLContext.getInstance("TLSv1.2")
            Timber.i("%s Initialized", SSLContextInitializer::class.java.simpleName)
        } catch (e: NoSuchAlgorithmException) {
            Timber.e(SSLContextInitializer::class.java.simpleName, e.toString())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                Security.insertProviderAt(Conscrypt.newProvider(), 1)
            } catch (e: Throwable) {
                Timber.e(SSLContextInitializer::class.java.simpleName, e.toString())
            }
        }
    }
}

package app.toquechef.recipes

import android.content.Context
import android.util.Log
import app.toquechef.R
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Android 6 ne connaît pas la racine « Sectigo Public Server Authentication Root R46 » (2023),
 * utilisée par le CDN des photos communautaires (`mc-web-user-content-cdn.tecpal.com`) : chaque
 * téléchargement échouait en « Trust anchor for certification path not found ».
 *
 * On combine le magasin système avec un magasin contenant cette racine et son intermédiaire :
 * la chaîne système est essayée d'abord, et le second magasin ne sert qu'en recours. La
 * vérification n'est jamais désactivée.
 */
// Trust manager volontairement custom : le magasin système est essayé d'abord, le second ne sert
// qu'en recours, la vérification n'est jamais désactivée (voir l'en-tête).
@Suppress("CustomX509TrustManager")
object ExtraTls {
    @Volatile
    private var cached: SSLSocketFactory? = null

    fun socketFactory(context: Context): SSLSocketFactory {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val system = trustManagers(null)
            val extras = trustManagers(keyStore(context))
            val tm = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                    system.checkClientTrusted(chain, authType)

                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                    try {
                        system.checkServerTrusted(chain, authType)
                    } catch (first: CertificateException) {
                        try {
                            extras.checkServerTrusted(chain, authType)
                        } catch (second: CertificateException) {
                            Log.w("ToqueChef", "TLS refusé : ${second.message}")
                            throw second
                        }
                    }
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
            }
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf<TrustManager>(tm), null)
            return ctx.socketFactory.also { cached = it }
        }
    }

    private fun keyStore(context: Context): KeyStore {
        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        val cf = CertificateFactory.getInstance("X.509")
        for ((alias, id) in listOf("sectigo_ca_r36" to R.raw.sectigo_ca_r36, "sectigo_root_r46" to R.raw.sectigo_root_r46)) {
            context.resources.openRawResource(id).use { input ->
                ks.setCertificateEntry(alias, cf.generateCertificate(input) as X509Certificate)
            }
        }
        return ks
    }

    private fun trustManagers(store: KeyStore?): X509TrustManager {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(store)
        return tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
    }
}

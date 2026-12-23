package com.adbappcontrol.mobile.adb

import android.content.Context
import android.util.AtomicFile
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date

data class AdbIdentity(
    val key: PrivateKey,
    val certificate: X509Certificate
)

object AdbIdentityStore {
    private const val ALIAS = "adb-mobile"

    @Synchronized
    fun load(context: Context): AdbIdentity {
        val file = AtomicFile(File(context.noBackupFilesDir, "adb-identity.p12"))
        val password = CharArray(0)
        val store = KeyStore.getInstance("PKCS12")

        if (file.baseFile.exists()) {
            file.openRead().use { input -> store.load(input, password) }
            val privateKey = store.getKey(ALIAS, password) as PrivateKey
            val certificate = store.getCertificate(ALIAS) as X509Certificate
            return AdbIdentity(privateKey, certificate)
        }

        store.load(null, password)
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048, SecureRandom())
        val pair = generator.generateKeyPair()

        val now = System.currentTimeMillis()
        val subject = X500Name("CN=ADB AppControl Mobile")
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger(128, SecureRandom()).setBit(127),
            Date(now - 86_400_000L),
            Date(now + 3650L * 24L * 60L * 60L * 1000L),
            subject,
            pair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(pair.private)
        val certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))
        certificate.verify(pair.public)

        store.setKeyEntry(ALIAS, pair.private, password, arrayOf(certificate))
        val output = file.startWrite()
        try {
            store.store(output, password)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
        return AdbIdentity(pair.private, certificate)
    }
}

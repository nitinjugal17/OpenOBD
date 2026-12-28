package com.example.openobd.data.androidauto

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLEngineResult
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Pure-JDK RSA-2048 self-signed X.509 certificate generator (RFC 5280 ASN.1 DER) +
 * optional user-imported PKCS#12 (`.p12`/`.pfx`) loader + `SSLEngine` framing wrapper.
 *
 * Security note: OpenOBD AI intentionally does NOT bundle any third-party OEM private keys.
 * Consumer Google Android Auto (`Gearhead`) enforces certificate pinning against Google's
 * GAL root certificate; self-signed certificates work cleanly for DHU/developer builds,
 * custom clients, and the built-in loopback test. Users may import their own authorized
 * `.p12`/`.pfx` head-unit certificate in Settings.
 */
data class AaTlsMaterial(
    val sslContext: SSLContext,
    val summary: String,
    val isCustom: Boolean,
)

object AndroidAutoTlsContext {

    fun createSelfSignedMaterial(commonName: String = "OpenOBD-Crankshaft-HU"): AaTlsMaterial {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()
        val cert = buildSelfSignedX509(pair.public.encoded, pair.private, commonName)

        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("openobd-aa", pair.private, charArrayOf(), arrayOf(cert))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, charArrayOf())
        }
        val sslContext = SSLContext.getInstance("TLSv1.2").apply {
            init(kmf.keyManagers, arrayOf<TrustManager>(peerAcceptingTrustManager()), SecureRandom())
        }
        val fp = cert.serialNumber.toString(16).take(8).uppercase(Locale.US)
        return AaTlsMaterial(
            sslContext = sslContext,
            summary = "Self-signed RSA-2048 · SN $fp (DHU / Loopback / Custom AA)",
            isCustom = false,
        )
    }

    fun loadCustomPkcs12(p12File: File, password: String): AaTlsMaterial {
        val ks = KeyStore.getInstance("PKCS12")
        val pwd = password.toCharArray()
        FileInputStream(p12File).use { ks.load(it, pwd) }
        val alias = ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
            ?: throw IllegalArgumentException("No private key entry found in PKCS#12 file")
        val cert = ks.getCertificate(alias) as? X509Certificate
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, pwd)
        }
        val sslContext = SSLContext.getInstance("TLSv1.2").apply {
            init(kmf.keyManagers, arrayOf<TrustManager>(peerAcceptingTrustManager()), SecureRandom())
        }
        val subj = cert?.subjectX500Principal?.name ?: alias
        return AaTlsMaterial(
            sslContext = sslContext,
            summary = "Custom PKCS#12: $subj",
            isCustom = true,
        )
    }

    private fun peerAcceptingTrustManager(): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    /** Builds a valid RFC 5280 v3 self-signed X.509 certificate without external crypto libs. */
    private fun buildSelfSignedX509(
        spkiEncoded: ByteArray,
        privateKey: PrivateKey,
        commonName: String,
    ): X509Certificate {
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 60L * 60L * 1000L)
        val notAfter = Date(now + 10L * 365L * 24L * 60L * 60L * 1000L)
        val serial = BigInteger(63, SecureRandom()).abs().max(BigInteger.ONE)

        val sha256RsaOid = derObjectId(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B))
        val algId = derSequence(sha256RsaOid, byteArrayOf(0x05, 0x00)) // NULL params
        val cnOid = derObjectId(byteArrayOf(0x55, 0x04, 0x03))
        val name = derSequence(derSet(derSequence(cnOid, derUtf8String(commonName))))
        val validity = derSequence(derUtcTime(notBefore), derUtcTime(notAfter))
        val version = derExplicit(0, derInteger(BigInteger.valueOf(2)))
        val serialDer = derInteger(serial)

        // BasicConstraints extension: cA=FALSE (sufficient for TLS leaf), critical=FALSE
        val bcOid = derObjectId(byteArrayOf(0x55, 0x1D, 0x13))
        val bcExt = derSequence(bcOid, derOctetString(derSequence()))
        val extensions = derExplicit(3, derSequence(bcExt))

        val tbs = derSequence(
            version,
            serialDer,
            algId,
            name,
            validity,
            name,
            spkiEncoded,
            extensions,
        )

        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(privateKey)
            update(tbs)
        }.sign()

        val certDer = derSequence(tbs, algId, derBitString(sig))
        val factory = CertificateFactory.getInstance("X.509")
        return factory.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + 6)
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len < 256 -> {
                out.write(0x81)
                out.write(len)
            }
            len < 65_536 -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        for (p in parts) out.write(p)
        return out.toByteArray()
    }

    private fun derSequence(vararg parts: ByteArray) = derTlv(0x30, concat(*parts))
    private fun derSet(vararg parts: ByteArray) = derTlv(0x31, concat(*parts))
    private fun derExplicit(tagNum: Int, content: ByteArray) = derTlv(0xA0 + tagNum, content)
    private fun derObjectId(encoded: ByteArray) = derTlv(0x06, encoded)
    private fun derUtf8String(text: String) = derTlv(0x0C, text.toByteArray(Charsets.UTF_8))
    private fun derOctetString(content: ByteArray) = derTlv(0x04, content)
    private fun derInteger(value: BigInteger) = derTlv(0x02, value.toByteArray())
    private fun derBitString(content: ByteArray) = derTlv(0x03, byteArrayOf(0x00) + content)

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTlv(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }
}

/**
 * Thread-safe `SSLEngine` wrapper driving TLSv1.2+ handshake bytes inside
 * AAP `MESSAGE_ENCAPSULATED_SSL` frames and encrypting/decrypting post-handshake frames.
 */
class AapSslEngineWrapper(
    private val engine: SSLEngine,
    private val useClientMode: Boolean,
) {
    private val lock = Any()
    private val emptyApp = ByteBuffer.allocate(0)
    private var appBufSize = engine.session.applicationBufferSize.coerceAtLeast(16_384)
    private var netBufSize = engine.session.packetBufferSize.coerceAtLeast(16_384)
    private var pendingNetIn = ByteArray(0)

    @Volatile var isHandshakeComplete: Boolean = false
        private set

    @Volatile var lastDiag: String = "init"
        private set

    init {
        engine.useClientMode = useClientMode
        val tls12 = engine.supportedProtocols.filter { it == "TLSv1.2" }
        engine.enabledProtocols = if (tls12.isNotEmpty()) {
            tls12.toTypedArray()
        } else {
            engine.supportedProtocols.filter { it == "TLSv1.3" }.toTypedArray().ifEmpty { engine.enabledProtocols }
        }
    }

    /** Initiates handshake and returns outbound TLS bytes to transmit. */
    fun startHandshake(): List<ByteArray> = synchronized(lock) {
        engine.beginHandshake()
        advanceHandshake(ByteArray(0)).first
    }

    /**
     * Feeds inbound TLS handshake bytes and returns `(outboundChunks, handshakeFinishedNow)`.
     */
    fun advanceHandshake(inboundBytes: ByteArray): Pair<List<ByteArray>, Boolean> = synchronized(lock) {
        val outbound = mutableListOf<ByteArray>()
        if (inboundBytes.isNotEmpty()) {
            pendingNetIn = pendingNetIn + inboundBytes
            if (!isHandshakeComplete && engine.handshakeStatus == SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING) {
                engine.beginHandshake()
            }
        }
        var netIn = ByteBuffer.wrap(pendingNetIn)
        var guard = 0
        while (guard++ < 64) {
            when (engine.handshakeStatus) {
                SSLEngineResult.HandshakeStatus.NEED_TASK -> {
                    var task = engine.delegatedTask
                    while (task != null) {
                        task.run()
                        task = engine.delegatedTask
                    }
                }
                SSLEngineResult.HandshakeStatus.NEED_WRAP -> {
                    val out = ByteBuffer.allocate(netBufSize)
                    val res = engine.wrap(emptyApp, out)
                    when (res.status) {
                        SSLEngineResult.Status.BUFFER_OVERFLOW -> {
                            netBufSize = (engine.session.packetBufferSize).coerceAtLeast(netBufSize * 2)
                            lastDiag = "wrap overflow $netBufSize"
                        }
                        SSLEngineResult.Status.OK -> {
                            out.flip()
                            if (out.hasRemaining()) {
                                val chunk = ByteArray(out.remaining())
                                out.get(chunk)
                                outbound.add(chunk)
                            }
                            lastDiag = "wrap OK hs=${res.handshakeStatus} bytes=${out.limit()}"
                            if (res.handshakeStatus == SSLEngineResult.HandshakeStatus.FINISHED) {
                                isHandshakeComplete = true
                                break
                            }
                        }
                        else -> {
                            lastDiag = "wrap ${res.status} hs=${res.handshakeStatus}"
                            break
                        }
                    }
                }
                SSLEngineResult.HandshakeStatus.NEED_UNWRAP -> {
                    if (!netIn.hasRemaining()) {
                        lastDiag = "need_unwrap wait"
                        break
                    }
                    val appOut = ByteBuffer.allocate(appBufSize)
                    val res = engine.unwrap(netIn, appOut)
                    when (res.status) {
                        SSLEngineResult.Status.BUFFER_UNDERFLOW -> {
                            lastDiag = "unwrap underflow rem=${netIn.remaining()}"
                            break
                        }
                        SSLEngineResult.Status.BUFFER_OVERFLOW -> {
                            appBufSize = (engine.session.applicationBufferSize).coerceAtLeast(appBufSize * 2)
                            lastDiag = "unwrap overflow $appBufSize"
                        }
                        SSLEngineResult.Status.OK -> {
                            lastDiag = "unwrap OK hs=${res.handshakeStatus} consumed=${res.bytesConsumed()}"
                            if (res.handshakeStatus == SSLEngineResult.HandshakeStatus.FINISHED) {
                                isHandshakeComplete = true
                                break
                            }
                        }
                        else -> {
                            lastDiag = "unwrap ${res.status} hs=${res.handshakeStatus}"
                            break
                        }
                    }
                }
                SSLEngineResult.HandshakeStatus.FINISHED -> {
                    isHandshakeComplete = true
                    break
                }
                SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING -> {
                    break
                }
                else -> break
            }
        }
        pendingNetIn = if (netIn.hasRemaining()) {
            val rem = ByteArray(netIn.remaining())
            netIn.get(rem)
            rem
        } else {
            ByteArray(0)
        }
        outbound to isHandshakeComplete
    }

    fun encrypt(plaintext: ByteArray): ByteArray = synchronized(lock) {
        if (!isHandshakeComplete) return plaintext
        val src = ByteBuffer.wrap(plaintext)
        val outStream = ByteArrayOutputStream(plaintext.size + 64)
        var guard = 0
        while (src.hasRemaining() && guard++ < 128) {
            val dst = ByteBuffer.allocate(netBufSize.coerceAtLeast(plaintext.size + 256))
            val res = engine.wrap(src, dst)
            when (res.status) {
                SSLEngineResult.Status.OK -> {
                    dst.flip()
                    if (dst.hasRemaining()) {
                        val b = ByteArray(dst.remaining())
                        dst.get(b)
                        outStream.write(b)
                    }
                }
                SSLEngineResult.Status.BUFFER_OVERFLOW -> {
                    netBufSize = (engine.session.packetBufferSize).coerceAtLeast(netBufSize * 2)
                }
                else -> break
            }
        }
        outStream.toByteArray()
    }

    fun decrypt(ciphertext: ByteArray): ByteArray = synchronized(lock) {
        if (!isHandshakeComplete) return ciphertext
        val combined = if (pendingNetIn.isEmpty()) ciphertext else pendingNetIn + ciphertext
        val src = ByteBuffer.wrap(combined)
        val outStream = ByteArrayOutputStream(ciphertext.size + 64)
        var guard = 0
        while (src.hasRemaining() && guard++ < 128) {
            val dst = ByteBuffer.allocate(appBufSize.coerceAtLeast(ciphertext.size + 256))
            val res = engine.unwrap(src, dst)
            when (res.status) {
                SSLEngineResult.Status.OK -> {
                    dst.flip()
                    if (dst.hasRemaining()) {
                        val b = ByteArray(dst.remaining())
                        dst.get(b)
                        outStream.write(b)
                    }
                }
                SSLEngineResult.Status.BUFFER_OVERFLOW -> {
                    appBufSize = (engine.session.applicationBufferSize).coerceAtLeast(appBufSize * 2)
                }
                SSLEngineResult.Status.BUFFER_UNDERFLOW -> break
                else -> break
            }
        }
        pendingNetIn = if (src.hasRemaining()) {
            val rem = ByteArray(src.remaining())
            src.get(rem)
            rem
        } else {
            ByteArray(0)
        }
        outStream.toByteArray()
    }

    fun close() = synchronized(lock) {
        runCatching { engine.closeOutbound() }
        runCatching { engine.closeInbound() }
        isHandshakeComplete = false
        pendingNetIn = ByteArray(0)
    }
}

package app.p0lymatic.tvdeck.adb

import android.util.Base64
import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

class AdbCrypto(private val filesDir: File) {
    private val privFile = File(filesDir, "adb_private.pk8")
    private val pubFile = File(filesDir, "adb_public.der")
    private val keyPair: KeyPair by lazy { loadOrGenerate() }

    private fun loadOrGenerate(): KeyPair {
        if (privFile.exists() && pubFile.exists()) {
            try {
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                return KeyPair(pub, priv)
            } catch (_: Exception) {
            }
        }
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048)
        val kp = gen.generateKeyPair()
        privFile.writeBytes(kp.private.encoded)
        pubFile.writeBytes(kp.public.encoded)
        return kp
    }

    fun signToken(token: ByteArray): ByteArray {
        val digestInfo = ByteArray(SHA1_PREFIX.size + token.size)
        System.arraycopy(SHA1_PREFIX, 0, digestInfo, 0, SHA1_PREFIX.size)
        System.arraycopy(token, 0, digestInfo, SHA1_PREFIX.size, token.size)

        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, keyPair.private as PrivateKey)
        return cipher.doFinal(digestInfo)
    }

    fun getAdbPublicKeyPayload(): ByteArray {
        val pub = keyPair.public as RSAPublicKey
        val n = pub.modulus
        val words = 64 // 2048 bits / 32 bits

        val r32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = r32.subtract(n.modInverse(r32)).toLong()
        val rr = BigInteger.ONE.shiftLeft(words * 32 * 2).mod(n)

        val buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(words)
        buf.putInt(n0inv.toInt())

        val mask = BigInteger.valueOf(0xFFFFFFFFL)
        for (i in 0 until words) {
            buf.putInt(n.shiftRight(i * 32).and(mask).toInt())
        }
        for (i in 0 until words) {
            buf.putInt(rr.shiftRight(i * 32).and(mask).toInt())
        }
        buf.putInt(pub.publicExponent.toInt())

        val b64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP)
        return "$b64 tvdeck@mibox\u0000".toByteArray(Charsets.UTF_8)
    }

    companion object {
        private val SHA1_PREFIX = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
        )
    }
}

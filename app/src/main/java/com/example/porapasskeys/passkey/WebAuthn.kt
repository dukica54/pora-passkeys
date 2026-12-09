package com.example.porapasskeys.passkey

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/** Pomožne funkcije za format WebAuthn (Base64URL, SHA-256, branje authenticatorData). */
object WebAuthn {

    /** COSE oznaka algoritma ES256 (ECDSA + krivulja P-256 + SHA-256). */
    const val ES256 = -7

    private const val B64_FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    private val random = SecureRandom()

    fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, B64_FLAGS)
    fun decode(text: String): ByteArray = Base64.decode(text, B64_FLAGS)

    fun randomBase64Url(size: Int): String = encode(ByteArray(size).also { random.nextBytes(it) })

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun readUInt32(bytes: ByteArray, offset: Int): Long =
        (0 until 4).fold(0L) { acc, i -> (acc shl 8) or (bytes[offset + i].toLong() and 0xFF) }

    /** attestationObject je CBOR mapa {fmt, attStmt, authData} – vrnemo authData. */
    fun authDataFromAttestation(attestationObject: ByteArray): ByteArray {
        val map = CborReader(attestationObject).read() as? Map<*, *>
            ?: throw ServerException("attestationObject ni veljaven CBOR.")
        return map["authData"] as? ByteArray ?: throw ServerException("attestationObject nima authData.")
    }

    /**
     * Iz authenticatorData prebere javni ključ (COSE format) in ga pretvori v SPKI (X.509),
     * ki ga razume Java KeyFactory.
     *
     * authData = rpIdHash(32) | flags(1) | signCount(4) | aaguid(16) | credIdLen(2) | credId | COSE ključ
     */
    fun publicKeyFromAuthData(authData: ByteArray): ByteArray {
        if (authData[32].toInt() and 0x40 == 0) throw ServerException("authenticatorData nima javnega ključa.")
        var pos = 37 + 16
        val credIdLen = ((authData[pos].toInt() and 0xFF) shl 8) or (authData[pos + 1].toInt() and 0xFF)
        pos += 2 + credIdLen

        val cose = CborReader(authData, pos).read() as? Map<*, *>
            ?: throw ServerException("Javni ključ ni veljaven COSE.")
        if (cose[3L] != ES256.toLong()) throw ServerException("Podprt je samo algoritem ES256.")
        val x = cose[-2L] as ByteArray
        val y = cose[-3L] as ByteArray
        return SPKI_P256_PREFIX + byteArrayOf(0x04) + x + y
    }

    /** Fiksna glava SPKI zapisa za EC ključ na krivulji P-256 (sledi 0x04 | X | Y). */
    private val SPKI_P256_PREFIX = "3059301306072a8648ce3d020106082a8648ce3d030107034200"
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

/**
 * Zelo majhen bralnik formata CBOR (RFC 8949) – samo toliko, kolikor ga rabi WebAuthn
 * (števila, bajti, nizi, seznami, mape). Uporabi se le, če naprava ne pošlje javnega ključa v JSON.
 */
class CborReader(private val data: ByteArray, private var pos: Int = 0) {

    fun read(): Any? {
        val initial = data[pos++].toInt() and 0xFF
        val major = initial shr 5
        val info = initial and 0x1F
        if (major == 7) {
            return when (info) {
                20 -> false
                21 -> true
                22 -> null
                else -> throw IllegalArgumentException("CBOR vrednost $info ni podprta")
            }
        }
        val len = readLength(info)
        return when (major) {
            0 -> len
            1 -> -1 - len
            2 -> data.copyOfRange(pos, pos + len.toInt()).also { pos += len.toInt() }
            3 -> String(data, pos, len.toInt(), Charsets.UTF_8).also { pos += len.toInt() }
            4 -> List(len.toInt()) { read() }
            5 -> (0 until len).associate { read() to read() }
            else -> throw IllegalArgumentException("CBOR tip $major ni podprt")
        }
    }

    private fun readLength(info: Int): Long = when {
        info < 24 -> info.toLong()
        info == 24 -> readUInt(1)
        info == 25 -> readUInt(2)
        info == 26 -> readUInt(4)
        info == 27 -> readUInt(8)
        else -> throw IllegalArgumentException("CBOR nedoločena dolžina ni podprta")
    }

    private fun readUInt(n: Int): Long {
        var value = 0L
        repeat(n) { value = (value shl 8) or (data[pos++].toLong() and 0xFF) }
        return value
    }
}

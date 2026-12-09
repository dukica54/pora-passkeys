package com.example.porapasskeys.passkey

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** Napaka, ko "strežnik" zavrne odgovor naprave. */
class ServerException(message: String) : Exception(message)

/** Rezultat uspešnega preverjanja na strežniku. */
data class VerifiedUser(
    val username: String,
    val credentialId: String,
    /** Izvor zahteve – pri Android aplikacijah "android:apk-key-hash:<hash podpisa aplikacije>". */
    val origin: String,
)

/**
 * MOCK strežnik (WebAuthn "Relying Party"), ki teče kar v aplikaciji.
 *
 * V pravem sistemu ta logika teče na strežniku (backend), aplikacija pa samo posreduje JSON.
 * Tukaj je v aplikaciji, da demo ne potrebuje lastnega strežnika – koraki preverjanja pa so isti:
 *
 *  REGISTRACIJA: startRegistration() -> JSON zahteva -> Credential Manager ustvari passkey
 *                -> finishRegistration(): preveri challenge, domeno (rpId), prstni odtis/PIN, shrani JAVNI ključ
 *
 *  PRIJAVA:      startLogin() -> JSON zahteva -> Credential Manager podpiše challenge z ZASEBNIM ključem
 *                -> finishLogin(): preveri challenge, domeno, podpis z javnim ključem
 *
 * Shramba: SharedPreferences (uporabniško ime, ID passkeyja, javni ključ, števec podpisov).
 * Zasebni ključ strežnik NIKOLI ne vidi – ostane v Google Password Managerju.
 */
class FakeServer(context: Context) {

    companion object {
        /**
         * Domena, na katero so vezani passkeyji. Na njej MORA biti datoteka
         * https://RP_ID/.well-known/assetlinks.json s paketom in SHA-256 podpisom te aplikacije.
         * Če imaš drugo GitHub uporabniško ime, spremeni to vrednost!
         */
        const val RP_ID = "dukica54.github.io"
        const val RP_NAME = "PORA Passkeys Demo"

        private const val PREFS = "fake_server"
        private const val KEY_CREDENTIALS = "credentials"
    }

    private data class StoredCredential(
        val credentialId: String,
        val username: String,
        val userId: String,
        val publicKey: String,   // Base64URL, format SPKI (X.509)
        val signCount: Long,
    )

    private data class PendingRegistration(val challenge: String, val username: String, val userId: String)

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Challenge velja samo ZA ENO operacijo – po uporabi ga pobrišemo (zaščita pred replay napadom).
    private var pendingRegistration: PendingRegistration? = null
    private var pendingLoginChallenge: String? = null

    // =====================================================================
    //  REGISTRACIJA
    // =====================================================================

    /** Vrne JSON "PublicKeyCredentialCreationOptions" (standard WebAuthn). */
    fun startRegistration(username: String): String {
        val challenge = WebAuthn.randomBase64Url(32)
        val userId = credentials().firstOrNull { it.username == username }?.userId
            ?: WebAuthn.randomBase64Url(16)
        pendingRegistration = PendingRegistration(challenge, username, userId)

        // Passkeyji, ki jih ta uporabnik že ima -> naprava ne sme ustvariti še enega
        val exclude = JSONArray()
        credentials().filter { it.username == username }.forEach {
            exclude.put(JSONObject().put("type", "public-key").put("id", it.credentialId))
        }

        return JSONObject()
            .put("challenge", challenge)
            .put("rp", JSONObject().put("id", RP_ID).put("name", RP_NAME))
            .put("user", JSONObject().put("id", userId).put("name", username).put("displayName", username))
            .put("pubKeyCredParams", JSONArray().put(JSONObject().put("type", "public-key").put("alg", WebAuthn.ES256)))
            .put("timeout", 60_000)
            .put("attestation", "none")
            .put("excludeCredentials", exclude)
            .put(
                "authenticatorSelection", JSONObject()
                    .put("authenticatorAttachment", "platform")
                    .put("residentKey", "required")
                    .put("requireResidentKey", true)
                    .put("userVerification", "required")
            )
            .toString()
    }

    /** Preveri odgovor naprave in shrani javni ključ. */
    fun finishRegistration(responseJson: String): VerifiedUser {
        val pending = pendingRegistration
            ?: throw ServerException("Ni aktivne registracije – challenge je že porabljen.")
        pendingRegistration = null

        val json = JSONObject(responseJson)
        val response = json.getJSONObject("response")

        // 1) clientDataJSON: pravi tip operacije + NAŠ challenge
        val clientData = checkClientData(
            WebAuthn.decode(response.getString("clientDataJSON")), "webauthn.create", pending.challenge
        )

        // 2) authenticatorData: prava domena + uporabnik prisoten + preverjen (prstni odtis / PIN)
        val authData = if (response.has("authenticatorData")) {
            WebAuthn.decode(response.getString("authenticatorData"))
        } else {
            WebAuthn.authDataFromAttestation(WebAuthn.decode(response.getString("attestationObject")))
        }
        val signCount = checkAuthData(authData)

        // 3) Javni ključ (Google Password Manager ga pošlje kar v JSON, sicer ga preberemo iz authData)
        val publicKey = if (response.has("publicKey")) {
            WebAuthn.decode(response.getString("publicKey"))
        } else {
            WebAuthn.publicKeyFromAuthData(authData)
        }
        runCatching { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKey)) }
            .getOrElse { throw ServerException("Javni ključ ni veljaven EC (P-256) ključ.") }

        // 4) Shrani
        val credentialId = json.getString("id")
        saveCredentials(
            credentials().filterNot { it.credentialId == credentialId } + StoredCredential(
                credentialId = credentialId,
                username = pending.username,
                userId = pending.userId,
                publicKey = WebAuthn.encode(publicKey),
                signCount = signCount,
            )
        )
        return VerifiedUser(pending.username, credentialId, clientData.optString("origin"))
    }

    // =====================================================================
    //  PRIJAVA
    // =====================================================================

    /** Vrne JSON "PublicKeyCredentialRequestOptions" (standard WebAuthn). */
    fun startLogin(): String {
        val challenge = WebAuthn.randomBase64Url(32)
        pendingLoginChallenge = challenge
        return JSONObject()
            .put("challenge", challenge)
            .put("rpId", RP_ID)
            .put("allowCredentials", JSONArray()) // prazno = uporabnik izbere račun sam ("discoverable")
            .put("timeout", 60_000)
            .put("userVerification", "required")
            .toString()
    }

    /** Preveri podpis naprave. Če je vse v redu, vrne prijavljenega uporabnika. */
    fun finishLogin(responseJson: String): VerifiedUser {
        val challenge = pendingLoginChallenge
            ?: throw ServerException(
                "Ni aktivne prijave – challenge je že porabljen. " +
                        "Ponovna uporaba starega odgovora (replay napad) je zavrnjena."
            )
        pendingLoginChallenge = null

        val json = JSONObject(responseJson)
        val credentialId = json.getString("id")
        val stored = credentials().firstOrNull { it.credentialId == credentialId }
            ?: throw ServerException(
                "Strežnik ne pozna tega passkeyja (morda je bil strežnik ponastavljen). Registriraj se znova."
            )

        val response = json.getJSONObject("response")
        val clientDataBytes = WebAuthn.decode(response.getString("clientDataJSON"))
        val clientData = checkClientData(clientDataBytes, "webauthn.get", challenge)
        val authData = WebAuthn.decode(response.getString("authenticatorData"))
        val signCount = checkAuthData(authData)

        // Podpis = ECDSA(zasebni ključ, authenticatorData || SHA-256(clientDataJSON))
        val valid = runCatching {
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(WebAuthn.decode(stored.publicKey)))
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(authData)
                update(WebAuthn.sha256(clientDataBytes))
                verify(WebAuthn.decode(response.getString("signature")))
            }
        }.getOrDefault(false)
        if (!valid) throw ServerException("Podpis ni veljaven – odgovor ni bil podpisan s pravim ključem.")

        // Števec podpisov (sinhronizirani passkeyji pogosto vedno pošljejo 0 – takrat ga ne preverjamo)
        if ((signCount != 0L || stored.signCount != 0L) && signCount <= stored.signCount) {
            throw ServerException("Števec podpisov se ni povečal – možno kloniran ključ.")
        }
        saveCredentials(credentials().map { if (it.credentialId == credentialId) it.copy(signCount = signCount) else it })

        return VerifiedUser(stored.username, credentialId, clientData.optString("origin"))
    }

    // =====================================================================
    //  Pomožno
    // =====================================================================

    /** Seznam uporabnikov, ki imajo na strežniku vsaj en passkey. */
    fun registeredUsers(): List<String> = credentials().map { it.username }.distinct()

    /** Pobriše vse podatke strežnika (passkeyji v Google Password Managerju ostanejo!). */
    fun reset() {
        prefs.edit { remove(KEY_CREDENTIALS) }
        pendingRegistration = null
        pendingLoginChallenge = null
    }

    private fun checkClientData(bytes: ByteArray, expectedType: String, expectedChallenge: String): JSONObject {
        val clientData = JSONObject(String(bytes, Charsets.UTF_8))
        if (clientData.optString("type") != expectedType) {
            throw ServerException("Napačen tip operacije: ${clientData.optString("type")} (pričakovano $expectedType).")
        }
        if (clientData.optString("challenge") != expectedChallenge) {
            throw ServerException("Challenge ne ustreza – odgovor ni za to zahtevo.")
        }
        return clientData
    }

    /** Preveri authenticatorData in vrne števec podpisov. */
    private fun checkAuthData(authData: ByteArray): Long {
        if (authData.size < 37) throw ServerException("authenticatorData je prekratek.")
        if (!authData.copyOfRange(0, 32).contentEquals(WebAuthn.sha256(RP_ID.toByteArray()))) {
            throw ServerException("Passkey ne pripada domeni $RP_ID.")
        }
        val flags = authData[32].toInt()
        if (flags and 0x01 == 0) throw ServerException("Uporabnik ni bil prisoten (UP zastavica).")
        if (flags and 0x04 == 0) throw ServerException("Uporabnik ni bil preverjen s prstnim odtisom/PIN-om (UV zastavica).")
        return WebAuthn.readUInt32(authData, 33)
    }

    private fun credentials(): List<StoredCredential> {
        val array = JSONArray(prefs.getString(KEY_CREDENTIALS, "[]"))
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            StoredCredential(
                credentialId = o.getString("credentialId"),
                username = o.getString("username"),
                userId = o.getString("userId"),
                publicKey = o.getString("publicKey"),
                signCount = o.getLong("signCount"),
            )
        }
    }

    private fun saveCredentials(list: List<StoredCredential>) {
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject()
                    .put("credentialId", it.credentialId)
                    .put("username", it.username)
                    .put("userId", it.userId)
                    .put("publicKey", it.publicKey)
                    .put("signCount", it.signCount)
            )
        }
        prefs.edit { putString(KEY_CREDENTIALS, array.toString()) }
    }
}

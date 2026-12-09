package com.example.porapasskeys.passkey

import android.app.Activity
import android.os.Build
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential

/**
 * Tanek ovoj okoli Jetpack Credential Managerja.
 *
 * Credential Manager odpre SISTEMSKO okno (bottom sheet), uporabnik potrdi s prstnim odtisom / PIN-om,
 * ponudnik (Google Password Manager) pa ustvari oz. uporabi passkey. Oba klica sta `suspend`
 * (kličemo ju iz korutine) in ob napaki vržeta izjemo (glej PasskeyErrors.kt).
 */
class PasskeyManager(private val activity: Activity) {

    private val credentialManager = CredentialManager.create(activity)

    /** Passkeyji na Androidu delujejo od Android 9 (API 28) naprej. */
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    /**
     * REGISTRACIJA: iz JSON zahteve strežnika ustvari nov passkey.
     * @return registrationResponseJson – odgovor, ki ga pošljemo strežniku
     * @throws androidx.credentials.exceptions.CreateCredentialException
     */
    suspend fun createPasskey(requestJson: String): String {
        val request = CreatePublicKeyCredentialRequest(requestJson)
        val result = credentialManager.createCredential(activity, request)
        return (result as CreatePublicKeyCredentialResponse).registrationResponseJson
    }

    /**
     * PRIJAVA: uporabnik izbere passkey, naprava podpiše challenge strežnika.
     * @return authenticationResponseJson – odgovor, ki ga pošljemo strežniku
     * @throws androidx.credentials.exceptions.GetCredentialException
     */
    suspend fun signInWithPasskey(requestJson: String): String {
        val request = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(requestJson)))
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential !is PublicKeyCredential) {
            throw IllegalStateException("Nepričakovan tip poverilnice: ${credential.type}")
        }
        return credential.authenticationResponseJson
    }
}

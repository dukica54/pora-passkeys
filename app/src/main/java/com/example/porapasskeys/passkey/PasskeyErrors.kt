package com.example.porapasskeys.passkey

import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialInterruptedException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.credentials.exceptions.CreateCredentialProviderConfigurationException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException

/**
 * Pretvori izjemo Credential Managerja (ali našega strežnika) v razumljivo sporočilo.
 * To je "demonstracija izjem": vsaka veja je situacija, ki se v praksi res zgodi.
 */
fun Throwable.toUserMessage(): String = when (this) {
    // ---------- REGISTRACIJA (createCredential) ----------
    is CreateCredentialCancellationException ->
        "Preklicano: uporabnik je zaprl okno za ustvarjanje passkeyja."
    is CreatePublicKeyCredentialDomException -> when (domError) {
        is InvalidStateError -> "Ta uporabnik na tej napravi že ima passkey (excludeCredentials)."
        is SecurityError -> "Varnostna napaka: domena ${FakeServer.RP_ID} ne zaupa tej aplikaciji " +
                "(preveri assetlinks.json in SHA-256 podpisa)."
        is NotAllowedError -> "Operacija ni dovoljena (preklic, časovna omejitev ali zavrnjeno preverjanje)."
        else -> "WebAuthn napaka (${domError.type}): $errorMessage"
    }
    is CreateCredentialInterruptedException -> "Operacija je bila prekinjena – poskusi znova."
    is CreateCredentialNoCreateOptionException ->
        "Ni ponudnika, ki bi shranil passkey (prijavi se v Google račun in nastavi zaklep zaslona)."
    is CreateCredentialProviderConfigurationException ->
        "Ponudnik ni nastavljen (manjka knjižnica credentials-play-services-auth ali Google Play Services)."
    is CreateCredentialUnsupportedException -> "Ta naprava ne podpira Credential Managerja."
    is CreateCredentialException -> "Napaka pri ustvarjanju ($type): $errorMessage"

    // ---------- PRIJAVA (getCredential) ----------
    is GetCredentialCancellationException -> "Preklicano: uporabnik je zaprl okno za prijavo."
    is NoCredentialException -> "Na napravi ni passkeyja za ${FakeServer.RP_ID}. Najprej se registriraj."
    is GetPublicKeyCredentialDomException -> when (domError) {
        is SecurityError -> "Varnostna napaka: domena ${FakeServer.RP_ID} ne zaupa tej aplikaciji."
        is NotAllowedError -> "Operacija ni dovoljena (preklic ali zavrnjeno preverjanje)."
        else -> "WebAuthn napaka (${domError.type}): $errorMessage"
    }
    is GetCredentialInterruptedException -> "Operacija je bila prekinjena – poskusi znova."
    is GetCredentialProviderConfigurationException ->
        "Ponudnik ni nastavljen (manjka credentials-play-services-auth ali Google Play Services)."
    is GetCredentialUnsupportedException -> "Ta naprava ne podpira Credential Managerja."
    is GetCredentialException -> "Napaka pri prijavi ($type): $errorMessage"

    // ---------- STREŽNIK ----------
    is ServerException -> "Strežnik je zavrnil: $message"

    else -> "Nepričakovana napaka: ${javaClass.simpleName}: $message"
}

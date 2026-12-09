# PORA – Credential Manager + Passkeys (prijava brez gesla na Androidu)

Demo aplikacija za predmet **Platformno odvisen razvoj aplikacij (PORA) 2026/27**.
Prikazuje registracijo in prijavo s **passkeyjem** prek Jetpack knjižnice **Credential Manager** (`androidx.credentials`).

| | |
|---|---|
| Tehnologija | [Credential Manager](https://developer.android.com/identity/sign-in/credential-manager) + [Passkeys](https://developer.android.com/identity/passkeys) (standard FIDO2 / WebAuthn) |
| Knjižnica | `androidx.credentials:credentials:1.6.0` + `androidx.credentials:credentials-play-services-auth:1.6.0` |
| Platforma | Android 9+ (API 28), Google Play Services, Google Password Manager |
| Uporaba v projektu | [GuitarShop (naloga z vaj)](https://github.com/dukica54/guitarshop-passkeys) – prijavni zaslon s passkeyjem |

![Demo aplikacija](docs/screenshots/01_zacetni_zaslon.png)

---

## 1. Kaj je to?

**Passkey** je zamenjava za geslo. Namesto skrivnosti, ki jo pozna uporabnik (in jo lahko ukradejo), naprava ustvari **par kriptografskih ključev**:

- **zasebni ključ** ostane v napravi (oz. v Google Password Managerju, šifrirano in sinhronizirano med napravami uporabnika),
- **javni ključ** dobi strežnik.

Ob prijavi strežnik pošlje naključni **challenge**, naprava ga – ko uporabnik potrdi s **prstnim odtisom, obrazom ali PIN-om** – podpiše z zasebnim ključem, strežnik pa podpis preveri z javnim ključem. Gesla ni, zato ga ni mogoče ukrasti, uganiti ali izvabiti s phishingom.

**Credential Manager** je Androidov (Jetpack) API, ki združuje vse načine prijave – gesla, passkeyje in "Sign in with Google" – v **en klic** in **eno sistemsko okno**.

```
 ┌───────────────┐  1. zahteva (challenge)   ┌──────────────────┐
 │   STREŽNIK    │ ────────────────────────▶ │    APLIKACIJA    │
 │ (Relying      │                           │ CredentialManager│──▶ sistemsko okno
 │  Party)       │ ◀──────────────────────── │ .getCredential() │    + prstni odtis
 │ preveri podpis│  3. podpisan odgovor      └──────────────────┘
 │ z JAVNIM klj. │                              2. Google Password Manager
 └───────────────┘                                 podpiše z ZASEBNIM ključem
```

## 2. Utemeljitev izbire – zakaj je to *platformno odvisno*

- API je del **Android platforme** (Jetpack + Google Play Services). Na iOS isti standard WebAuthn uporabljaš s povsem drugim API-jem (`AuthenticationServices`, `ASAuthorizationController`), na spletu pa z `navigator.credentials`.
- Uporablja **sistemsko uporabniško okno** (bottom sheet), **zaklep zaslona** in **biometrijo** naprave ter **strojno varno shrambo** ključev (TEE/StrongBox).
- Aplikacijo z domeno poveže Androidov mehanizem **Digital Asset Links** (`assetlinks.json` + podpis APK-ja).
- Tema pri predmetu **ni bila obravnavana** (obravnavali smo SharedPreferences, DataStore, senzorje, ...), je pa zelo aktualna – Google, Apple in Microsoft od leta 2023 aktivno uvajajo passkeyje kot privzeti način prijave.

## 3. Prednosti in slabosti

| ✅ Prednosti | ❌ Slabosti |
|---|---|
| Ni gesel → ni kraje gesel, ponovne uporabe, ugibanja | Potrebuješ **domeno** z `assetlinks.json` in **strežnik**, ki preverja podpise |
| **Odporno na phishing** – passkey je vezan na domeno (`rpId`) | Deluje le na **Android 9+** z **Google Play Services** (ni na napravah brez GMS, npr. Huawei) |
| **En API** za gesla, passkeyje in Google prijavo | Razhroščevanje je težje (napake domene/podpisa so skope) |
| Hitrejša prijava (en dotik + prstni odtis) | Uporabniki koncepta še ne poznajo dobro |
| Passkeyji se **sinhronizirajo** med napravami (Google račun) | Izguba dostopa do Google računa = izguba passkeyjev (potreben rezervni način prijave) |
| Odprt standard (**FIDO2/WebAuthn**) – isti passkey dela tudi na spletu | Na emulatorju potrebuješ sliko z Google Play, prijavljen Google račun in zaklep zaslona |
| Strežnik hrani samo **javne** ključe – vdor v bazo ne razkrije skrivnosti | Ponudniki se obnašajo malenkost različno (npr. števec podpisov je pri sinhroniziranih passkeyjih vedno 0) |

## 4. Licenca

- `androidx.credentials` in `credentials-play-services-auth`: **Apache License 2.0** (del projekta AndroidX / AOSP).
- `credentials-play-services-auth` uporablja **Google Play Services** (`play-services-auth`, `play-services-fido`), ki so **lastniška (proprietary)** programska oprema pod [Android SDK License](https://developer.android.com/studio/terms).
- Standard WebAuthn (W3C) in FIDO2 (FIDO Alliance) sta odprta in brezplačna.

## 5. Število uporabnikov

- Credential Manager je na voljo na **vseh Android napravah z Google Play Services od Androida 9 naprej** – to so milijarde naprav.
- FIDO Alliance (Passkey Index, okt. 2026) poroča o približno **5 milijardah aktivnih passkeyjev**; po prejšnjem poročilu je bilo **več kot 3 milijarde** passkeyjev, ki ščitijo uporabniške račune.
- Po FIDO raziskavi (svetovni dan passkeyjev 2025) ima **69 % uporabnikov** passkey omogočen vsaj na enem računu.
- Passkeyje podpirajo npr. Google, Apple, Microsoft, Amazon, PayPal, GitHub, WhatsApp, Uber, eBay …

Viri: [FIDO Passkey Index 2026](https://fidoalliance.org/passkey-index-2026/), [FIDO – 3 milijarde passkeyjev](https://www.mobileidworld.com/fido-alliance-reports-3-billion-passkeys-in-use-shows-93-authentication-success-rate/), [World Passkey Day 2025](https://fidoalliance.org/fido-alliance-champions-widespread-passkey-adoption-and-a-passwordless-future-on-world-passkey-day-2025/)

## 6. Časovna in prostorska zahtevnost

**Časovna**
- Kriptografija je hitra: en ECDSA P-256 podpis/preverjanje traja **< 1 ms**, SHA-256 nad nekaj sto bajti zanemarljivo.
- Registracija ali prijava kot celota traja **približno 2–5 s**, skoraj ves čas pa je **čakanje na uporabnika** (izbira računa, prstni odtis).
- Strežnik naredi za eno prijavo O(1) delo (iskanje ključa po ID-ju + en podpis).

**Prostorska**
- Velikost knjižnic (AAR, pred R8): `credentials` ≈ 635 KB, `credentials-play-services-auth` ≈ 177 KB, odvisnosti `play-services-fido` ≈ 430 KB in `play-services-auth` ≈ 200 KB. R8 v release buildu odstrani večino neuporabljene kode.
- En passkey na strežniku: javni ključ **91 B** (SPKI), ID ≈ 16–32 B – skupaj z imenom in števcem **≈ 250 B na uporabnika**.
- Zasebni ključ hrani Google Password Manager – aplikacija sama ne porabi dodatnega prostora.

## 7. Vzdrževanje

- Razvija in vzdržuje ga **Google** (ekipi Android Identity in AndroidX). Koda je javna v AOSP ([androidx na GitHubu](https://github.com/androidx/androidx/tree/androidx-main/credentials)), izdaje pa so na [strani z izdajami](https://developer.android.com/jetpack/androidx/releases/credentials).
- Prva stabilna različica je izšla leta 2023, od takrat redno izhajajo nove različice (alpha → beta → rc → stabilna).
- Zadnja stabilna različica, uporabljena v tem projektu: **1.6.0 (8. 4. 2026)**. V razvoju je že **1.7.0** (alpha).
- Standard ureja **FIDO Alliance** (članice so med drugim Google, Apple, Microsoft, Amazon in številne banke) skupaj z W3C (WebAuthn).

## 8. Scenariji uporabe

1. **Prijava v mobilno aplikacijo** brez gesla (e-trgovina, socialna omrežja).
2. **Bančništvo** – zamenjava gesla + SMS kode z enim korakom, ki je odporen na phishing.
3. **Potrditev občutljive akcije** (plačilo, brisanje računa, sprememba e-pošte) – ponovni podpis challenge-a.
4. **Službeni/šolski sistemi** – prijava zaposlenih ali študentov brez gesel, ki jih je treba ponastavljati.
5. **Isti račun na telefonu in spletu** – passkey, ustvarjen v aplikaciji, deluje tudi v brskalniku na isti domeni.
6. **Prijava na tujem računalniku** – računalnik pokaže QR kodo, telefon ga skenira in odobri prijavo (cross-device / hybrid).
7. **Zdravstvene aplikacije** (dostop do izvidov) – močna avtentikacija brez zapletenih gesel.
8. **Pametni dom / IoT aplikacije** – varen dostop do upravljanja naprav (ključavnice, alarmi).
9. **Migracija obstoječih uporabnikov** – Credential Manager ponudi shranjena gesla in passkeyje v istem oknu, zato lahko uporabnike postopoma preseliš z gesel na passkeyje.

---

## 9. Demo aplikacija

### Kaj prikazuje

| Funkcija | Opis |
|---|---|
| **Ustvari passkey** | Strežnik ustvari challenge → `CredentialManager.createCredential()` → sistemsko okno + prstni odtis → strežnik preveri odgovor in shrani **javni ključ** |
| **Prijava s passkeyjem** | Strežnik ustvari challenge → `CredentialManager.getCredential()` → izbira računa + prstni odtis → strežnik preveri **podpis** |
| **Dnevnik** | Prikaže JSON, ki potuje med strežnikom in napravo (dolge vrednosti so skrajšane) |
| **Replay napad** | Ponovno pošlje star (že uporabljen) odgovor → strežnik ga zavrne |
| **Ponastavi strežnik** | Strežnik pozabi passkeyje → prijava s starim passkeyjem ne uspe |

> **Opomba o strežniku:** zaradi enostavnosti teče strežnik (`FakeServer.kt`) kar v aplikaciji (**mock**). Preverjanja so enaka kot na pravem strežniku: challenge, tip operacije, domena (`rpIdHash`), zastavici UP/UV, ECDSA podpis in števec podpisov. V produkciji ta koda teče na backendu, priporočeno z že preizkušeno knjižnico (npr. [java-webauthn-server](https://github.com/Yubico/java-webauthn-server) ali [SimpleWebAuthn](https://simplewebauthn.dev/)).

### Struktura

```
app/src/main/java/com/example/porapasskeys/
 ├─ MainActivity.kt            UI, gumbi, dnevnik, status
 └─ passkey/
     ├─ PasskeyManager.kt      ovoj okoli CredentialManager (createCredential / getCredential)
     ├─ FakeServer.kt          mock "Relying Party": challenge, preverjanje, shranjevanje javnih ključev
     ├─ WebAuthn.kt            Base64URL, SHA-256, branje authenticatorData, mini CBOR bralnik
     └─ PasskeyErrors.kt       pretvorba vseh izjem v razumljiva sporočila
```

Domena (rpId) **`dukica54.github.io`** gosti datoteko [`/.well-known/assetlinks.json`](https://dukica54.github.io/.well-known/assetlinks.json), ki pove, da tej aplikaciji (paket + SHA-256 podpisa) zaupa, da ustvarja passkeyje za to domeno.

### Ključna koda

```kotlin
// REGISTRACIJA
val request = CreatePublicKeyCredentialRequest(requestJson)          // JSON od strežnika
val result = credentialManager.createCredential(activity, request)   // sistemsko okno
val responseJson = (result as CreatePublicKeyCredentialResponse).registrationResponseJson

// PRIJAVA
val request = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(requestJson)))
val result = credentialManager.getCredential(activity, request)
val responseJson = (result.credential as PublicKeyCredential).authenticationResponseJson
```

### Navodila za zagon

**Zahteve:** Android Studio, emulator ali telefon z **Android 9+**, sliko **"Google Play"**, prijavljenim **Google računom** in nastavljenim **zaklepom zaslona** (PIN + prstni odtis).

1. Kloniraj repozitorij in ga odpri v Android Studiu.
2. Emulator: *Device Manager* → naprava z oznako **Google Play** (npr. API 34+).
3. V emulatorju: *Settings → Google* → prijava z Google računom.
4. V emulatorju: *Settings → Security → Screen lock → PIN*, nato *Fingerprint* → med dodajanjem prsta v oknu emulatorja klikni **⋯ (Extended controls) → Fingerprint → Touch sensor** (večkrat).
5. Zaženi aplikacijo (▶ Run). Vpiši uporabniško ime → **Ustvari passkey** → potrdi s prstnim odtisom (Extended controls → Fingerprint → *Touch sensor*).
6. **Prijava s passkeyjem** → izberi račun → prstni odtis.

> ⚠️ Passkey bo deloval le, če je SHA-256 podpisa tvojega APK-ja v `assetlinks.json`. Če aplikacijo podpišeš z drugim ključem (drug računalnik = drug debug ključ), je treba dodati njegov prstni odtis: `./gradlew signingReport`.

### Zaslonski posnetki

| Začetni zaslon | Sistemsko okno (registracija) | Uspešna prijava | Napaka (replay) |
|---|---|---|---|
| ![](docs/screenshots/01_zacetni_zaslon.png) | ![](docs/screenshots/02_registracija.png) | ![](docs/screenshots/03_prijava.png) | ![](docs/screenshots/04_replay.png) |

---

## 10. Izjeme (kaj gre lahko narobe)

Vse izjeme so obravnavane v [`PasskeyErrors.kt`](app/src/main/java/com/example/porapasskeys/passkey/PasskeyErrors.kt) in prikazane v statusni kartici in dnevniku.

| Situacija | Izjema | Kako jo sprožiš v demu |
|---|---|---|
| Prazno uporabniško ime | validacija (`TextInputLayout.error`) | klikni *Ustvari passkey* brez imena |
| Uporabnik zapre sistemsko okno | `CreateCredentialCancellationException` / `GetCredentialCancellationException` | v oknu klikni nazaj / *Cancel* |
| Uporabnik predolgo ne potrdi (60 s) | `CreateCredentialCustomException` – *"[15] Flow has timed out"* | odpri okno in počakaj |
| Na napravi ni passkeyja | `NoCredentialException` | *Prijava* pred prvo registracijo |
| Uporabnik že ima passkey | `CreatePublicKeyCredentialDomException` (`InvalidStateError`) | dvakrat registriraj isto ime |
| Domena ne zaupa aplikaciji | `CreatePublicKeyCredentialDomException` (`SecurityError`) | spremeni `RP_ID` ali odstrani paket iz `assetlinks.json` |
| Ni Google računa / zaklepa zaslona | `CreateCredentialNoCreateOptionException`, `…ProviderConfigurationException` | emulator brez Google računa |
| Naprava ne podpira passkeyjev | `…UnsupportedException` / API < 28 | starejši emulator |
| **Replay napad** | `ServerException` – challenge je že porabljen | gumb *Replay napad* po prijavi |
| **Neznan passkey** | `ServerException` – strežnik ne pozna ključa | *Ponastavi strežnik* → *Prijava* |
| Napačen podpis / challenge / domena | `ServerException` | (zaščita v `FakeServer.finishLogin`) |

---

## 11. Uporaba v lastnem projektu

V nalogo z vaj **GuitarShop** ([repozitorij `guitarshop-passkeys`](https://github.com/dukica54/guitarshop-passkeys) – kopija naloge z vaj, nadgrajena s passkeyji) sem dodal **prijavni zaslon s passkeyjem**:

- nova `LoginActivity` je prvi zaslon aplikacije (registracija + prijava),
- `MainActivity` (seznam kitar) se odpre šele po uspešni prijavi – brez prijave te vrne na prijavni zaslon,
- v `SettingsActivity` je prikazan prijavljeni uporabnik in gumb **Odjava**,
- uporabljena je ista koda (`auth/PasskeyManager.kt`, `auth/FakeServer.kt` …) in isti `assetlinks.json` (dodan paket `com.example.matijadukaric`).

![GuitarShop prijava](docs/screenshots/05_guitarshop_login.png)

---

## Viri

- [Credential Manager – dokumentacija](https://developer.android.com/identity/sign-in/credential-manager)
- [Passkeys na Androidu](https://developer.android.com/identity/passkeys)
- [Izdaje androidx.credentials](https://developer.android.com/jetpack/androidx/releases/credentials)
- [Digital Asset Links](https://developers.google.com/digital-asset-links/v1/getting-started)
- [WebAuthn (W3C)](https://www.w3.org/TR/webauthn-3/) · [FIDO Alliance – passkeys](https://fidoalliance.org/passkeys/)
- [FIDO Passkey Index 2026](https://fidoalliance.org/passkey-index-2026/)

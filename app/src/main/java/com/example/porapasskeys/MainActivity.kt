package com.example.porapasskeys

import android.os.Bundle
import android.util.Log
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.porapasskeys.databinding.ActivityMainBinding
import com.example.porapasskeys.passkey.FakeServer
import com.example.porapasskeys.passkey.PasskeyManager
import com.example.porapasskeys.passkey.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var passkeys: PasskeyManager
    private lateinit var server: FakeServer

    /** Zadnji uspešen odgovor prijave – uporabimo ga za demonstracijo replay napada. */
    private var lastLoginResponse: String? = null
    private var loggedInUser: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        passkeys = PasskeyManager(this)
        server = FakeServer(applicationContext)

        binding.tvRpId.text = getString(R.string.rp_id_label, FakeServer.RP_ID)
        binding.btnRegister.setOnClickListener { register() }
        binding.btnLogin.setOnClickListener { login() }
        binding.btnLogout.setOnClickListener { logout() }
        binding.btnReplay.setOnClickListener { replayAttack() }
        binding.btnResetServer.setOnClickListener { resetServer() }
        binding.btnClearLog.setOnClickListener { binding.tvLog.text = "" }

        if (!passkeys.isSupported()) {
            showError(getString(R.string.status_unsupported))
            binding.btnRegister.isEnabled = false
            binding.btnLogin.isEnabled = false
        } else {
            showInfo(getString(R.string.status_logged_out))
        }
        refreshUsers()
    }

    // ---------------------------------------------------------------- REGISTRACIJA

    private fun register() {
        val username = binding.etUsername.text?.toString()?.trim().orEmpty()
        if (username.isEmpty()) {
            binding.tilUsername.error = getString(R.string.error_username_empty)
            return
        }
        binding.tilUsername.error = null

        runPasskeyOperation("REGISTRACIJA") {
            val request = server.startRegistration(username)
            log("1) Strežnik -> zahteva (PublicKeyCredentialCreationOptions):\n${pretty(request)}")

            val response = passkeys.createPasskey(request)   // <- sistemsko okno + prstni odtis
            log("2) Naprava -> odgovor (registrationResponseJson):\n${pretty(response)}")

            val user = server.finishRegistration(response)
            log("3) Strežnik: podpis/challenge/domena OK, shranjen JAVNI ključ.\n   origin = ${user.origin}")
            showSuccess(getString(R.string.status_registered, user.username))
        }
    }

    // ---------------------------------------------------------------- PRIJAVA

    private fun login() {
        runPasskeyOperation("PRIJAVA") {
            val request = server.startLogin()
            log("1) Strežnik -> zahteva (PublicKeyCredentialRequestOptions):\n${pretty(request)}")

            val response = passkeys.signInWithPasskey(request)   // <- izbira računa + prstni odtis
            log("2) Naprava -> podpisan odgovor (authenticationResponseJson):\n${pretty(response)}")

            val user = server.finishLogin(response)
            lastLoginResponse = response
            loggedInUser = user.username
            log("3) Strežnik: podpis preverjen z javnim ključem -> prijavljen ${user.username}")
            showSuccess(getString(R.string.status_logged_in, user.username))
        }
    }

    private fun logout() {
        loggedInUser = null
        log("Odjava.")
        showInfo(getString(R.string.status_logged_out))
    }

    // ---------------------------------------------------------------- DEMO NAPAK

    /** Napadalec prestreže star odgovor in ga pošlje znova -> strežnik ga zavrne (challenge je porabljen). */
    private fun replayAttack() {
        val old = lastLoginResponse
        if (old == null) {
            showError(getString(R.string.error_replay_no_login))
            return
        }
        log("── REPLAY: ponovno pošiljam STAR odgovor prijave ──")
        try {
            server.finishLogin(old)
            showSuccess("To se ne bi smelo zgoditi!")
        } catch (e: Exception) {
            log("✖ ${e.toUserMessage()}")
            showError(e.toUserMessage())
        }
    }

    /** Strežnik "pozabi" vse passkeyje – passkey na napravi ostane, a ga strežnik ne prepozna več. */
    private fun resetServer() {
        server.reset()
        lastLoginResponse = null
        loggedInUser = null
        log("── Strežnik ponastavljen (passkeyji v Google Password Managerju ostanejo) ──")
        showInfo(getString(R.string.status_server_reset))
        refreshUsers()
    }

    // ---------------------------------------------------------------- pomožno

    /** Zažene operacijo v korutini, med izvajanjem onemogoči gumbe in ujame VSE izjeme. */
    private fun runPasskeyOperation(name: String, block: suspend () -> Unit) {
        log("── $name ──")
        setButtonsEnabled(false)
        lifecycleScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e   // korutina je bila preklicana (npr. zaprta aktivnost) – ne lovimo
            } catch (e: Exception) {
                Log.w(TAG, "$name ni uspela", e)
                log("✖ ${e.javaClass.simpleName}\n   ${e.toUserMessage()}")
                showError(e.toUserMessage())
            } finally {
                setButtonsEnabled(true)
                refreshUsers()
            }
        }
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        listOf(binding.btnRegister, binding.btnLogin, binding.btnReplay, binding.btnResetServer)
            .forEach { it.isEnabled = enabled }
        binding.progress.visibility = if (enabled) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun refreshUsers() {
        val users = server.registeredUsers()
        binding.tvUsers.text = getString(
            R.string.server_users, if (users.isEmpty()) "–" else users.joinToString(", ")
        )
        binding.btnLogout.isEnabled = loggedInUser != null
    }

    private fun showSuccess(text: String) = showStatus("✔ $text", R.color.status_ok)
    private fun showError(text: String) = showStatus("✖ $text", R.color.status_error)
    private fun showInfo(text: String) = showStatus(text, R.color.status_info)

    private fun showStatus(text: String, colorRes: Int) {
        binding.tvStatus.text = text
        binding.cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, colorRes))
        binding.btnLogout.isEnabled = loggedInUser != null
    }

    private fun log(message: String) {
        Log.d(TAG, message)
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        binding.tvLog.append("[$time] $message\n")
        binding.scrollLog.post { binding.scrollLog.fullScroll(android.view.View.FOCUS_DOWN) }
    }

    /** Lepo izpiše JSON, dolge Base64 vrednosti pa skrajša (da je log berljiv). */
    private fun pretty(json: String): String = runCatching { (shorten(JSONObject(json)) as JSONObject).toString(2) }.getOrDefault(json)

    private fun shorten(value: Any?): Any? = when (value) {
        is JSONObject -> JSONObject().also { out -> value.keys().forEach { k -> out.put(k, shorten(value.get(k))) } }
        is JSONArray -> JSONArray().also { out -> for (i in 0 until value.length()) out.put(shorten(value.get(i))) }
        is String -> if (value.length > 40) value.take(24) + "…(${value.length} znakov)" else value
        else -> value
    }

    companion object {
        private const val TAG = "PasskeyDemo"
    }
}

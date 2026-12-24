package com.tirzadona.bobtv

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LoginActivity : AppCompatActivity() {
    private lateinit var serverInp: EditText
    private lateinit var userInp: EditText
    private lateinit var passInp: EditText
    private lateinit var m3uInp: EditText
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var btn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = SessionStore.load(this)
        if (saved != null) {
            startActivity(Intent(this, BrowseActivity::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_login)
        serverInp = findViewById(R.id.loginServer)
        userInp = findViewById(R.id.loginUser)
        passInp = findViewById(R.id.loginPass)
        m3uInp = findViewById(R.id.loginM3u)
        status = findViewById(R.id.loginStatus)
        progress = findViewById(R.id.loginProgress)
        btn = findViewById(R.id.loginBtn)

        btn.setOnClickListener { connect() }
        btn.requestFocus()
    }

    private fun setBusy(busy: Boolean) {
        progress.visibility = if (busy) View.VISIBLE else View.GONE
        btn.isEnabled = !busy
        btn.text = if (busy) "CONECTANDO..." else "CONECTAR"
    }

    private fun connect() {
        val m3uRaw = m3uInp.text.toString().trim()
        if (m3uRaw.isNotBlank()) {
            connectM3u(m3uRaw)
            return
        }
        val server = normalizeServer(serverInp.text.toString())
        val user = userInp.text.toString().trim()
        val pass = passInp.text.toString()
        if (server.isBlank() || user.isBlank() || pass.isBlank()) {
            status.text = "Preencha Xtream (servidor/usuário/senha) OU cole seus links M3U abaixo."
            return
        }
        val session = Session(server, user, pass)
        status.text = ""
        setBusy(true)
        Thread {
            var err: String? = null
            try {
                Xtream.validate(session)
                val v = LicenseGate.check(this, session)
                if (!v.ok) err = v.message
            } catch (e: Exception) {
                err = e.message ?: "Não consegui conectar"
            }
            runOnUiThread {
                setBusy(false)
                if (err == null) {
                    SessionStore.save(this, session)
                    startActivity(Intent(this, BrowseActivity::class.java))
                    finish()
                } else {
                    status.text = "Não conectou: $err"
                }
            }
        }.start()
    }

    private fun connectM3u(raw: String) {
        val urls = raw.split('\n', ';', '\r').map { it.trim() }.filter { it.isNotBlank() }
        if (urls.isEmpty()) {
            status.text = "Nenhum link M3U válido."
            return
        }
        status.text = ""
        setBusy(true)
        Thread {
            var err: String? = null
            var total = 0
            try {
                for (u in urls) {
                    total += M3uParser.parse(Xtream.getText(u)).size
                }
                if (total == 0) err = "Nenhum canal encontrado nesses links"
                if (err == null) {
                    val v = LicenseGate.check(this, Session("", "", "", "m3u", urls.joinToString("\n")))
                    if (!v.ok) err = v.message
                }
            } catch (e: Exception) {
                err = e.message ?: "Não consegui baixar a lista"
            }
            runOnUiThread {
                setBusy(false)
                if (err == null) {
                    SessionStore.save(this, Session("", "", "", "m3u", urls.joinToString("\n")))
                    startActivity(Intent(this, BrowseActivity::class.java))
                    finish()
                } else {
                    status.text = "Não conectou: $err"
                }
            }
        }.start()
    }
}

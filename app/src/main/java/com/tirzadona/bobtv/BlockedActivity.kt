package com.tirzadona.bobtv

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class BlockedActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blocked)
        findViewById<TextView>(R.id.blockedMsg).text =
            intent.getStringExtra("msg") ?: "Servico indisponivel no momento."
        val back = findViewById<Button>(R.id.blockedBack)
        back.setOnClickListener {
            SessionStore.clear(this)
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
        back.requestFocus()
    }
}

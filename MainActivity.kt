package com.example.ultron

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var conversation: TextView
    private lateinit var input: EditText
    private var tts: TextToSpeech? = null
    private val speechRequest = 41

    // Set this to your own HTTPS backend URL. Never put an AI provider secret in this app.
    private val assistantEndpoint = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        conversation = findViewById(R.id.conversation)
        input = findViewById(R.id.commandInput)
        tts = TextToSpeech(this, this)

        findViewById<Button>(R.id.voiceButton).setOnClickListener { listen() }
        findViewById<Button>(R.id.sendButton).setOnClickListener { handleCommand(input.text.toString()) }
        findViewById<Button>(R.id.accessibilityButton).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 7)
        }
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) tts?.language = Locale("en", "IN")
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "ULTRON is listening")
        }
        try { startActivityForResult(intent, speechRequest) }
        catch (_: Exception) { status.text = "Speech recognition is unavailable on this device." }
    }

    @Deprecated("Deprecated by Android, retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == speechRequest && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            input.setText(spoken)
            handleCommand(spoken)
        }
    }

    private fun handleCommand(raw: String) {
        val command = raw.trim()
        if (command.isEmpty()) return
        conversation.text = "YOU: $command\n\nULTRON: Processing..."
        when {
            command.contains("open youtube", true) || command.contains("यूट्यूब", true) ->
                openApp("com.google.android.youtube")
            command.contains("open settings", true) || command.contains("सेटिंग", true) ->
                startActivity(Intent(Settings.ACTION_SETTINGS))
            command.contains("volume", true) || command.contains("आवाज़", true) ->
                reply("I can open sound settings. Please adjust the volume there.")
                    .also { startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
            else -> askBackend(command)
        }
    }

    private fun openApp(packageName: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            startActivity(launch)
            reply("Opening the requested app.")
        } else reply("That app is not installed.")
    }

    private fun askBackend(prompt: String) {
        if (assistantEndpoint.isBlank()) {
            reply("My AI connection is not configured yet. Add your secure HTTPS backend endpoint in MainActivity.")
            return
        }
        thread {
            try {
                val connection = (URL(assistantEndpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use {
                    it.write(JSONObject().put("message", prompt).toString().toByteArray())
                }
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val answer = JSONObject(response).optString("reply", "I received your request.")
                runOnUiThread { reply(answer) }
                connection.disconnect()
            } catch (_: Exception) {
                runOnUiThread { reply("I couldn't reach my AI server. Check your internet and backend configuration.") }
            }
        }
    }

    private fun reply(message: String) {
        conversation.text = "ULTRON: $message"
        status.text = "SYSTEM READY"
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "ultron_reply")
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

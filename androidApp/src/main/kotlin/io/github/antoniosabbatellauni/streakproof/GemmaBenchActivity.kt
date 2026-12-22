package io.github.antoniosabbatellauni.streakproof

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

// Temporary: runs every prompt of prompts.json on test/*.jpg with Gemma 4. Not for main.
class GemmaBenchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val view = TextView(this).apply { text = "Test Gemma in corso"; textSize = 24f; setPadding(60, 300, 60, 60) }
        setContentView(view)
        val gpu = intent.getStringExtra("delegate") != "CPU"
        thread {
            val dir = getExternalFilesDir(null)!!
            val done = try {
                val prompts = JSONObject(File(dir, "prompts.json").readText())
                val t0 = SystemClock.elapsedRealtime()
                Engine(
                    EngineConfig(
                        modelPath = File(dir, "gemma-4-E2B-it.litertlm").path,
                        backend = if (gpu) Backend.GPU() else Backend.CPU(),
                        visionBackend = Backend.GPU(),
                        maxNumTokens = 1024,
                        cacheDir = cacheDir.path,
                    ),
                ).use { engine ->
                    engine.initialize()
                    Log.i("PhotoBench", "LOAD " + (SystemClock.elapsedRealtime() - t0))
                    val config = ConversationConfig(samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0))
                    File(dir, "test").listFiles()!!.sorted().forEach { f ->
                        val answers = JSONObject()
                        val ms = JSONObject()
                        for (k in prompts.keys()) {
                            val t = SystemClock.elapsedRealtime()
                            val a = engine.createConversation(config).use {
                                it.sendMessage(Contents.of(Content.ImageFile(f.path), Content.Text(prompts.getString(k)))).toString()
                            }
                            ms.put(k, SystemClock.elapsedRealtime() - t)
                            answers.put(k, a)
                        }
                        Log.i("PhotoBench", JSONObject().put("photo", f.name).put("ms", ms).put("a", answers).toString())
                        runOnUiThread { view.text = "Test Gemma: ${f.name}" }
                    }
                }
                "DONE"
            } catch (e: Throwable) {
                "FAILED $e"
            }
            Log.i("PhotoBench", done)
            runOnUiThread { view.text = done }
        }
    }
}

package io.github.antoniosabbatellauni.streakproof

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.widget.TextView
import com.google.mediapipe.tasks.decision.DecisionMakerDelegate
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

// Temporary: reads schema.json and test/*.jpg from the app folder, writes results.jsonl. Not for main.
class PhotoBenchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = TextView(this).apply { text = "Test in corso"; textSize = 24f; setPadding(60, 300, 60, 60) }
        setContentView(view)
        val delegate = DecisionMakerDelegate.valueOf(intent.getStringExtra("delegate") ?: "GPU")
        thread {
            val dir = getExternalFilesDir(null)!!
            val out = File(filesDir, "results.jsonl").apply { delete() }
            val done = try {
                val schema = File(dir, "schema.json").readText()
                val t0 = SystemClock.elapsedRealtime()
                PhotoVerifier(this, File(dir, "embeddinggemma-2.litertlm"), delegate).use { v ->
                    android.util.Log.i("PhotoBench", "LOAD " + (SystemClock.elapsedRealtime() - t0))
                    File(dir, "test").listFiles()!!.sorted().forEach { f ->
                        val t = SystemClock.elapsedRealtime()
                        val r = JSONObject(v.ask(f.readBytes(), schema))
                        val line = JSONObject().put("photo", f.name).put("ms", SystemClock.elapsedRealtime() - t).put("r", r)
                        out.appendText("$line\n")
                        android.util.Log.i("PhotoBench", line.toString())
                    }
                }
                "DONE"
            } catch (e: Throwable) {
                "FAILED $e"
            }
            android.util.Log.i("PhotoBench", done)
            runOnUiThread { view.text = done }
        }
    }
}

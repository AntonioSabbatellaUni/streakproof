package io.github.antoniosabbatellauni.streakproof

import android.content.Context
import com.google.mediapipe.tasks.decision.DecisionContext
import com.google.mediapipe.tasks.decision.DecisionMaker
import com.google.mediapipe.tasks.decision.DecisionMakerDelegate
import com.google.mediapipe.tasks.decision.DecisionMakerOptions
import org.json.JSONObject
import java.io.File

/** Asks EmbeddingGemma 2, on the device, whether a photo shows a habit. */
class PhotoVerifier(context: Context, model: File, delegate: DecisionMakerDelegate) : AutoCloseable {
    private val maker = DecisionMaker.createFromOptions(
        context,
        DecisionMakerOptions.builder()
            .setModelPath(model.path)
            .setMaxNumTokens(256)
            .setDelegate(delegate)
            .build(),
    )

    /** [habits]: id to (what the photo must show, what it shows otherwise). Returns the raw JSON answer. */
    fun check(jpeg: ByteArray, habits: Map<String, Pair<String, String>>): String {
        val questions = JSONObject()
        for ((id, d) in habits) {
            questions.put(
                id,
                JSONObject().put("type", "yes_no").put("prompt", "Does the photo show this: ${d.first}?")
                    .put("yes_description", d.first).put("no_description", d.second),
            )
        }
        return maker.evaluateJson(
            DecisionContext(text = "", imageBytes = jpeg),
            JSONObject().put("questions", questions).toString(),
        )
    }

    override fun close() = maker.close()
}

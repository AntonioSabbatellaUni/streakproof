package io.github.antoniosabbatellauni.streakproof

import android.content.Context
import com.google.mediapipe.tasks.decision.DecisionContext
import com.google.mediapipe.tasks.decision.DecisionMaker
import com.google.mediapipe.tasks.decision.DecisionMakerDelegate
import com.google.mediapipe.tasks.decision.DecisionMakerOptions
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

    /** [schema]: MediaPipe DecisionMaker questions as JSON. Returns the raw JSON answer. */
    fun ask(jpeg: ByteArray, schema: String): String =
        maker.evaluateJson(DecisionContext(text = "", imageBytes = jpeg), schema)

    override fun close() = maker.close()
}

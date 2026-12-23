package io.github.antoniosabbatellauni.streakproof

import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

// The model reads the keys too: with neutral ones (habit, other1) it recognised 1 open book out of 6 instead of 5.
private val habitScenes = mapOf(
    "bed" to "a neatly made bed with smooth tidy covers",
    "reading" to "an open book with visible pages, or a person reading a book",
    "breakfast" to "a bowl or plate of healthy food such as fruit, cereal or yogurt",
    "running" to "a person running or jogging outdoors, or an outdoor running path",
    "plants" to "green houseplants with leaves",
)

private val otherScenes = mapOf(
    "messy_bed" to "an unmade bed with crumpled sheets",
    "closed_book" to "a closed book or a bookshelf",
    "person" to "a portrait of a person indoors",
    "furniture" to "a sofa or armchair in a living room",
    "street" to "a street with cars and traffic",
    "wall" to "an empty plain wall",
)

/** The answer that proves [habit] in a [sceneQuestion]. */
fun sceneKey(habit: Habit) = when (habit.kind) {
    Kind.BED -> "bed"
    Kind.READ -> "reading"
    Kind.FOOD -> "breakfast"
    Kind.RUN -> "running"
    Kind.PLANT -> "plants"
    Kind.OTHER -> habit.see.ifBlank { habit.name }
}

/**
 * MediaPipe DecisionMaker question "which scene is this?". The photo is accepted when [sceneKey] wins.
 * A yes/no question does not work: EmbeddingGemma 2 gives 50-70% to unrelated photos.
 */
fun sceneQuestion(habit: Habit): String {
    // A custom habit may be about any object or food, so those do not compete with it.
    val scenes = if (habit.kind == Kind.OTHER) otherScenes + (sceneKey(habit) to sceneKey(habit))
    else habitScenes + otherScenes + ("object" to "a random object on a table")
    return buildJsonObject {
        putJsonObject("questions") {
            putJsonObject("scene") {
                put("type", "choice")
                put("prompt", "What does the photo show?")
                putJsonArray("choices") {
                    for ((key, description) in scenes) addJsonObject {
                        put("key", key)
                        put("description", description)
                    }
                }
            }
        }
    }.toString()
}

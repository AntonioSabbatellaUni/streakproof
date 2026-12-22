package io.github.antoniosabbatellauni.streakproof

import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private val habitScenes = mapOf(
    Kind.BED to "a neatly made bed with smooth tidy covers",
    Kind.READ to "an open book with visible pages, or a person reading a book",
    Kind.FOOD to "a bowl or plate of healthy food such as fruit, cereal or yogurt",
    Kind.RUN to "a person running or jogging outdoors, or an outdoor running path",
    Kind.PLANT to "green houseplants with leaves",
)

private val otherScenes = listOf(
    "an unmade bed with crumpled sheets",
    "a closed book or a bookshelf",
    "a portrait of a person indoors",
    "a sofa or armchair in a living room",
    "a street with cars and traffic",
    "an empty plain wall",
    "a phone or computer screen",
)
private const val ANY_OBJECT = "a random object on a table"

const val HABIT_KEY = "habit"

/**
 * MediaPipe DecisionMaker question "which scene is this?". The photo is accepted when [HABIT_KEY] wins.
 * A yes/no question does not work: EmbeddingGemma 2 gives 50-70% to unrelated photos.
 */
fun sceneQuestion(habit: Habit): String {
    val target = habitScenes[habit.kind]
    // A custom habit may be about any object or food, so those do not compete with it.
    val others = if (target == null) otherScenes else habitScenes.values - target + otherScenes + ANY_OBJECT
    return buildJsonObject {
        putJsonObject("questions") {
            putJsonObject("scene") {
                put("type", "choice")
                put("prompt", "What does the photo show?")
                putJsonArray("choices") {
                    addJsonObject {
                        put("key", HABIT_KEY)
                        put("description", target ?: habit.see.ifBlank { habit.name })
                    }
                    others.forEachIndexed { i, text ->
                        addJsonObject {
                            put("key", "other$i")
                            put("description", text)
                        }
                    }
                }
            }
        }
    }.toString()
}

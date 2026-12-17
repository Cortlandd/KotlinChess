package com.cortland.kotlinchess

import com.google.gson.Gson
import com.google.gson.JsonParseException

fun Game.toJson(): String = Gson().toJson(dictionaryRepresentation)

fun Game.Companion.fromJson(json: String): Game? = try {
    Gson().fromJson(json, Map::class.java)?.let { fromDictionary(it) }
} catch (e: JsonParseException) {
    null
}

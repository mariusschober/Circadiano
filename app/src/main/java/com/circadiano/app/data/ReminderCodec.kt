package com.circadiano.app.data

import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class ReminderDecodeResult(
    val reminders: List<RelativeReminder>,
    val errors: List<String> = emptyList(),
) {
    val isClean: Boolean get() = errors.isEmpty()
}

object ReminderCodec {
    const val SCHEMA_VERSION = 1
    private val json = Json { prettyPrint = false }

    fun encode(reminders: List<RelativeReminder>): String = buildJsonObject {
        put("schemaVersion", SCHEMA_VERSION)
        put("reminders", buildJsonArray {
            reminders.forEach { reminder ->
                add(buildJsonObject {
                    put("id", reminder.id)
                    put("label", reminder.label)
                    put("anchor", reminder.anchor.name)
                    put("offsetMinutes", reminder.offsetMinutes)
                    reminder.customMinuteOfDay?.let { put("customMinuteOfDay", it) }
                    put("deliveryType", reminder.deliveryType.name)
                    put("enabled", reminder.enabled)
                    put("vibrate", reminder.vibrate)
                    put("sound", reminder.sound)
                    reminder.soundUri?.let { put("soundUri", it) }
                })
            }
        })
    }.toString()

    fun decode(raw: String?): ReminderDecodeResult {
        if (raw.isNullOrBlank()) return ReminderDecodeResult(emptyList())
        return runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val version = root["schemaVersion"]?.jsonPrimitive?.intOrNull
                ?: return ReminderDecodeResult(emptyList(), listOf("Missing reminder schema version"))
            if (version != SCHEMA_VERSION) {
                return ReminderDecodeResult(emptyList(), listOf("Unsupported reminder schema version $version"))
            }
            val rows = root["reminders"]?.jsonArray
                ?: return ReminderDecodeResult(emptyList(), listOf("Missing reminders array"))
            val errors = mutableListOf<String>()
            val reminders = rows.mapIndexedNotNull { index, element ->
                runCatching {
                    val value = element.jsonObject
                    RelativeReminder(
                        id = value.requiredString("id"),
                        label = value.requiredString("label"),
                        anchor = ReminderAnchor.valueOf(value.requiredString("anchor")),
                        offsetMinutes = value["offsetMinutes"]?.jsonPrimitive?.intOrNull ?: 0,
                        customMinuteOfDay = value["customMinuteOfDay"]?.jsonPrimitive?.intOrNull,
                        deliveryType = DeliveryType.valueOf(value.requiredString("deliveryType")),
                        enabled = value["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                        vibrate = value["vibrate"]?.jsonPrimitive?.booleanOrNull ?: true,
                        sound = value["sound"]?.jsonPrimitive?.booleanOrNull ?: true,
                        soundUri = value["soundUri"]?.jsonPrimitive?.contentOrNull,
                    )
                }.getOrElse { error ->
                    errors += "Reminder row $index: ${error.message ?: error::class.java.simpleName}"
                    null
                }
            }
            ReminderDecodeResult(reminders, errors)
        }.getOrElse { error ->
            ReminderDecodeResult(emptyList(), listOf("Invalid reminder JSON: ${error.message ?: error::class.java.simpleName}"))
        }
    }

    fun decodeLegacy(raw: String?): ReminderDecodeResult {
        if (raw.isNullOrBlank()) return ReminderDecodeResult(emptyList())
        val errors = mutableListOf<String>()
        val reminders = raw.lineSequence().mapIndexedNotNull { index, line ->
            val parts = line.split('|')
            if (parts.size < 9) {
                errors += "Legacy reminder row $index has ${parts.size} fields"
                return@mapIndexedNotNull null
            }
            runCatching {
                RelativeReminder(
                    id = parts[0],
                    label = parts[1],
                    anchor = ReminderAnchor.valueOf(parts[2]),
                    offsetMinutes = parts[3].toInt(),
                    customMinuteOfDay = parts[4].toIntOrNull(),
                    deliveryType = DeliveryType.valueOf(parts[5]),
                    enabled = parts[6].toBooleanStrict(),
                    vibrate = parts[7].toBooleanStrict(),
                    sound = parts[8].toBooleanStrict(),
                    soundUri = parts.getOrNull(9)?.takeIf(String::isNotBlank)?.replace("%7C", "|"),
                )
            }.getOrElse { error ->
                errors += "Legacy reminder row $index: ${error.message ?: error::class.java.simpleName}"
                null
            }
        }.toList()
        return ReminderDecodeResult(reminders, errors)
    }

    private fun Map<String, kotlinx.serialization.json.JsonElement>.requiredString(key: String): String =
        get(key)?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
            ?: error("Missing $key")
}

package com.circadiano.app.data

import android.content.Context
import com.circadiano.app.BuildConfig
import com.circadiano.core.model.ApprovalStatus
import com.circadiano.core.model.EvidenceClass
import com.circadiano.core.model.ProtocolRule
import java.time.LocalDate
import org.json.JSONObject

class ProtocolRepository(private val context: Context) {
    @Volatile
    var diagnostic: String? = null
        private set

    fun loadKruseV1(): List<ProtocolRule> = try {
        val payload = context.assets.open("protocol/kruse_v1.json").bufferedReader().use { it.readText() }
        val root = JSONObject(payload)
        val packVersion = root.getString("packVersion")
        val source = root.optString("sourceBundle", "Attached protocol briefing")
        val rules = root.getJSONArray("rules")
        check(rules.length() > 0) { "Protocol source contains no rules" }
        (0 until rules.length()).map { index ->
            val value = rules.getJSONObject(index)
            ProtocolRule(
                id = value.getString("id"),
                packVersion = packVersion,
                title = value.getString("title"),
                triggerDescription = value.getString("trigger"),
                actionDescription = value.getString("action"),
                exactTimingOrQuantity = value.optString("exactTimingOrQuantity").takeIf { it.isNotBlank() },
                context = value.optString("context").takeIf { it.isNotBlank() },
                sources = value.optJSONArray("sources")?.let { array ->
                    (0 until array.length()).map(array::getString)
                }.orEmpty().ifEmpty { listOf(source) },
                evidenceClass = EvidenceClass.valueOf(value.getString("evidenceClass")),
                contraindications = value.optJSONArray("contraindications")?.let { array ->
                    (0 until array.length()).map(array::getString)
                }.orEmpty(),
                scientificStatus = ApprovalStatus.valueOf(value.getString("scientificStatus")),
                clinicalSafetyStatus = ApprovalStatus.valueOf(value.getString("clinicalSafetyStatus")),
                legalStatus = ApprovalStatus.valueOf(value.getString("legalStatus")),
                reviewer = value.optString("reviewer").takeIf { it.isNotBlank() && it != "null" },
                approvalDate = value.optString("approvalDate").takeIf { it.isNotBlank() && it != "null" }?.let(LocalDate::parse),
                publicEnabled = value.optBoolean("publicEnabled", false),
            )
        }.also { diagnostic = null }
    } catch (error: Exception) {
        diagnostic = "Protocol source unavailable: ${error.message ?: error.javaClass.simpleName}"
        if (BuildConfig.DEBUG || BuildConfig.ALLOW_UNREVIEWED_PROTOCOL) {
            throw IllegalStateException(diagnostic, error)
        }
        emptyList()
    }
}

internal fun protocolIsAvailable(ruleCount: Int, diagnostic: String?): Boolean =
    ruleCount > 0 && diagnostic == null

package com.crystallistings.domain

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

/** listing.json: the listing's record, kept in its folder beside the photos. */
@OptIn(ExperimentalSerializationApi::class)
internal object ListingJson {
    private val json = Json { prettyPrint = true }

    fun encode(listing: Listing): String = json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("id", JsonPrimitive(listing.id))
            put("title", JsonPrimitive(listing.title))
            put("description", JsonPrimitive(listing.description))
            // Written as typed (24.50, not 24.5): it is money, so never round-tripped through a double.
            put("price", listing.price?.let { JsonUnquotedLiteral(it.toPlainString()) } ?: JsonNull)
            put("createdAt", JsonPrimitive(listing.createdAt.toString()))
            put("photos", JsonArray(listing.photos.map(::JsonPrimitive)))
            put("status", JsonPrimitive(listing.status.json))
            listing.uploadedAt?.let { put("uploadedAt", JsonPrimitive(it.toString())) }
            listing.purchaseId?.let { put("purchase", JsonPrimitive(it)) }
            listing.cost?.let { put("cost", JsonUnquotedLiteral(it.toPlainString())) }
        },
    )

    fun decode(text: String): Listing {
        val obj = json.parseToJsonElement(text).jsonObject
        fun string(key: String) = obj.getValue(key).jsonPrimitive.content
        // Absent from listings saved before they could have a cost.
        fun optional(key: String) = obj[key]?.takeIf { it != JsonNull }?.jsonPrimitive?.content
        return Listing(
            id = string("id"),
            title = string("title"),
            description = string("description"),
            price = optional("price")?.toBigDecimal(),
            createdAt = Instant.parse(string("createdAt")),
            photos = obj.getValue("photos").jsonArray.map { it.jsonPrimitive.content },
            status = ListingStatus.fromJson(string("status")),
            uploadedAt = obj["uploadedAt"]?.let { Instant.parse(it.jsonPrimitive.content) },
            purchaseId = optional("purchase"),
            cost = optional("cost")?.toBigDecimal(),
        )
    }
}

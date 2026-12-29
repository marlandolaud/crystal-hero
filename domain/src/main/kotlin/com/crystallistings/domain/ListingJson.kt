package com.crystallistings.domain

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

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
            put("price", listing.price?.let(::money) ?: JsonNull)
            put("createdAt", JsonPrimitive(listing.createdAt.toString()))
            put("photos", JsonArray(listing.photos.map(::JsonPrimitive)))
            put("status", JsonPrimitive(listing.status.json))
            listing.uploadedAt?.let { put("uploadedAt", JsonPrimitive(it.toString())) }
            if (listing.purchases.isNotEmpty()) put("purchases", JsonArray(listing.purchases.map(::encodeUsed)))
            listing.otherCost?.let { put("otherCost", money(it)) }
            // The total, for reading the record without the app: worked out again when it is read back.
            listing.cost?.let { put("cost", money(it)) }
            listing.sale?.let { put("sale", encodeSale(it)) }
            if (listing.postedOn.isNotEmpty()) put("postedOn", JsonArray(listing.postedOn.map { JsonPrimitive(it.json) }))
        },
    )

    fun decode(text: String): Listing {
        val obj = json.parseToJsonElement(text).jsonObject
        fun string(key: String) = obj.getValue(key).jsonPrimitive.content
        // Absent from listings saved before they could have a cost.
        fun optional(key: String) = obj[key]?.takeIf { it != JsonNull }?.jsonPrimitive?.content
        val cost = optional("cost")?.toBigDecimal()
        // Before a listing could use several purchases it had one piece of one (`purchase`), or a cost she typed.
        val oldPurchase = optional("purchase")?.let { UsedPurchase(it, 1, cost) }
        val purchases = obj["purchases"]?.jsonArray?.map { decodeUsed(it.jsonObject) } ?: listOfNotNull(oldPurchase)
        return Listing(
            id = string("id"),
            title = string("title"),
            description = string("description"),
            price = optional("price")?.toBigDecimal(),
            createdAt = Instant.parse(string("createdAt")),
            photos = obj.getValue("photos").jsonArray.map { it.jsonPrimitive.content },
            status = ListingStatus.fromJson(string("status")),
            uploadedAt = obj["uploadedAt"]?.let { Instant.parse(it.jsonPrimitive.content) },
            purchases = purchases,
            // With no purchases the whole cost is what she typed, in either form.
            otherCost = if (purchases.isEmpty()) cost else optional("otherCost")?.toBigDecimal(),
            sale = obj["sale"]?.takeIf { it != JsonNull }?.jsonObject?.let(::decodeSale),
            postedOn = postedOn(obj["postedOn"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }),
        )
    }

    private fun money(amount: BigDecimal) = JsonUnquotedLiteral(amount.toPlainString())

    private fun encodeUsed(used: UsedPurchase) = buildJsonObject {
        put("id", JsonPrimitive(used.id))
        put("quantity", JsonPrimitive(used.quantity))
        put("pieceCost", used.pieceCost?.let(::money) ?: JsonNull)
    }

    private fun decodeUsed(obj: JsonObject) = UsedPurchase(
        id = obj.getValue("id").jsonPrimitive.content,
        quantity = obj.getValue("quantity").jsonPrimitive.int,
        pieceCost = obj.getValue("pieceCost").jsonPrimitive.contentOrNull?.toBigDecimal(),
    )

    private fun encodeSale(sale: Sale) = buildJsonObject {
        put("date", JsonPrimitive(sale.date.toString()))
        put("platform", JsonPrimitive(sale.platform.json))
        put("price", money(sale.price))
        put("shippingCharged", money(sale.shippingCharged))
        put("fees", money(sale.fees))
        put("shippingPaid", money(sale.shippingPaid))
    }

    private fun decodeSale(obj: JsonObject): Sale {
        fun string(key: String) = obj.getValue(key).jsonPrimitive.content
        return Sale(
            date = LocalDate.parse(string("date")),
            platform = Platform.fromJson(string("platform")),
            price = string("price").toBigDecimal(),
            shippingCharged = string("shippingCharged").toBigDecimal(),
            fees = string("fees").toBigDecimal(),
            shippingPaid = string("shippingPaid").toBigDecimal(),
        )
    }
}

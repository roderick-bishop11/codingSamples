package co.newheights.config

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.PropertyNamingStrategies
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper

/**
 * Single shared Jackson mapper for the app.
 *
 * `jacksonObjectMapper()` registers the Kotlin module (needed to deserialize
 * Kotlin data classes such as [co.newheights.models.FinanceEvent]) and
 * `SNAKE_CASE` maps camelCase properties like `businessId` / `formNumber` to
 * the topic's snake_case fields `business_id` / `form_number`.
 *
 * Strictness options:
 *  - `FAIL_ON_MISSING_CREATOR_PROPERTIES`: without this, a missing non-null
 *    Kotlin `Long` (e.g. `id`) silently becomes `0` instead of failing.
 *    Properties with Kotlin defaults (`ticker`, `formNumber`, `price`) are
 *    still optional and do not trigger this.
 *  - `FAIL_ON_NULL_FOR_PRIMITIVES`: rejects explicit `"id": null` instead of
 *    coercing null to `0`.
 *
 * An [ObjectMapper] is thread-safe once configured, so share this instance
 * instead of constructing new mappers per class. Do not reconfigure it after
 * startup; if a test needs different settings, build a local mapper there.
 */
object JsonMapper {
    val shared: ObjectMapper = jacksonObjectMapper()
        .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
        .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
}

package com.simbiri.presentation.docs

import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Converts serializable types into OpenAPI schemas, so the documentation
 * always matches the JSON the API reads and writes.
 */
class JsonSchemas {
    private val components = sortedMapOf<String, JsonObject>()

    /** Schemas of every class referenced so far. */
    fun components(): JsonObject = JsonObject(components.toMap())

    fun schemaOf(
        descriptor: SerialDescriptor,
    ): JsonObject {
        val schema = when (val kind = descriptor.kind) {
            PrimitiveKind.BOOLEAN -> type("boolean")
            PrimitiveKind.INT, PrimitiveKind.LONG, PrimitiveKind.SHORT, PrimitiveKind.BYTE -> type("integer")
            PrimitiveKind.DOUBLE, PrimitiveKind.FLOAT -> type("number")
            is PrimitiveKind -> type("string")

            SerialKind.ENUM -> buildJsonObject {
                put("type", "string")
                putJsonArray("enum") {
                    repeat(descriptor.elementsCount) { add(descriptor.getElementName(it)) }
                }
            }

            StructureKind.LIST -> buildJsonObject {
                put("type", "array")
                put("items", schemaOf(descriptor.getElementDescriptor(0)))
            }

            StructureKind.MAP -> buildJsonObject {
                put("type", "object")
                put("additionalProperties", schemaOf(descriptor.getElementDescriptor(1)))
            }

            StructureKind.CLASS -> reference(descriptor)
            else -> error("Unsupported kind $kind in ${descriptor.serialName}.")
        }

        return if (descriptor.isNullable) nullable(schema) else schema
    }

    private fun reference(
        descriptor: SerialDescriptor,
    ): JsonObject {
        val name = descriptor.serialName.removeSuffix("?").substringAfterLast('.')

        if (name !in components) {
            // Reserves the name first so that recursive types terminate.
            components[name] = JsonObject(emptyMap())
            components[name] = objectSchema(descriptor)
        }

        return buildJsonObject { put("\$ref", "#/components/schemas/$name") }
    }

    private fun objectSchema(
        descriptor: SerialDescriptor,
    ): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            repeat(descriptor.elementsCount) {
                put(descriptor.getElementName(it), schemaOf(descriptor.getElementDescriptor(it)))
            }
        }

        val required = (0 until descriptor.elementsCount).filterNot(descriptor::isElementOptional)
        if (required.isNotEmpty()) {
            putJsonArray("required") { required.forEach { add(descriptor.getElementName(it)) } }
        }
    }

    private fun type(
        name: String,
    ): JsonObject = buildJsonObject { put("type", name) }

    /** A reference cannot carry other keywords, so it is wrapped. */
    private fun nullable(
        schema: JsonObject,
    ): JsonObject = if ("\$ref" in schema) {
        buildJsonObject {
            put("type", "object")
            put("nullable", true)
            put("allOf", buildJsonArray { add(schema) })
        }
    } else {
        JsonObject(schema + ("nullable" to JsonPrimitive(true)))
    }
}

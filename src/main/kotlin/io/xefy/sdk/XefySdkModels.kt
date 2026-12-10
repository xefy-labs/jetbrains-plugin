package io.xefy.sdk

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

const val XEFY_IDE_PROTOCOL_VERSION = 1

class XefyProtocolException(message: String) : RuntimeException(message)

data class XefyIdeInfo(
    val protocol: Int,
    val version: String,
    val sdkPath: String,
    val features: List<String>,
)

data class XefyConfigSetting(
    val name: String,
    val type: String,
    val required: Boolean,
    val defaultValue: String?,
    val allowedValues: List<String>,
    val description: String,
)

data class XefyConfigCall(
    val name: String,
    val argTypes: List<String>,
    val hasBlock: Boolean,
    val description: String,
)

data class XefyConfigBlock(
    val name: String,
    val required: Boolean,
    val repeatable: Boolean,
    val description: String,
    val settings: List<XefyConfigSetting>,
    val calls: List<XefyConfigCall>,
    val blocks: List<XefyConfigBlock>,
)

data class XefyConfigSchema(
    val protocol: Int,
    val files: List<String>,
    val blocks: List<XefyConfigBlock>,
) {
    fun findBlock(name: String): XefyConfigBlock? = blocks.firstOrNull { it.name == name }

    fun findBlockPath(path: List<String>): XefyConfigBlock? {
        if (path.isEmpty()) return null
        var cur: XefyConfigBlock? = blocks.firstOrNull { it.name == path[0] } ?: return null
        for (i in 1 until path.size) {
            cur = cur?.blocks?.firstOrNull { it.name == path[i] } ?: return null
        }
        return cur
    }
}

data class XefyVariant(
    val name: String,
    val category: String,
    val minWidth: Int,
    val description: String,
)

data class XefyThemeColor(
    val name: String,
    val light: String,
    val dark: String,
)

data class XefyThemeSpec(
    val preset: String,
    val spacingUnit: Int,
    val colors: List<XefyThemeColor>,
)

data class XefyUtility(
    val name: String,
    val kind: String,
    val valueKind: String,
    val values: List<String>,
    val arbitrary: Boolean,
    val slash: Boolean,
    val negative: Boolean,
    val sets: String,
    val appliesTo: List<String>,
)

data class XefyVocabulary(
    val protocol: Int,
    val composables: List<String>,
    val variants: List<XefyVariant>,
    val scales: Map<String, List<String>>,
    val theme: XefyThemeSpec,
    val utilities: List<XefyUtility>,
) {
    fun findColor(name: String): XefyThemeColor? = theme.colors.firstOrNull { it.name == name }
    fun findVariant(name: String): XefyVariant? = variants.firstOrNull { it.name == name }
    fun findUtility(name: String): XefyUtility? = utilities.firstOrNull { it.name == name }
}

data class XefyTextRange(
    val startLine: Int,
    val startColumn: Int,
    val endLine: Int,
    val endColumn: Int,
)

data class XefyDiagnostic(
    val file: String,
    val range: XefyTextRange,
    val severity: String,
    val code: String,
    val message: String,
    val replacement: String?,
)

data class XefyClassLiteral(
    val file: String,
    val range: XefyTextRange,
    val composable: String,
    val value: String,
)

data class XefyCheckReport(
    val protocol: Int,
    val diagnostics: List<XefyDiagnostic>,
    val classLiterals: List<XefyClassLiteral>,
)

data class XefyAssetEntry(
    val key: String,
    val kind: String,
    val file: String,
    val line: Int,
)

data class XefyStringEntry(
    val key: String,
    val value: String,
    val locale: String,
    val file: String,
    val line: Int,
)

data class XefyAssetsReport(
    val protocol: Int,
    val assets: List<XefyAssetEntry>,
    val strings: List<XefyStringEntry>,
)

object XefyJsonParser {

    fun parseInfo(json: String): XefyIdeInfo {
        val obj = parseRoot(json)
        return XefyIdeInfo(
            protocol = obj.int("protocol"),
            version = obj.str("version"),
            sdkPath = obj.str("sdkPath"),
            features = obj.strList("features"),
        )
    }

    fun parseSchema(json: String): XefyConfigSchema {
        val obj = parseRoot(json)
        return XefyConfigSchema(
            protocol = obj.int("protocol"),
            files = obj.strList("files"),
            blocks = obj.arr("blocks").mapNotNull { it.asJsonObjectOrNull()?.let(::parseBlock) },
        )
    }

    private fun parseBlock(obj: JsonObject): XefyConfigBlock {
        return XefyConfigBlock(
            name = obj.str("name"),
            required = obj.bool("required"),
            repeatable = obj.bool("repeatable"),
            description = obj.str("description"),
            settings = obj.arr("settings").mapNotNull { s ->
                s.asJsonObjectOrNull()?.let {
                    XefyConfigSetting(
                        name = it.str("name"),
                        type = it.str("type"),
                        required = it.bool("required"),
                        defaultValue = it.nullableStr("default"),
                        allowedValues = it.strList("allowedValues"),
                        description = it.str("description"),
                    )
                }
            },
            calls = obj.arr("calls").mapNotNull { c ->
                c.asJsonObjectOrNull()?.let {
                    XefyConfigCall(
                        name = it.str("name"),
                        argTypes = it.strList("argTypes"),
                        hasBlock = it.bool("hasBlock"),
                        description = it.str("description"),
                    )
                }
            },
            blocks = obj.arr("blocks").mapNotNull { it.asJsonObjectOrNull()?.let(::parseBlock) },
        )
    }

    fun parseVocabulary(json: String): XefyVocabulary {
        val obj = parseRoot(json)
        val scalesObj = obj.getAsJsonObject("scales") ?: JsonObject()
        val scales = LinkedHashMap<String, List<String>>()
        for (entry in scalesObj.entrySet()) {
            scales[entry.key] = entry.value.asJsonArray.map { it.asString }
        }
        val themeObj = obj.getAsJsonObject("theme") ?: JsonObject()
        val theme = XefyThemeSpec(
            preset = themeObj.str("preset"),
            spacingUnit = themeObj.int("spacingUnit", 4),
            colors = themeObj.arr("colors").mapNotNull { c ->
                c.asJsonObjectOrNull()?.let {
                    XefyThemeColor(it.str("name"), it.str("light"), it.str("dark"))
                }
            },
        )
        return XefyVocabulary(
            protocol = obj.int("protocol"),
            composables = obj.strList("composables"),
            variants = obj.arr("variants").mapNotNull { v ->
                v.asJsonObjectOrNull()?.let {
                    XefyVariant(it.str("name"), it.str("category"), it.int("minWidth"), it.str("description"))
                }
            },
            scales = scales,
            theme = theme,
            utilities = obj.arr("utilities").mapNotNull { u ->
                u.asJsonObjectOrNull()?.let {
                    XefyUtility(
                        name = it.str("name"),
                        kind = it.str("kind"),
                        valueKind = it.str("valueKind"),
                        values = it.strList("values"),
                        arbitrary = it.bool("arbitrary"),
                        slash = it.bool("slash"),
                        negative = it.bool("negative"),
                        sets = it.str("sets"),
                        appliesTo = it.strList("appliesTo"),
                    )
                }
            },
        )
    }

    fun parseCheckReport(json: String): XefyCheckReport {
        val obj = parseRoot(json)
        return XefyCheckReport(
            protocol = obj.int("protocol"),
            diagnostics = obj.arr("diagnostics").mapNotNull { d ->
                d.asJsonObjectOrNull()?.let {
                    XefyDiagnostic(
                        file = it.str("file"),
                        range = parseRange(it.getAsJsonObject("range")),
                        severity = it.str("severity"),
                        code = it.str("code"),
                        message = it.str("message"),
                        replacement = it.nullableStr("replacement"),
                    )
                }
            },
            classLiterals = obj.arr("classLiterals").mapNotNull { c ->
                c.asJsonObjectOrNull()?.let {
                    XefyClassLiteral(
                        file = it.str("file"),
                        range = parseRange(it.getAsJsonObject("range")),
                        composable = it.str("composable"),
                        value = it.str("value"),
                    )
                }
            },
        )
    }

    fun parseAssetsReport(json: String): XefyAssetsReport {
        val obj = parseRoot(json)
        return XefyAssetsReport(
            protocol = obj.int("protocol"),
            assets = obj.arr("assets").mapNotNull { a ->
                a.asJsonObjectOrNull()?.let {
                    XefyAssetEntry(it.str("key"), it.str("kind"), it.str("file"), it.int("line", 1))
                }
            },
            strings = obj.arr("strings").mapNotNull { s ->
                s.asJsonObjectOrNull()?.let {
                    XefyStringEntry(it.str("key"), it.str("value"), it.str("locale"), it.str("file"), it.int("line", 1))
                }
            },
        )
    }

    private fun parseRange(obj: JsonObject?): XefyTextRange {
        if (obj == null) return XefyTextRange(1, 1, 1, 1)
        return XefyTextRange(
            startLine = obj.int("startLine", 1),
            startColumn = obj.int("startColumn", 1),
            endLine = obj.int("endLine", 1),
            endColumn = obj.int("endColumn", 1),
        )
    }

    private fun parseRoot(json: String): JsonObject {
        val el = JsonParser.parseString(json)
        val obj = el.asJsonObject
        val protocol = obj.int("protocol", -1)
        if (protocol < 1 || protocol > XEFY_IDE_PROTOCOL_VERSION) {
            throw XefyProtocolException(
                "Unsupported Xefy IDE protocol version $protocol (expected 1)"
            )
        }
        return obj
    }

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString ?: ""

    private fun JsonObject.nullableStr(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.asString

    private fun JsonObject.int(key: String, default: Int = 0): Int =
        get(key)?.takeIf { !it.isJsonNull }?.asInt ?: default

    private fun JsonObject.bool(key: String): Boolean =
        get(key)?.takeIf { !it.isJsonNull }?.asBoolean ?: false

    private fun JsonObject.arr(key: String): JsonArray =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()

    private fun JsonObject.strList(key: String): List<String> =
        arr(key).mapNotNull { if (it.isJsonNull) null else it.asString }

    private fun com.google.gson.JsonElement.asJsonObjectOrNull(): JsonObject? =
        if (isJsonObject) asJsonObject else null
}

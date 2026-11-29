package com.foamplayer.plugins

/** A malformed or unsupported plugin package. The message is user-facing. */
class PluginException(message: String) : Exception(message)

/**
 * Parses and validates a `manifest.json`. The parser is deliberately strict
 * about the format's invariants (id, kind, asset paths) and deliberately
 * forgiving about everything else: unknown fields and unknown setting types
 * are ignored, numbers may be JSON numbers or strings.
 */
object PluginParser {
    private val IdPattern = Regex("[a-z0-9][a-z0-9._-]{0,63}")

    /** Fields that mark a file as a PWA manifest, not a look plugin. */
    private val PwaFields = listOf("start_url", "display", "short_name")

    fun parse(raw: String): PluginManifest {
        val root = runCatching { PluginJson.parseObject(raw) }
            .getOrElse { throw PluginException("manifest.json is not valid JSON") }

        PwaFields.firstOrNull { root.containsKey(it) }?.let {
            throw PluginException("This looks like a web app manifest, not a look plugin")
        }

        val apiVersion = PluginJson.int(root, "apiVersion") ?: 1
        val id = PluginJson.string(root, "id")?.trim().orEmpty()
        if (!IdPattern.matches(id)) {
            throw PluginException("Invalid plugin id: '$id'")
        }

        val name = PluginJson.string(root, "name")?.trim().orEmpty()
        if (name.isEmpty()) throw PluginException("The manifest has no name")
        val version = PluginJson.string(root, "version")?.trim().orEmpty()
        if (version.isEmpty()) throw PluginException("The manifest has no version")

        val kind = PluginKind.fromWire(PluginJson.string(root, "kind"))
        if (kind == PluginKind.UNKNOWN) {
            throw PluginException("Unknown plugin kind '${PluginJson.string(root, "kind").orEmpty()}'")
        }
        if (!kind.shipped) {
            throw PluginException("${kind.label} plugins are not supported by this app version yet")
        }

        val icon = PluginJson.string(root, "icon")?.let(::normalizeOrThrow)
        val banner = PluginJson.string(root, "banner")?.let(::normalizeOrThrow)
        val gallery = (root["gallery"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { element -> PluginJson.primitiveString(element) }
            ?.map(::normalizeOrThrow)
            .orEmpty()
            .distinct()
        val shader = PluginJson.string(root, "shader")?.let(::normalizeOrThrow)
        val bubbleShader = PluginJson.string(root, "bubbleShader")?.let(::normalizeOrThrow)

        val settings = (root["settings"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { element -> parseSetting(element as? kotlinx.serialization.json.JsonObject) }
            .orEmpty()
            .distinctBy { it.key }

        val icons = parseNestedStringMap(root, "icons")
            .mapValues { (_, roles) -> roles.mapValues { (_, path) -> normalizeOrThrow(path) } }
        val fontAssets = parseStringMap(root, "assets")
            .mapValues { (_, path) -> normalizeOrThrow(path) }
        val weights = parseStringMap(root, "weights")
            .mapValues { (_, path) -> normalizeOrThrow(path) }
        val bundles = parseNestedStringMap(root, "bundles")
            .mapValues { (_, fonts) -> fonts.mapValues { (_, path) -> normalizeOrThrow(path) } }

        if (kind == PluginKind.ICONS && icons.isEmpty()) {
            throw PluginException("An icon plugin must declare at least one icon variant")
        }
        if (kind == PluginKind.FONT && fontAssets["regular"] == null) {
            throw PluginException("A font plugin must declare a regular font file")
        }
        if (kind == PluginKind.FONT_BUNDLE && bundles.values.none { it.containsKey("regular") }) {
            throw PluginException("A font bundle must declare a regular font file for at least one font")
        }
        if (kind == PluginKind.NAVBAR && shader == null) {
            throw PluginException("A navigation bar plugin must declare a shader file")
        }

        return PluginManifest(
            apiVersion = apiVersion,
            id = id,
            name = name,
            version = version,
            author = PluginJson.string(root, "author")?.trim().orEmpty(),
            description = PluginJson.string(root, "description")?.trim().orEmpty(),
            icon = icon,
            banner = banner,
            gallery = gallery,
            shader = shader,
            bubbleShader = bubbleShader,
            kind = kind,
            settings = settings,
            icons = icons,
            fontAssets = fontAssets,
            weights = weights,
            bundles = bundles,
            license = PluginJson.string(root, "license")?.trim()?.takeIf { it.isNotEmpty() },
            licenseUrl = PluginJson.string(root, "licenseUrl")?.trim()?.takeIf { it.isNotEmpty() },
            raw = raw
        )
    }

    fun parse(raw: ByteArray): PluginManifest =
        parse(raw.toString(Charsets.UTF_8))

    private fun parseSetting(obj: kotlinx.serialization.json.JsonObject?): PluginSetting? {
        if (obj == null) return null
        val key = PluginJson.string(obj, "key")?.trim().orEmpty()
        if (key.isEmpty()) return null
        val type = PluginSettingType.fromWire(PluginJson.string(obj, "type"))
        if (type == PluginSettingType.UNKNOWN) return null
        val label = PluginJson.string(obj, "label")?.trim()?.takeIf { it.isNotEmpty() } ?: key
        val options = (obj["options"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { rawOption ->
                val option = rawOption as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val value = PluginJson.string(option, "value") ?: return@mapNotNull null
                PluginSettingOption(
                    value = value,
                    label = PluginJson.string(option, "label") ?: value,
                    description = PluginJson.string(option, "description")
                )
            }
            .orEmpty()
        return PluginSetting(
            key = key,
            label = label,
            type = type,
            defaultValue = PluginJson.primitiveString(obj["default"]),
            options = options,
            description = PluginJson.string(obj, "description"),
            min = PluginJson.float(obj, "min"),
            max = PluginJson.float(obj, "max"),
            step = PluginJson.float(obj, "step")
        )
    }

    private fun parseStringMap(
        root: kotlinx.serialization.json.JsonObject,
        name: String
    ): Map<String, String> {
        val obj = root[name] as? kotlinx.serialization.json.JsonObject ?: return emptyMap()
        return obj.mapNotNull { (key, value) ->
            val text = PluginJson.primitiveString(value) ?: return@mapNotNull null
            key to text
        }.toMap()
    }

    private fun parseNestedStringMap(
        root: kotlinx.serialization.json.JsonObject,
        name: String
    ): Map<String, Map<String, String>> {
        val obj = root[name] as? kotlinx.serialization.json.JsonObject ?: return emptyMap()
        return obj.mapNotNull { (variant, value) ->
            val roles = value as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val parsed = roles.mapNotNull { (role, path) ->
                val text = PluginJson.primitiveString(path) ?: return@mapNotNull null
                role to text
            }.toMap()
            if (parsed.isEmpty()) null else variant to parsed
        }.toMap()
    }

    private fun normalizeOrThrow(path: String): String =
        PluginPaths.normalize(path) ?: throw PluginException("Invalid asset path '$path'")
}

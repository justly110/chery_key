package io.github.cherykey

import cn.wfsever.chery.blekey.AccountIdentityContext
import cn.wfsever.chery.blekey.protocol.VehicleMetadata
import cn.wfsever.chery.blekey.protocol.VehicleTarget
import cn.wfsever.chery.blekey.storage.VerifiedSessionMaterial
import org.json.JSONObject

class KeyJsonException(message: String) : Exception(message)

/**
 * 解析 hook 导出的 chery_key.json。
 * 该文件是 CheryBleKeyClient.connect 入参快照，包含已解包的 rootKey + authorizationPayload。
 * 绝不把任何字段值放进异常或日志。
 */
class KeyData private constructor(
    val vin: String,
    val advertisedName: String,
    val pairCodeType: Int,
    val phone: String,
    val deviceId: String,
    val dtspUserId: String,
    val role: Int,
    private val fingerprint: String,
    private val rootKey: ByteArray,
    private val authorizationPayload: ByteArray,
    val target: VehicleTarget,
    val identity: AccountIdentityContext?
) {
    fun newMaterial(): VerifiedSessionMaterial =
        VerifiedSessionMaterial(vin, phone, fingerprint, deviceId, rootKey.clone(), authorizationPayload.clone())

    fun destroy() {
        rootKey.fill(0)
        authorizationPayload.fill(0)
    }

    /** 只展示脱敏摘要，不包含 rootKey、authorizationPayload、手机号、设备号。 */
    fun summary(): String = "VIN ····${vin.takeLast(4)} · $advertisedName"

    companion object {
        private val VIN = Regex("[A-HJ-NPR-Z0-9]{17}")
        private val PHONE = Regex("[0-9]{11}")
        private val IDENTITY = Regex("[A-Za-z0-9_.-]{1,120}")
        private val FINGERPRINT = Regex("[0-9a-fA-F]{64}")
        private const val MAX_FILE_CHARS = 65_536

        fun parse(text: String): KeyData {
            if (text.isEmpty() || text.length > MAX_FILE_CHARS) throw KeyJsonException("文件为空或过大")
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                throw KeyJsonException("不是有效的 JSON")
            }
            if (json.optInt("version", -1) != 1) throw KeyJsonException("不支持的 version")
            val vin = requiredString(json, "vin")
            if (!VIN.matches(vin)) throw KeyJsonException("VIN 格式无效")
            val rawBleId = requiredString(json, "rawBleId")
            val advertisedName = requiredString(json, "advertisedName")
            val pairCodeType = json.optInt("pairCodeType", 0)
            if (pairCodeType != 1 && pairCodeType != 2) throw KeyJsonException("pairCodeType 必须是 1 或 2")
            val phone = requiredString(json, "phone")
            if (!PHONE.matches(phone)) throw KeyJsonException("phone 必须是 11 位手机号")
            val deviceId = requiredString(json, "deviceId")
            if (!IDENTITY.matches(deviceId)) throw KeyJsonException("deviceId 格式无效")
            val dtspUserId = json.optString("dtspUserId", "")
            if (dtspUserId.isNotEmpty() && !IDENTITY.matches(dtspUserId)) {
                throw KeyJsonException("dtspUserId 格式无效")
            }
            val role = json.optInt("role", 0)
            if (role !in 0..1) throw KeyJsonException("role 必须是 0 或 1")
            val fingerprint = requiredString(json, "fingerprint").lowercase()
            if (!FINGERPRINT.matches(fingerprint)) throw KeyJsonException("fingerprint 必须是 64 位十六进制")

            val rootKey = decodeHex(requiredString(json, "rootKey"), 64, "rootKey")
            if (rootKey.size != 16 && rootKey.size != 32) {
                rootKey.fill(0)
                throw KeyJsonException("rootKey 长度必须是 16 或 32 字节")
            }
            val authorizationPayload = try {
                decodeHex(requiredString(json, "authorizationPayload"), 1016, "authorizationPayload")
            } catch (e: KeyJsonException) {
                rootKey.fill(0)
                throw e
            }
            if (authorizationPayload.isEmpty() || authorizationPayload.size > 508) {
                rootKey.fill(0)
                authorizationPayload.fill(0)
                throw KeyJsonException("authorizationPayload 长度必须在 1 到 508 字节之间")
            }

            val metadataJson = json.optJSONObject("metadata")
            if (metadataJson == null) {
                rootKey.fill(0)
                authorizationPayload.fill(0)
                throw KeyJsonException("缺少 metadata")
            }
            val metadata = VehicleMetadata(
                modelCode = optionalString(metadataJson, "modelCode"),
                dkType = optionalMetaInt(metadataJson, "dkType"),
                prefix = optionalString(metadataJson, "prefix"),
                nameType = optionalMetaInt(metadataJson, "nameType"),
                locationType = optionalMetaInt(metadataJson, "locationType"),
                advertisingType = optionalMetaInt(metadataJson, "advertisingType"),
                pairCodeType = optionalMetaInt(metadataJson, "pairCodeType")
            )
            if (metadata.pairCodeType != null && metadata.pairCodeType != pairCodeType) {
                rootKey.fill(0)
                authorizationPayload.fill(0)
                throw KeyJsonException("metadata.pairCodeType 与顶层 pairCodeType 冲突")
            }

            val target = try {
                VehicleTarget.fromVerifiedVehicleList(vin, rawBleId, metadata, pairCodeType)
            } catch (e: Exception) {
                rootKey.fill(0)
                authorizationPayload.fill(0)
                throw KeyJsonException("车辆目标校验失败：${e.message ?: "参数无效"}")
            }
            if (!advertisedName.equals(target.advertisedName, ignoreCase = true)) {
                rootKey.fill(0)
                authorizationPayload.fill(0)
                throw KeyJsonException("advertisedName 与 rawBleId 不匹配")
            }
            val identity = if (dtspUserId.isNotEmpty()) {
                try {
                    AccountIdentityContext(vin, phone, dtspUserId, deviceId, role)
                } catch (e: Exception) {
                    rootKey.fill(0)
                    authorizationPayload.fill(0)
                    throw KeyJsonException("身份参数无效：${e.message ?: "参数无效"}")
                }
            } else null

            return KeyData(
                vin = vin,
                advertisedName = target.advertisedName,
                pairCodeType = pairCodeType,
                phone = phone,
                deviceId = deviceId,
                dtspUserId = dtspUserId,
                role = role,
                fingerprint = fingerprint,
                rootKey = rootKey,
                authorizationPayload = authorizationPayload,
                target = target,
                identity = identity
            )
        }

        private fun requiredString(json: JSONObject, key: String): String {
            if (!json.has(key) || json.isNull(key)) throw KeyJsonException("缺少字段 $key")
            val value = json.opt(key)
            if (value !is String || value.isEmpty()) throw KeyJsonException("字段 $key 必须是非空字符串")
            return value
        }

        private fun optionalString(json: JSONObject, key: String): String? {
            if (!json.has(key) || json.isNull(key)) return null
            val value = json.optString(key, "")
            return value.ifEmpty { null }
        }

        /** hook 的 asInt 会把缺失的 Int? 写成 0；这些字段的合法值均不为 0，因此 0 还原为 null。 */
        private fun optionalMetaInt(json: JSONObject, key: String): Int? {
            if (!json.has(key) || json.isNull(key)) return null
            val value = json.optInt(key, 0)
            return if (value == 0) null else value
        }

        private fun decodeHex(value: String, maxChars: Int, field: String): ByteArray {
            if (value.length % 2 != 0 || value.length > maxChars) {
                throw KeyJsonException("$field 十六进制长度无效")
            }
            val bytes = ByteArray(value.length / 2)
            for (i in bytes.indices) {
                val hi = hexDigit(value[i * 2])
                val lo = hexDigit(value[i * 2 + 1])
                if (hi < 0 || lo < 0) throw KeyJsonException("$field 含非十六进制字符")
                bytes[i] = ((hi shl 4) or lo).toByte()
            }
            return bytes
        }

        private fun hexDigit(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }
    }
}

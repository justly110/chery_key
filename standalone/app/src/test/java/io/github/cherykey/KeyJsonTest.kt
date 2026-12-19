package io.github.cherykey

import cn.wfsever.chery.blekey.protocol.VehicleTarget
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class KeyJsonTest {
    private val vin = "LVVDB11B0ND123456"
    private val raw = "AA:BB:CC:DD:EE:FF"
    private val deviceId = "123e4567-e89b-12d3-a456-426614174000"

    private fun baseJson(): JSONObject {
        val metadata = JSONObject()
            .put("modelCode", "M1E")
            .put("dkType", 1)
            .put("prefix", "CHR")
            .put("nameType", 2)
            .put("locationType", 1)
            .put("advertisingType", 1)
            .put("pairCodeType", 2)
        return JSONObject()
            .put("version", 1)
            .put("capturedAt", 123L)
            .put("vin", vin)
            .put("rawBleId", raw)
            .put("advertisedName", VehicleTarget.deriveAdvertisedName(raw))
            .put("pairCodeType", 2)
            .put("phone", "13800138000")
            .put("dtspUserId", "user-1")
            .put("deviceId", deviceId)
            .put("role", 1)
            .put("fingerprint", "a".repeat(64))
            .put("rootKey", "00112233445566778899aabbccddeeff")
            .put("authorizationPayload", "01020304")
            .put("metadata", metadata)
    }

    @Test
    fun parsesCapturedJsonIntoConnectableMaterial() {
        val data = KeyData.parse(baseJson().toString())
        assertEquals(vin, data.vin)
        assertEquals(VehicleTarget.deriveAdvertisedName(raw), data.advertisedName)
        assertEquals(2, data.pairCodeType)
        assertNotNull(data.identity)
        val material = data.newMaterial()
        assertEquals(vin, material.vin)
        assertEquals("13800138000", material.accountPhone)
        assertEquals(deviceId, material.targetDeviceId)
        assertEquals("a".repeat(64), material.targetFingerprint)
        assertArrayEquals(
            byteArrayOf(0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte(), 0x99.toByte(), 0xaa.toByte(), 0xbb.toByte(), 0xcc.toByte(), 0xdd.toByte(), 0xee.toByte(), 0xff.toByte()),
            material.rootKey
        )
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), material.authorizationPayload)
        material.destroy()
        data.destroy()
    }

    @Test
    fun hookSentinelZeroPairCodeTypeBecomesNull() {
        val json = baseJson()
        json.getJSONObject("metadata").put("pairCodeType", 0)
        val data = KeyData.parse(json.toString())
        assertNull(data.target.metadata.pairCodeType)
        data.destroy()
    }

    @Test
    fun legacyPresetMetadataIsAccepted() {
        val json = baseJson()
        json.put("pairCodeType", 1)
        val metadata = json.getJSONObject("metadata")
        metadata.put("nameType", 1)
        metadata.put("pairCodeType", 1)
        val data = KeyData.parse(json.toString())
        assertEquals("chery-m1e-android309-v1", data.target.metadata.legacyPreset)
        data.destroy()
    }

    @Test
    fun rejectsConflictingPairCodeType() {
        val json = baseJson()
        json.getJSONObject("metadata").put("pairCodeType", 1)
        assertThrows(KeyJsonException::class.java) { KeyData.parse(json.toString()) }
    }

    @Test
    fun rejectsAdvertisedNameMismatch() {
        val json = baseJson().put("advertisedName", "CHR000000")
        assertThrows(KeyJsonException::class.java) { KeyData.parse(json.toString()) }
    }

    @Test
    fun rejectsUnsupportedRootKeyLength() {
        val json = baseJson().put("rootKey", "00112233")
        assertThrows(KeyJsonException::class.java) { KeyData.parse(json.toString()) }
    }

    @Test
    fun rejectsNonHexRootKey() {
        val json = baseJson().put("rootKey", "zz112233445566778899aabbccddeeff")
        assertThrows(KeyJsonException::class.java) { KeyData.parse(json.toString()) }
    }

    @Test
    fun missingDtspUserIdYieldsSessionOnlyMaterial() {
        val json = baseJson().put("dtspUserId", "")
        val data = KeyData.parse(json.toString())
        assertNull(data.identity)
        val material = data.newMaterial()
        assertEquals(deviceId, material.targetDeviceId)
        material.destroy()
        data.destroy()
    }

    @Test
    fun rejectsInvalidIdentityFields() {
        assertThrows(KeyJsonException::class.java) {
            KeyData.parse(baseJson().put("role", 2).toString())
        }
        assertThrows(KeyJsonException::class.java) {
            KeyData.parse(baseJson().put("phone", "123").toString())
        }
        assertThrows(KeyJsonException::class.java) {
            KeyData.parse(baseJson().put("fingerprint", "xyz").toString())
        }
        assertThrows(KeyJsonException::class.java) {
            KeyData.parse(baseJson().put("dtspUserId", "bad id!").toString())
        }
    }

    @Test
    fun rejectsUnsupportedVersionOrUnknownNameType() {
        assertThrows(KeyJsonException::class.java) {
            KeyData.parse(baseJson().put("version", 2).toString())
        }
        val json = baseJson()
        json.getJSONObject("metadata").put("nameType", 3)
        assertThrows(KeyJsonException::class.java) { KeyData.parse(json.toString()) }
    }
}

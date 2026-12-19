package cn.wfsever.chery.blekey.storage

/** Fresh session data only. Bytes are defensive copies; callers must clear temporary root bytes. */
class VerifiedSessionMaterial internal constructor(
    val vin: String, val accountPhone: String, val targetFingerprint: String, val targetDeviceId: String,
    rootKey: ByteArray, authorizationPayload: ByteArray
) {
    private val root = rootKey.clone()
    private val authorization = authorizationPayload.clone()
    @Volatile private var destroyed = false
    val rootKey: ByteArray get() { check(!destroyed) { "Session material destroyed" }; return root.clone() }
    val authorizationPayload: ByteArray get() { check(!destroyed) { "Session material destroyed" }; return authorization.clone() }
    fun destroy() { destroyed = true; root.fill(0); authorization.fill(0) }
    override fun toString() = "VerifiedSessionMaterial([redacted])"
}

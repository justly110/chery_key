package cn.wfsever.chery.blekey.provisioning

/** Caller-enforced entitlement. This standalone app allows local operations on imported material. */
fun interface AuthorizationGate {
    fun requireAccess(operation: String, vin: String?)
}

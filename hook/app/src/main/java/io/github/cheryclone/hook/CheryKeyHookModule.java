package io.github.cheryclone.hook;

import android.content.Context;
import android.os.Environment;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * LSPosed / libxposed API 102 module.
 * Hooks CheryBleKeyClient.connect(...) inside cn.wfsever.cherycontrol and dumps the
 * already-unwrapped session material (rootKey + authorizationPayload) plus target metadata.
 */
public final class CheryKeyHookModule extends XposedModule {
    private static final String TAG = "CheryKeyHook";
    private static final String TARGET_PACKAGE = "cn.wfsever.cherycontrol";
    private static final String FILE_NAME = "chery_key.json";

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log(Log.INFO, TAG, "loaded in process " + param.getProcessName());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET_PACKAGE.equals(param.getPackageName())) return;
        final ClassLoader cl = param.getClassLoader();
        try {
            Class<?> clientClass = Class.forName("cn.wfsever.chery.blekey.CheryBleKeyClient", false, cl);
            Method connect = null;
            for (Method m : clientClass.getDeclaredMethods()) {
                if (!"connect".equals(m.getName())) continue;
                Class<?>[] types = m.getParameterTypes();
                if (types.length == 4 && types[0].getName().endsWith("VehicleTarget")) {
                    connect = m;
                    break;
                }
            }
            if (connect == null) {
                log(Log.ERROR, TAG, "connect method not found in " + clientClass);
                return;
            }
            try {
                deoptimize(connect);
            } catch (Throwable ignored) {
                // Best effort: avoids inline issues on some ART versions.
            }
            hook(connect)
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .intercept(chain -> {
                        try {
                            capture(chain.getArg(0), chain.getArg(1), chain.getArg(2), chain.getThisObject());
                        } catch (Throwable t) {
                            log(Log.ERROR, TAG, "capture failed: " + t, t);
                        }
                        return chain.proceed();
                    });
            log(Log.INFO, TAG, "hooked " + connect);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook install failed", t);
        }
    }

    private void capture(Object target, Object material, Object identity, Object client) throws Exception {
        if (target == null || material == null) return;

        String vin = asString(call(target, "getVin"));
        String rawBleId = asString(call(target, "getRawIdentifier"));
        String advertisedName = asString(call(target, "getAdvertisedName"));
        int pairCodeType = asInt(call(target, "getPairCodeType"));
        Object metadata = call(target, "getMetadata");

        byte[] rootKey = (byte[]) call(material, "getRootKey");
        byte[] authorizationPayload = (byte[]) call(material, "getAuthorizationPayload");
        if (rootKey == null || authorizationPayload == null) return;

        String phone = asString(call(material, "getAccountPhone"));
        String targetDeviceId = asString(call(material, "getTargetDeviceId"));
        String fingerprint = asString(call(material, "getTargetFingerprint"));

        String dtspUserId = "";
        String deviceId = targetDeviceId;
        int role = 0;
        if (identity != null) {
            dtspUserId = asString(call(identity, "getDtspUserId"));
            String identityDeviceId = asString(call(identity, "getDeviceId"));
            if (!identityDeviceId.isEmpty()) deviceId = identityDeviceId;
            role = asInt(call(identity, "getRole"));
        }

        JSONObject json = new JSONObject();
        json.put("version", 1);
        json.put("capturedAt", System.currentTimeMillis());
        json.put("vin", vin);
        json.put("rawBleId", rawBleId);
        json.put("advertisedName", advertisedName);
        json.put("pairCodeType", pairCodeType);
        json.put("phone", phone);
        json.put("dtspUserId", dtspUserId);
        json.put("deviceId", deviceId);
        json.put("role", role);
        json.put("fingerprint", fingerprint);
        json.put("rootKey", hex(rootKey));
        json.put("authorizationPayload", hex(authorizationPayload));

        if (metadata != null) {
            JSONObject m = new JSONObject();
            m.put("modelCode", asString(call(metadata, "getModelCode")));
            m.put("dkType", asInt(call(metadata, "getDkType")));
            m.put("prefix", asString(call(metadata, "getPrefix")));
            m.put("nameType", asInt(call(metadata, "getNameType")));
            m.put("locationType", asInt(call(metadata, "getLocationType")));
            m.put("advertisingType", asInt(call(metadata, "getAdvertisingType")));
            m.put("pairCodeType", asInt(call(metadata, "getPairCodeType")));
            json.put("metadata", m);
        }

        String text = json.toString(2);
        Context ctx = findContext(client);
        StringBuilder written = new StringBuilder();
        if (ctx != null) {
            File internal = new File(ctx.getFilesDir(), FILE_NAME);
            if (writeFile(internal, text)) {
                internal.setReadable(true, false);
                written.append(internal.getAbsolutePath());
            }
            try {
                File externalDir = ctx.getExternalFilesDir(null);
                if (externalDir != null) {
                    File external = new File(externalDir, FILE_NAME);
                    if (writeFile(external, text)) {
                        external.setReadable(true, false);
                        if (written.length() > 0) written.append(", ");
                        written.append(external.getAbsolutePath());
                    }
                }
            } catch (Throwable ignored) {
            }
        } else {
            File fallback = new File("/data/user/0/" + TARGET_PACKAGE + "/files/" + FILE_NAME);
            if (writeFile(fallback, text)) written.append(fallback.getAbsolutePath());
        }
        if (written.length() == 0) {
            File fallback = new File(Environment.getExternalStorageDirectory(),
                    "Android/data/" + TARGET_PACKAGE + "/files/" + FILE_NAME);
            if (writeFile(fallback, text)) written.append(fallback.getAbsolutePath());
        }

        log(Log.INFO, TAG, "captured vin=" + vin
                + " rootKeyBytes=" + rootKey.length
                + " authBytes=" + authorizationPayload.length
                + " -> " + written);
    }

    private static Context findContext(Object client) {
        if (client == null) return null;
        for (Class<?> c = client.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Context.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        Object value = f.get(client);
                        if (value instanceof Context) return (Context) value;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static Object call(Object obj, String methodName) throws Exception {
        Method m = obj.getClass().getMethod(methodName);
        m.setAccessible(true);
        return m.invoke(obj);
    }

    private static String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static int asInt(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private static boolean writeFile(File file, String text) {
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return false;
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            File tmp = new File(dir, file.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
                out.flush();
            }
            if (file.exists() && !file.delete()) {
                // Rename may still overwrite on some filesystems; fall through.
            }
            if (!tmp.renameTo(file)) {
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                    out.flush();
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            return file.exists() && file.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String hex(byte[] data) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int v = data[i] & 0xff;
            out[i * 2] = digits[v >>> 4];
            out[i * 2 + 1] = digits[v & 0x0f];
        }
        return new String(out);
    }
}

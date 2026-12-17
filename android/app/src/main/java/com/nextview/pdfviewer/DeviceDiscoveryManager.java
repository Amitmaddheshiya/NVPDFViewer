package com.nextview.pdfviewer;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ext.SdkExtensions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.InetAddress;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Advertises this TV's CMS and keeps a short-lived registry of nearby TVs. */
final class DeviceDiscoveryManager {
    static final String SERVICE_TYPE = "_nvpdfviewer._tcp.";
    static final int PROTOCOL_VERSION = 1;
    private static final String PREFS = "cms_library";
    private static final String DEVICE_ID_KEY = "device_id";
    private static final class Device {
        final String id;
        final String name;
        final String address;
        final int port;
        final String appVersion;
        final int protocolVersion;
        Device(String id, String name, String address, int port, String appVersion, int protocolVersion) {
            this.id = id;
            this.name = name;
            this.address = address;
            this.port = port;
            this.appVersion = appVersion;
            this.protocolVersion = protocolVersion;
        }
    }

    private final Context context;
    private final NsdManager nsdManager;
    private final String deviceId;
    private final String deviceName;
    private final String appVersion;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Device> devices = new ConcurrentHashMap<>();
    private final Map<String, String> serviceIds = new ConcurrentHashMap<>();
    private volatile boolean discoveryRunning;
    private volatile String registrationName;
    private volatile int servicePort;
    private WifiManager.MulticastLock multicastLock;
    private NsdManager.RegistrationListener registrationListener;
    private NsdManager.DiscoveryListener discoveryListener;

    DeviceDiscoveryManager(Context source, String versionName) {
        context = source.getApplicationContext();
        appVersion = versionName == null ? "unknown" : versionName;
        SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String storedId = preferences.getString(DEVICE_ID_KEY, null);
        if (storedId == null || storedId.trim().isEmpty()) {
            storedId = UUID.randomUUID().toString();
            preferences.edit().putString(DEVICE_ID_KEY, storedId).apply();
        }
        deviceId = storedId;
        String model = Build.MODEL == null ? "Android-TV" : Build.MODEL.trim().replaceAll("[^A-Za-z0-9._ -]", "");
        if (model.isEmpty()) model = "Android-TV";
        if (model.length() > 24) model = model.substring(0, 24);
        deviceName = model + "-" + deviceId.substring(0, 6).toUpperCase();
        nsdManager = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
    }

    synchronized void start(int port) {
        if (nsdManager == null) return;
        servicePort = port;
        acquireMulticastLockIfNeeded();
        if (registrationListener == null) advertise(port);
        if (discoveryListener == null && !discoveryRunning) discover();
    }

    String getDeviceId() { return deviceId; }

    JSONObject snapshot(int port) {
        JSONArray result = new JSONArray();
        JSONObject self = new JSONObject();
        try {
            self.put("id", deviceId);
            self.put("name", deviceName);
            self.put("address", "");
            self.put("port", port);
            self.put("appVersion", appVersion);
            self.put("protocolVersion", PROTOCOL_VERSION);
            self.put("self", true);
            self.put("online", true);
            result.put(self);

            for (Device device : devices.values()) {
                JSONObject item = new JSONObject();
                item.put("id", device.id);
                item.put("name", device.name);
                item.put("address", device.address);
                item.put("port", device.port);
                item.put("appVersion", device.appVersion);
                item.put("protocolVersion", device.protocolVersion);
                item.put("self", false);
                item.put("online", true);
                result.put(item);
            }
        } catch (Exception ignored) { }
        JSONObject response = new JSONObject();
        try {
            response.put("devices", result);
            response.put("discoveryAvailable", nsdManager != null && discoveryRunning && registrationListener != null);
            response.put("deviceId", deviceId);
        } catch (Exception ignored) { }
        return response;
    }

    private void advertise(int port) {
        try {
            NsdServiceInfo service = new NsdServiceInfo();
            service.setServiceName("NV-PDF-" + deviceId.substring(0, 8));
            service.setServiceType(SERVICE_TYPE);
            service.setPort(port);
            service.setAttribute("id", deviceId);
            service.setAttribute("name", deviceName);
            service.setAttribute("ver", appVersion.length() > 30 ? appVersion.substring(0, 30) : appVersion);
            service.setAttribute("proto", Integer.toString(PROTOCOL_VERSION));

            registrationListener = new NsdManager.RegistrationListener() {
                @Override public void onServiceRegistered(NsdServiceInfo info) { registrationName = info.getServiceName(); }
                @Override public void onRegistrationFailed(NsdServiceInfo info, int errorCode) {
                    registrationListener = null;
                    handler.postDelayed(() -> start(servicePort), 5000);
                }
                @Override public void onServiceUnregistered(NsdServiceInfo info) { registrationName = null; }
                @Override public void onUnregistrationFailed(NsdServiceInfo info, int errorCode) { registrationListener = null; }
            };
            nsdManager.registerService(service, NsdManager.PROTOCOL_DNS_SD, registrationListener);
        } catch (Exception ignored) { registrationListener = null; }
    }

    private void discover() {
        if (discoveryRunning) return;
        try {
            discoveryListener = new NsdManager.DiscoveryListener() {
                @Override public void onDiscoveryStarted(String serviceType) { discoveryRunning = true; }
                @Override public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                    discoveryRunning = false;
                    discoveryListener = null;
                    try { nsdManager.stopServiceDiscovery(this); } catch (Exception ignored) { }
                    handler.postDelayed(DeviceDiscoveryManager.this::startDiscoveryOnly, 5000);
                }
                @Override public void onStopDiscoveryFailed(String serviceType, int errorCode) {
                    try { nsdManager.stopServiceDiscovery(this); } catch (Exception ignored) { }
                    discoveryRunning = false;
                    discoveryListener = null;
                }
                @Override public void onDiscoveryStopped(String serviceType) { discoveryRunning = false; }
                @Override public void onServiceFound(NsdServiceInfo info) {
                    if (!SERVICE_TYPE.equals(info.getServiceType())) return;
                    resolve(info);
                }
                @Override public void onServiceLost(NsdServiceInfo info) {
                    String id = serviceIds.remove(info.getServiceName());
                // A TV can be announced on multiple interfaces. Keep it until
                // the final service record for its stable ID disappears.
                if (id != null && !serviceIds.containsValue(id)) devices.remove(id);
                }
            };
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener);
        } catch (Exception ignored) { discoveryListener = null; discoveryRunning = false; }
    }

    private synchronized void startDiscoveryOnly() {
        if (discoveryListener == null && !discoveryRunning) discover();
    }

    private void resolve(NsdServiceInfo service) {
        try {
            nsdManager.resolveService(service, new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo info, int errorCode) { }
                @Override public void onServiceResolved(NsdServiceInfo info) { addResolvedService(info); }
            });
        } catch (Exception ignored) { }
    }

    private void addResolvedService(NsdServiceInfo info) {
        try {
            Map<String, byte[]> attributes = info.getAttributes();
            String id = attribute(attributes, "id");
            String name = attribute(attributes, "name");
            String version = attribute(attributes, "ver");
            String protocol = attribute(attributes, "proto");
            if (id == null || deviceId.equals(id)) return;
            InetAddress host = info.getHost();
            if (host == null) return;
            String address = host.getHostAddress();
            // Link-local IPv6 requires an interface scope that browsers cannot route reliably.
            if (host.isLoopbackAddress() || host.isLinkLocalAddress() || address == null || address.contains("%")) return;
            int port = info.getPort();
            if (port < 1 || port > 65535) return;
            String safeName = name == null || name.trim().isEmpty() ? "NV PDF Viewer" : name;
            int protocolVersion;
            try { protocolVersion = Integer.parseInt(protocol); } catch (Exception ignored) { protocolVersion = 0; }
            devices.put(id, new Device(id, safeName, address, port, version == null ? "unknown" : version, protocolVersion));
            serviceIds.put(info.getServiceName(), id);
        } catch (Exception ignored) { }
    }

    private String attribute(Map<String, byte[]> attributes, String name) {
        if (attributes == null) return null;
        byte[] value = attributes.get(name);
        return value == null ? null : new String(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private void acquireMulticastLockIfNeeded() {
        boolean lockNeeded = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU;
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU) {
            lockNeeded = SdkExtensions.getExtensionVersion(Build.VERSION_CODES.TIRAMISU) < 7;
        }
        if (!lockNeeded || multicastLock != null) return;
        try {
            WifiManager wifi = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return;
            multicastLock = wifi.createMulticastLock("NVPDFViewer-Nsd");
            multicastLock.setReferenceCounted(false);
            multicastLock.acquire();
        } catch (Exception ignored) { multicastLock = null; }
    }
}

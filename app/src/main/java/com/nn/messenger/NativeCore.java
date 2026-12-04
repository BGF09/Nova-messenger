package com.nn.messenger;

/** JNI bridge to the C++17 application core. */
public final class NativeCore {
    private static final boolean LOADED;
    static {
        boolean loaded;
        try {
            System.loadLibrary("nncore");
            loaded = true;
        } catch (UnsatisfiedLinkError error) {
            loaded = false;
        }
        LOADED = loaded;
    }

    private NativeCore() {}

    private static native String nativeNormalizeUsername(String value);
    private static native boolean nativeIsUsernameValid(String value);
    private static native String nativeGetGiftCatalogJson();
    private static native String nativeGetCoreVersion();
    private static native String nativeWelcome(String name);

    public static boolean isLoaded() { return LOADED; }

    public static String normalizeUsername(String value) {
        if (LOADED) return nativeNormalizeUsername(value == null ? "" : value);
        return value == null ? "" : value.trim().replace("@", "").toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean isUsernameValid(String value) {
        String normalized = normalizeUsername(value);
        if (LOADED) return nativeIsUsernameValid(normalized);
        return normalized.matches("[a-z0-9_]{3,24}");
    }

    public static String giftCatalogJson() {
        if (LOADED) return nativeGetGiftCatalogJson();
        return "[{\"id\":\"mint_frog\",\"name\":\"Мятный лягушонок\",\"emoji\":\"🐸\",\"price\":240,\"rarity\":\"Редкий\",\"description\":\"Плюшевый талисман NN.\"}]";
    }

    public static String coreVersion() {
        return LOADED ? nativeGetCoreVersion() : "NN Native Core unavailable";
    }

    public static String welcome(String name) {
        return LOADED ? nativeWelcome(name) : "Добро пожаловать в NN";
    }
}

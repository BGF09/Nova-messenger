#include <jni.h>
#include <algorithm>
#include <cctype>
#include <string>

namespace {
std::string toUtf8(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

jstring toJava(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nn_messenger_NativeCore_nativeNormalizeUsername(JNIEnv* env, jclass, jstring raw) {
    std::string value = toUtf8(env, raw);
    value.erase(std::remove_if(value.begin(), value.end(), [](unsigned char ch) {
        return std::isspace(ch) || ch == '@';
    }), value.end());
    std::transform(value.begin(), value.end(), value.begin(), [](unsigned char ch) {
        return static_cast<char>(std::tolower(ch));
    });
    return toJava(env, value);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nn_messenger_NativeCore_nativeIsUsernameValid(JNIEnv* env, jclass, jstring raw) {
    const std::string value = toUtf8(env, raw);
    if (value.size() < 3 || value.size() > 24) return JNI_FALSE;
    const bool valid = std::all_of(value.begin(), value.end(), [](unsigned char ch) {
        return std::isalnum(ch) || ch == '_';
    });
    return valid ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nn_messenger_NativeCore_nativeGetGiftCatalogJson(JNIEnv* env, jclass) {
    // Original NN gift concepts; demo catalogue only, not connected to payments.
    static const std::string catalog = R"json([
      {"id":"moon_lantern","name":"Лунный фонарь","emoji":"\\uD83C\\uDFEE","price":80,"rarity":"Обычный","description":"Тёплый свет для особенного сообщения."},
      {"id":"cosmic_cat","name":"Космокот","emoji":"\\uD83D\\uDC31","price":160,"rarity":"Редкий","description":"Маленький исследователь больших галактик."},
      {"id":"mint_frog","name":"Мятный лягушонок","emoji":"\\uD83D\\uDC38","price":240,"rarity":"Редкий","description":"Плюшевый талисман NN в мятных оттенках."},
      {"id":"star_crown","name":"Корона звезды","emoji":"\\uD83D\\uDC51","price":500,"rarity":"Эпический","description":"Для тех, кто делает каждый день ярче."},
      {"id":"nebula_jar","name":"Баночка туманности","emoji":"\\uD83E\\uDD16","price":720,"rarity":"Эпический","description":"Крошечная галактика в стеклянной баночке."},
      {"id":"golden_comet","name":"Золотая комета","emoji":"\\u2604\\uFE0F","price":1500,"rarity":"Легендарный","description":"Редкий знак внимания из коллекции NN."}
    ])json";
    return toJava(env, catalog);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nn_messenger_NativeCore_nativeGetCoreVersion(JNIEnv* env, jclass) {
    return toJava(env, "NN Native Core 0.2.0 · C++17");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nn_messenger_NativeCore_nativeWelcome(JNIEnv* env, jclass, jstring name) {
    const std::string value = toUtf8(env, name);
    return toJava(env, value.empty() ? "Добро пожаловать в NN" : "Рады видеть тебя, " + value + "!");
}

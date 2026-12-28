#include <jni.h>

#include <algorithm>
#include <cstdint>
#include <fstream>
#include <limits>
#include <string>
#include <vector>

namespace {

constexpr std::uint32_t kCentralHeader = 0x02014b50U;
constexpr std::uint32_t kEndOfCentralDirectory = 0x06054b50U;
constexpr std::size_t kMinimumEocdSize = 22;
constexpr std::size_t kMaximumZipComment = 65535;
constexpr std::uint64_t kMaximumArchiveBytes = 512ULL * 1024ULL * 1024ULL;

std::uint16_t read16(const unsigned char* p) {
    return static_cast<std::uint16_t>(p[0]) |
           static_cast<std::uint16_t>(static_cast<std::uint16_t>(p[1]) << 8U);
}

std::uint32_t read32(const unsigned char* p) {
    return static_cast<std::uint32_t>(p[0]) |
           (static_cast<std::uint32_t>(p[1]) << 8U) |
           (static_cast<std::uint32_t>(p[2]) << 16U) |
           (static_cast<std::uint32_t>(p[3]) << 24U);
}

bool safeEntryName(std::string name) {
    if (name.empty()) return false;
    for (char& ch : name) {
        if (ch == '\\') ch = '/';
        if (ch == '\0') return false;
    }
    if (name.front() == '/') return false;
    if (name.size() >= 2 && name[1] == ':') return false;

    std::size_t start = 0;
    while (start <= name.size()) {
        const std::size_t end = name.find('/', start);
        const std::size_t length =
            (end == std::string::npos ? name.size() : end) - start;
        if (name.compare(start, length, "..") == 0) return false;
        if (end == std::string::npos) break;
        start = end + 1;
    }
    return true;
}

bool readExact(std::ifstream& file, unsigned char* buffer, std::size_t length) {
    if (length == 0) return true;
    file.read(reinterpret_cast<char*>(buffer), static_cast<std::streamsize>(length));
    return file.good() || file.gcount() == static_cast<std::streamsize>(length);
}

bool validateArchive(const std::string& path,
                     std::uint64_t maxExpandedBytes,
                     std::uint32_t maxEntries) {
    if (path.empty() || maxExpandedBytes == 0 || maxEntries == 0) return false;

    std::ifstream file(path, std::ios::binary);
    if (!file) return false;

    file.seekg(0, std::ios::end);
    const std::streamoff endPosition = file.tellg();
    if (endPosition < static_cast<std::streamoff>(kMinimumEocdSize)) return false;
    const auto fileSize = static_cast<std::uint64_t>(endPosition);
    if (fileSize > kMaximumArchiveBytes) return false;

    const std::size_t tailLength = static_cast<std::size_t>(
        std::min<std::uint64_t>(fileSize, kMinimumEocdSize + kMaximumZipComment));
    std::vector<unsigned char> tail(tailLength);
    file.seekg(static_cast<std::streamoff>(fileSize - tailLength), std::ios::beg);
    if (!readExact(file, tail.data(), tail.size())) return false;
    if (tail.size() < kMinimumEocdSize) return false;

    std::size_t eocdOffset = std::string::npos;
    for (std::size_t i = tail.size() - kMinimumEocdSize + 1; i-- > 0;) {
        if (read32(tail.data() + i) == kEndOfCentralDirectory) {
            const std::uint16_t commentLength = read16(tail.data() + i + 20);
            if (i + kMinimumEocdSize + commentLength <= tail.size()) {
                eocdOffset = i;
                break;
            }
        }
    }
    if (eocdOffset == std::string::npos) return false;

    const unsigned char* eocd = tail.data() + eocdOffset;
    const std::uint16_t diskNumber = read16(eocd + 4);
    const std::uint16_t centralDisk = read16(eocd + 6);
    const std::uint16_t entriesOnDisk = read16(eocd + 8);
    const std::uint16_t entryCount = read16(eocd + 10);
    const std::uint32_t centralSize = read32(eocd + 12);
    const std::uint32_t centralOffset = read32(eocd + 16);

    // Multi-disk and ZIP64 archives fall back to Ice's Java ZIP reader.
    if (diskNumber != 0 || centralDisk != 0 ||
        entriesOnDisk != entryCount ||
        entryCount == 0 || entryCount > maxEntries ||
        entryCount == 0xffffU || centralSize == 0xffffffffU ||
        centralOffset == 0xffffffffU) {
        return false;
    }

    const std::uint64_t centralEnd =
        static_cast<std::uint64_t>(centralOffset) + centralSize;
    const std::uint64_t eocdAbsolute =
        fileSize - tailLength + eocdOffset;
    if (centralEnd > eocdAbsolute || centralEnd > fileSize) return false;

    file.seekg(static_cast<std::streamoff>(centralOffset), std::ios::beg);
    if (!file) return false;

    std::uint64_t expandedTotal = 0;
    std::uint64_t parsedBytes = 0;

    for (std::uint32_t i = 0; i < entryCount; ++i) {
        unsigned char header[46]{};
        if (!readExact(file, header, sizeof(header))) return false;
        if (read32(header) != kCentralHeader) return false;

        const std::uint16_t flags = read16(header + 8);
        const std::uint32_t expandedSize = read32(header + 24);
        const std::uint16_t nameLength = read16(header + 28);
        const std::uint16_t extraLength = read16(header + 30);
        const std::uint16_t commentLength = read16(header + 32);

        // Encrypted entries and ZIP64 entry sizes use the Java fallback.
        if ((flags & 0x0001U) != 0 || expandedSize == 0xffffffffU ||
            nameLength == 0 || nameLength > 4096) {
            return false;
        }

        std::string name(nameLength, '\0');
        if (!readExact(file, reinterpret_cast<unsigned char*>(name.data()), nameLength)) {
            return false;
        }
        if (!safeEntryName(name)) return false;

        if (expandedTotal > std::numeric_limits<std::uint64_t>::max() - expandedSize) {
            return false;
        }
        expandedTotal += expandedSize;
        if (expandedTotal > maxExpandedBytes) return false;

        const std::uint64_t skipLength =
            static_cast<std::uint64_t>(extraLength) + commentLength;
        file.seekg(static_cast<std::streamoff>(skipLength), std::ios::cur);
        if (!file) return false;

        parsedBytes += sizeof(header) + nameLength + skipLength;
        if (parsedBytes > centralSize) return false;
    }

    return parsedBytes <= centralSize;
}

}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iceclient_app_NativeCore_nativeValidateArchivePath(
    JNIEnv* env,
    jclass,
    jstring javaPath,
    jlong maxExpandedBytes,
    jint maxEntries) {
    if (javaPath == nullptr || maxExpandedBytes <= 0 || maxEntries <= 0) {
        return JNI_FALSE;
    }

    const char* utf = env->GetStringUTFChars(javaPath, nullptr);
    if (utf == nullptr) return JNI_FALSE;

    const std::string path(utf);
    env->ReleaseStringUTFChars(javaPath, utf);

    try {
        return validateArchive(
                   path,
                   static_cast<std::uint64_t>(maxExpandedBytes),
                   static_cast<std::uint32_t>(maxEntries))
                   ? JNI_TRUE
                   : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}


/**
 * Android applies the manifest theme before Activity pre-create callbacks.
 * Rebinding the Activity Context alone leaves ContextThemeWrapper.mTheme
 * cached with Ice's original Resources. Replace the base Context and clear
 * both cached theme fields so the subsequent Activity.setTheme() initializes
 * a fresh Theme from the replacement (Minecraft) Context.
 */
extern "C" JNIEXPORT jboolean JNICALL
Java_com_iceclient_app_IceMinecraftNative_bindActivityContext(
    JNIEnv* env,
    jclass,
    jobject activity,
    jobject replacementContext) {
    if (activity == nullptr || replacementContext == nullptr) return JNI_FALSE;

    jclass wrapperClass = env->FindClass("android/content/ContextWrapper");
    if (wrapperClass == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return JNI_FALSE;
    }

    jfieldID baseField = env->GetFieldID(
        wrapperClass, "mBase", "Landroid/content/Context;");
    if (baseField == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(wrapperClass);
        return JNI_FALSE;
    }

    env->SetObjectField(activity, baseField, replacementContext);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        env->DeleteLocalRef(wrapperClass);
        return JNI_FALSE;
    }
    env->DeleteLocalRef(wrapperClass);

    jclass themeWrapperClass = env->FindClass("android/view/ContextThemeWrapper");
    if (themeWrapperClass == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return JNI_FALSE;
    }

    jfieldID themeField = env->GetFieldID(
        themeWrapperClass,
        "mTheme",
        "Landroid/content/res/Resources$Theme;");
    jfieldID themeResourceField = env->GetFieldID(
        themeWrapperClass, "mThemeResource", "I");
    if (themeField == nullptr || themeResourceField == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(themeWrapperClass);
        return JNI_FALSE;
    }

    env->SetObjectField(activity, themeField, nullptr);
    env->SetIntField(activity, themeResourceField, 0);
    const bool failed = env->ExceptionCheck();
    if (failed) env->ExceptionClear();
    env->DeleteLocalRef(themeWrapperClass);
    return failed ? JNI_FALSE : JNI_TRUE;
}

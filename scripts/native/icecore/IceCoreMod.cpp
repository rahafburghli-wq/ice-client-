#include <pl/Config.hpp>
#include <pl/Mod.hpp>
#include <pl/ModMenu.hpp>

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <mutex>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include <jni.h>

namespace icecore {

struct Config {
    int version = 1;
    bool crosshairEnabled = false;
    int crosshairSize = 18;
    int crosshairOpacity = 95;
    bool snapToCenter = true;
    float crosshairX = -20000.0f;
    float crosshairY = -20000.0f;
};

inline constexpr std::string_view kModId = "ice_client_core";
inline constexpr std::string_view kCrosshairModuleId = "ice_client_core.custom_crosshair";

std::atomic<class IceCoreMod *> gInstance{nullptr};

int parseInt(std::string_view value, int fallback) {
    try {
        std::size_t used = 0;
        int parsed = std::stoi(std::string(value), &used);
        return used == value.size() ? parsed : fallback;
    } catch (...) {
        return fallback;
    }
}

float parseFloat(std::string_view value, float fallback) {
    try {
        std::size_t used = 0;
        float parsed = std::stof(std::string(value), &used);
        return used == value.size() && std::isfinite(parsed) ? parsed : fallback;
    } catch (...) {
        return fallback;
    }
}

bool parseBool(std::string_view value, bool fallback) {
    if (value == "true" || value == "1" || value == "on") return true;
    if (value == "false" || value == "0" || value == "off") return false;
    return fallback;
}

void normalize(Config &config) {
    config.version = 1;
    config.crosshairSize = std::clamp(config.crosshairSize, 6, 48);
    config.crosshairOpacity = std::clamp(config.crosshairOpacity, 5, 100);
    if (!std::isfinite(config.crosshairX)) config.crosshairX = -20000.0f;
    if (!std::isfinite(config.crosshairY)) config.crosshairY = -20000.0f;
}

} // namespace icecore

namespace pl::config {
template <> struct Schema<icecore::Config> {
    static constexpr std::string_view title = "Ice Client";
    static constexpr std::string_view description = "Persistent Ice gameplay and HUD settings.";
    static constexpr FieldSchema field(std::string_view name) {
        if (name == "version") return {"Version", "Config version.", std::nullopt, std::nullopt, true};
        if (name == "crosshairEnabled") return {"Custom Crosshair", "Show the Ice crosshair.", std::nullopt, std::nullopt, false};
        if (name == "crosshairSize") return {"Crosshair Size", "Crosshair size in HUD pixels.", 6.0, 48.0, false};
        if (name == "crosshairOpacity") return {"Crosshair Opacity", "Crosshair opacity percentage.", 5.0, 100.0, false};
        if (name == "snapToCenter") return {"Snap to Center", "Keep the crosshair centred.", std::nullopt, std::nullopt, false};
        if (name == "crosshairX") return {"Crosshair X", "HUD horizontal position.", std::nullopt, std::nullopt, false};
        if (name == "crosshairY") return {"Crosshair Y", "HUD vertical position.", std::nullopt, std::nullopt, false};
        return {};
    }
};
} // namespace pl::config

namespace icecore {

class IceCoreMod {
public:
    static IceCoreMod &instance() {
        static IceCoreMod mod;
        return mod;
    }

    IceCoreMod() : mSelf(*ll::mod::NativeMod::current()) {
        gInstance.store(this, std::memory_order_release);
    }

    [[nodiscard]] ll::mod::NativeMod &getSelf() const { return mSelf; }

    bool load() {
        std::lock_guard lock(mMutex);
        mConfigFile.emplace();
        if (!mConfigFile->load()) {
            getSelf().getLogger().error("Could not load Ice Core config.");
            mConfigFile.reset();
            return false;
        }
        normalize(mConfigFile->value());
        return mConfigFile->save();
    }

    bool enable() {
        Config snapshot = configSnapshot();
        const bool registered =
            pl::modmenu::ModuleBuilder(std::string(kCrosshairModuleId), "Custom Crosshair")
                .modId(getSelf().getId())
                .description("Ice's native Bedrock HUD crosshair. Editable position, size and opacity.")
                .defaultEnabled(snapshot.crosshairEnabled)
                .onToggle(onToggle)
                .config("size", "Size", pl::modmenu::ConfigType::SliderInt,
                        std::to_string(snapshot.crosshairSize), "6", "48")
                .config("opacity", "Opacity", pl::modmenu::ConfigType::SliderInt,
                        std::to_string(snapshot.crosshairOpacity), "5", "100")
                .config("snap", "Snap to Center", pl::modmenu::ConfigType::Toggle,
                        snapshot.snapToCenter ? "true" : "false")
                .onConfigChanged(onConfigChanged)
                .registerModule();

        if (!registered) {
            getSelf().getLogger().error("Failed to register Ice Custom Crosshair module.");
            return false;
        }
        mModuleRegistered.store(true, std::memory_order_release);
        applyHud();
        getSelf().getLogger().info("Ice Core native module enabled.");
        return true;
    }

    bool disable() {
        mModuleRegistered.store(false, std::memory_order_release);
        std::vector<pl::modmenu::DrawCommand> empty;
        pl::modmenu::submitDrawCommands(kCrosshairModuleId, empty);
        pl::modmenu::submitHudEditorElements(kCrosshairModuleId, {});
        pl::modmenu::unregisterModule(kCrosshairModuleId);
        getSelf().getLogger().info("Ice Core native module disabled.");
        return true;
    }

    bool unload() {
        disable();
        {
            std::lock_guard lock(mMutex);
            mConfigFile.reset();
        }
        gInstance.store(nullptr, std::memory_order_release);
        return true;
    }

    bool setCrosshairEnabled(bool enabled) {
        {
            std::lock_guard lock(mMutex);
            if (!mConfigFile) return false;
            mConfigFile->value().crosshairEnabled = enabled;
            normalize(mConfigFile->value());
            mConfigFile->save();
        }
        if (!mModuleRegistered.load(std::memory_order_acquire)) return false;
        pl::modmenu::setModuleEnabled(kCrosshairModuleId, enabled);
        applyHud();
        return true;
    }

    bool setCrosshairSettings(int size, int opacity, float x, float y, bool snap) {
        {
            std::lock_guard lock(mMutex);
            if (!mConfigFile) return false;
            auto &config = mConfigFile->value();
            config.crosshairSize = size;
            config.crosshairOpacity = opacity;
            config.snapToCenter = snap;
            config.crosshairX = x;
            config.crosshairY = y;
            normalize(config);
            mConfigFile->save();
        }
        if (!mModuleRegistered.load(std::memory_order_acquire)) return false;
        applyHud();
        return true;
    }

private:
    ll::mod::NativeMod &mSelf;
    std::atomic_bool mModuleRegistered{false};
    std::mutex mMutex;
    std::optional<pl::config::ConfigFile<Config>> mConfigFile;

    Config configSnapshot() {
        std::lock_guard lock(mMutex);
        if (!mConfigFile) return Config{};
        Config snapshot = mConfigFile->value();
        normalize(snapshot);
        return snapshot;
    }

    static void onToggle(std::string_view moduleId, bool enabled) {
        if (moduleId != kCrosshairModuleId) return;
        if (auto *self = gInstance.load(std::memory_order_acquire)) {
            {
                std::lock_guard lock(self->mMutex);
                if (!self->mConfigFile) return;
                self->mConfigFile->value().crosshairEnabled = enabled;
                self->mConfigFile->save();
            }
            self->applyHud();
        }
    }

    static void onConfigChanged(std::string_view moduleId, std::string_view key,
                                std::string_view value) {
        if (moduleId != kCrosshairModuleId) return;
        if (auto *self = gInstance.load(std::memory_order_acquire)) {
            {
                std::lock_guard lock(self->mMutex);
                if (!self->mConfigFile) return;
                auto &config = self->mConfigFile->value();
                if (key == "size") config.crosshairSize = parseInt(value, config.crosshairSize);
                else if (key == "opacity") config.crosshairOpacity = parseInt(value, config.crosshairOpacity);
                else if (key == "snap") config.snapToCenter = parseBool(value, config.snapToCenter);
                else if (key == "crosshairX") {
                    const auto surface = pl::modmenu::getHudSurfaceSize();
                    const float editorX = parseFloat(value, 0.0f);
                    if (surface.width > 0.0f) config.crosshairX = std::clamp(
                            (editorX + static_cast<float>(config.crosshairSize)) / surface.width, 0.0f, 1.0f);
                    config.snapToCenter = false;
                } else if (key == "crosshairY") {
                    const auto surface = pl::modmenu::getHudSurfaceSize();
                    const float editorY = parseFloat(value, 0.0f);
                    if (surface.height > 0.0f) config.crosshairY = std::clamp(
                            (editorY + static_cast<float>(config.crosshairSize)) / surface.height, 0.0f, 1.0f);
                    config.snapToCenter = false;
                } else return;
                normalize(config);
                self->mConfigFile->save();
            }
            self->applyHud();
        }
    }

    void applyHud() {
        const Config config = configSnapshot();
        if (!config.crosshairEnabled) {
            pl::modmenu::submitDrawCommands(kCrosshairModuleId, {});
            pl::modmenu::submitHudEditorElements(kCrosshairModuleId, {});
            return;
        }

        const auto surface = pl::modmenu::getHudSurfaceSize();
        const float size = static_cast<float>(config.crosshairSize);
        const float x = config.snapToCenter || surface.width <= 0.0f
                ? -20000.0f : config.crosshairX * surface.width;
        const float y = config.snapToCenter || surface.height <= 0.0f
                ? -20000.0f : config.crosshairY * surface.height;
        const float gap = std::max(3.0f, size * 0.22f);
        const float arm = size * 0.48f;
        const float alpha = static_cast<float>(config.crosshairOpacity) / 100.0f;
        const std::uint32_t white = (static_cast<std::uint32_t>(alpha * 255.0f) << 24) | 0x00FFFFFFu;
        const std::uint32_t outline = (static_cast<std::uint32_t>(alpha * 190.0f) << 24) | 0x00000000u;

        std::vector<pl::modmenu::DrawCommand> commands;
        commands.reserve(9);
        auto line = [&](float sx, float sy, float dx, float dy, std::uint32_t color, float width) {
            pl::modmenu::DrawCommand command{};
            command.type = pl::modmenu::DrawCommandType::Line;
            command.x = sx;
            command.y = sy;
            command.w = dx;
            command.h = dy;
            command.color = color;
            command.size = width;
            commands.push_back(std::move(command));
        };

        // Dark outline beneath the fine white arms.
        line(x - gap - arm, y, arm, 0.0f, outline, 4.0f);
        line(x + gap, y, arm, 0.0f, outline, 4.0f);
        line(x, y - gap - arm, 0.0f, arm, outline, 4.0f);
        line(x, y + gap, 0.0f, arm, outline, 4.0f);
        line(x - gap - arm, y, arm, 0.0f, white, 2.0f);
        line(x + gap, y, arm, 0.0f, white, 2.0f);
        line(x, y - gap - arm, 0.0f, arm, white, 2.0f);
        line(x, y + gap, 0.0f, arm, white, 2.0f);

        pl::modmenu::DrawCommand dot{};
        dot.type = pl::modmenu::DrawCommandType::CircleFilled;
        dot.x = x;
        dot.y = y;
        dot.size = 1.5f;
        dot.color = white;
        commands.push_back(dot);
        pl::modmenu::submitDrawCommands(kCrosshairModuleId, commands);

        pl::modmenu::HudEditorElement element{};
        element.elementId = "crosshair";
        element.displayName = "Custom Crosshair";
        element.positionKeyX = "crosshairX";
        element.positionKeyY = "crosshairY";
        element.snapGroup = "ice_hud";
        element.x = config.snapToCenter || surface.width <= 0.0f
                ? -20000.0f - size : config.crosshairX * surface.width - size;
        element.y = config.snapToCenter || surface.height <= 0.0f
                ? -20000.0f - size : config.crosshairY * surface.height - size;
        element.width = size * 2.0f;
        element.height = size * 2.0f;
        element.gridSize = 8.0f;
        element.snapThreshold = 14.0f;
        element.gridGap = 4.0f;
        element.snapFlags = pl::modmenu::HudSnapGrid |
                            pl::modmenu::HudSnapElements |
                            pl::modmenu::HudSnapScreenCenter;
        const std::array<pl::modmenu::HudEditorElement, 1> elements{element};
        pl::modmenu::submitHudEditorElements(kCrosshairModuleId, elements);
    }
};

} // namespace icecore

PL_REGISTER_MOD(icecore::IceCoreMod, icecore::IceCoreMod::instance())

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iceclient_launcher_game_IceNativeBridge_nativeSetCrosshairEnabled(
        JNIEnv *, jclass, jboolean enabled) {
    if (auto *mod = icecore::gInstance.load(std::memory_order_acquire)) {
        return mod->setCrosshairEnabled(enabled == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iceclient_launcher_game_IceNativeBridge_nativeSetCrosshairSettings(
        JNIEnv *, jclass, jint size, jint opacity, jfloat x, jfloat y, jboolean snap) {
    if (auto *mod = icecore::gInstance.load(std::memory_order_acquire)) {
        return mod->setCrosshairSettings(size, opacity, x, y, snap == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

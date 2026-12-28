#include <jni.h>
#include <unistd.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <memory>
#include <string>
#include <vector>

#include "whisper.h"

namespace {

constexpr size_t kRate = WHISPER_SAMPLE_RATE;
constexpr size_t kChunk = 300 * kRate;       // Keeps memory flat however long the recording is.
constexpr size_t kSearch = 15 * kRate;       // Where to look for a pause to cut at.
constexpr size_t kWindow = kRate / 10;
constexpr size_t kShortest = kRate * 11 / 10; // Whisper ignores anything under a second.
constexpr long kWavHeader = 44;

struct Engine {
    whisper_context *context;
    std::atomic<bool> cancelled{false};
};

struct FileCloser {
    void operator()(FILE *file) const { fclose(file); }
};

// The model, which may be only a part of a bigger file: the app itself.
struct ModelPart {
    FILE *file;
    size_t left;
};

// The start of the quietest tenth of a second near the end, so words are not cut in half.
size_t quietest_cut(const std::vector<float> &pcm) {
    size_t best = pcm.size();
    float lowest = INFINITY;
    for (size_t start = pcm.size() - kSearch; start + kWindow <= pcm.size(); start += kWindow) {
        float energy = 0;
        for (size_t i = start; i < start + kWindow; ++i) energy += pcm[i] * pcm[i];
        if (energy < lowest) {
            lowest = energy;
            best = start + kWindow / 2;
        }
    }
    return best;
}

// Ogma's owner speaks English or Spanish, so no other language can win by accident.
const char *spoken_language(Engine *engine, const std::vector<float> &pcm, int threads) {
    const int head = static_cast<int>(std::min(pcm.size(), 30 * kRate));
    if (whisper_pcm_to_mel(engine->context, pcm.data(), head, threads) != 0) return "en";
    std::vector<float> odds(whisper_lang_max_id() + 1, 0.0f);
    if (whisper_lang_auto_detect(engine->context, 0, threads, odds.data()) < 0) return "en";
    return odds[whisper_lang_id("es")] > odds[whisper_lang_id("en")] ? "es" : "en";
}

bool transcribe(Engine *engine, const std::vector<float> &pcm, int threads, std::string &text) {
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.language = spoken_language(engine, pcm, threads);
    params.translate = false;
    params.suppress_nst = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.abort_callback = [](void *data) { return static_cast<Engine *>(data)->cancelled.load(); };
    params.abort_callback_user_data = engine;
    if (engine->cancelled || whisper_full(engine->context, params, pcm.data(), static_cast<int>(pcm.size())) != 0) return false;
    for (int i = 0; i < whisper_full_n_segments(engine->context); ++i) {
        text += whisper_full_get_segment_text(engine->context, i);
    }
    return true;
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_app_ogma_core_transcription_WhisperNative_open(JNIEnv *, jobject, jint fd, jlong offset, jlong length) {
    whisper_log_set([](ggml_log_level level, const char *message, void *) {
        if (level == GGML_LOG_LEVEL_ERROR) __android_log_write(ANDROID_LOG_ERROR, "OgmaWhisper", message);
    }, nullptr);
    const int own = dup(fd);
    std::unique_ptr<FILE, FileCloser> file(own < 0 ? nullptr : fdopen(own, "rb"));
    if (!file) {
        if (own >= 0) close(own);
        return 0;
    }
    if (fseeko(file.get(), offset, SEEK_SET) != 0) return 0;
    ModelPart part{file.get(), static_cast<size_t>(length)};
    whisper_model_loader loader{};
    loader.context = &part;
    loader.read = [](void *data, void *output, size_t size) {
        auto *from = static_cast<ModelPart *>(data);
        const size_t read = fread(output, 1, std::min(size, from->left), from->file);
        from->left -= read;
        return read;
    };
    // Asked after each tensor header. Nothing left at that point means the header itself was past the end.
    loader.eof = [](void *data) {
        auto *from = static_cast<ModelPart *>(data);
        return from->left == 0 || feof(from->file) != 0;
    };
    loader.close = [](void *) {};
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *context = whisper_init_with_params(&loader, params);
    return context == nullptr ? 0 : reinterpret_cast<jlong>(new Engine{context});
}

// Returns UTF-8 bytes, or null if it failed or was cancelled.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_app_ogma_core_transcription_WhisperNative_transcribe(JNIEnv *env, jobject, jlong handle, jstring wav, jint threads) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    engine->cancelled = false;
    const char *path = env->GetStringUTFChars(wav, nullptr);
    std::unique_ptr<FILE, FileCloser> file(fopen(path, "rb"));
    env->ReleaseStringUTFChars(wav, path);
    if (!file || fseek(file.get(), kWavHeader, SEEK_SET) != 0) return nullptr;

    std::string text;
    std::vector<float> pcm;
    std::vector<int16_t> block(kRate);
    bool ended = false;
    while (!ended || !pcm.empty()) {
        while (!ended && pcm.size() < kChunk) {
            const size_t read = fread(block.data(), sizeof(int16_t), std::min(block.size(), kChunk - pcm.size()), file.get());
            ended = read == 0;
            for (size_t i = 0; i < read; ++i) pcm.push_back(static_cast<float>(block[i]) / 32768.0f);
        }
        if (pcm.empty()) break;
        std::vector<float> rest;
        if (!ended) {
            const size_t cut = quietest_cut(pcm);
            rest.assign(pcm.begin() + static_cast<long>(cut), pcm.end());
            pcm.resize(cut);
        }
        if (pcm.size() < kShortest) pcm.resize(kShortest, 0.0f);
        if (!transcribe(engine, pcm, threads, text)) return nullptr;
        pcm = std::move(rest);
    }
    const auto length = static_cast<jsize>(text.size());
    jbyteArray result = env->NewByteArray(length);
    if (result != nullptr) env->SetByteArrayRegion(result, 0, length, reinterpret_cast<const jbyte *>(text.data()));
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_app_ogma_core_transcription_WhisperNative_cancel(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<Engine *>(handle)->cancelled = true;
}

extern "C" JNIEXPORT void JNICALL
Java_app_ogma_core_transcription_WhisperNative_close(JNIEnv *, jobject, jlong handle) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    whisper_free(engine->context);
    delete engine;
}

/**
 * AudioEngine.h
 * Low-latency real-time C++ Oboe DSP engine for AcoustiTune Hearing Aid.
 */

#pragma once

#include <oboe/Oboe.h>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

struct BiquadFilter {
    float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f;
    float a1 = 0.0f, a2 = 0.0f;
    float z1 = 0.0f, z2 = 0.0f;

    inline void reset() {
        z1 = 0.0f;
        z2 = 0.0f;
    }

    inline float process(float in) {
        float out = in * b0 + z1;
        z1 = in * b1 + z2 - a1 * out;
        z2 = in * b2 - a2 * out;
        // Flush denormals
        if (std::fabs(z1) < 1e-20f) z1 = 0.0f;
        if (std::fabs(z2) < 1e-20f) z2 = 0.0f;
        return out;
    }

    void setBypass() {
        b0 = 1.0f;
        b1 = 0.0f;
        b2 = 0.0f;
        a1 = 0.0f;
        a2 = 0.0f;
    }

    void configurePeaking(float f0, float gainDb, float Q, float sampleRate) {
        if (sampleRate <= 0.0f || std::fabs(gainDb) < 0.05f) {
            setBypass();
            return;
        }
        const float safeF0 = std::fmin(f0, sampleRate * 0.45f);
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float omega = 2.0f * static_cast<float>(M_PI) * safeF0 / sampleRate;
        const float alpha = std::sin(omega) / (2.0f * Q);
        const float cosOmega = std::cos(omega);

        const float a0 = 1.0f + alpha / A;
        b0 = (1.0f + alpha * A) / a0;
        b1 = (-2.0f * cosOmega) / a0;
        b2 = (1.0f - alpha * A) / a0;
        a1 = (-2.0f * cosOmega) / a0;
        a2 = (1.0f - alpha / A) / a0;
    }

    void configureLowShelf(float f0, float gainDb, float sampleRate) {
        if (sampleRate <= 0.0f || std::fabs(gainDb) < 0.05f) {
            setBypass();
            return;
        }
        const float safeF0 = std::fmin(f0, sampleRate * 0.45f);
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float omega = 2.0f * static_cast<float>(M_PI) * safeF0 / sampleRate;
        const float cosOmega = std::cos(omega);
        const float sinOmega = std::sin(omega);
        const float alpha = sinOmega / 2.0f * std::sqrt(2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;

        const float a0 = (A + 1.0f) + (A - 1.0f) * cosOmega + twoSqrtAAlpha;
        b0 = (A * ((A + 1.0f) - (A - 1.0f) * cosOmega + twoSqrtAAlpha)) / a0;
        b1 = (2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosOmega)) / a0;
        b2 = (A * ((A + 1.0f) - (A - 1.0f) * cosOmega - twoSqrtAAlpha)) / a0;
        a1 = (-2.0f * ((A - 1.0f) + (A + 1.0f) * cosOmega)) / a0;
        a2 = ((A + 1.0f) + (A - 1.0f) * cosOmega - twoSqrtAAlpha) / a0;
    }

    void configureHighShelf(float f0, float gainDb, float sampleRate) {
        if (sampleRate <= 0.0f || std::fabs(gainDb) < 0.05f) {
            setBypass();
            return;
        }
        const float safeF0 = std::fmin(f0, sampleRate * 0.45f);
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float omega = 2.0f * static_cast<float>(M_PI) * safeF0 / sampleRate;
        const float cosOmega = std::cos(omega);
        const float sinOmega = std::sin(omega);
        const float alpha = sinOmega / 2.0f * std::sqrt(2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;

        const float a0 = (A + 1.0f) - (A - 1.0f) * cosOmega + twoSqrtAAlpha;
        b0 = (A * ((A + 1.0f) + (A - 1.0f) * cosOmega + twoSqrtAAlpha)) / a0;
        b1 = (-2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosOmega)) / a0;
        b2 = (A * ((A + 1.0f) + (A - 1.0f) * cosOmega - twoSqrtAAlpha)) / a0;
        a1 = (2.0f * ((A - 1.0f) - (A + 1.0f) * cosOmega)) / a0;
        a2 = ((A + 1.0f) - (A - 1.0f) * cosOmega - twoSqrtAAlpha) / a0;
    }

    void configureHighPass(float f0, float Q, float sampleRate) {
        if (sampleRate <= 0.0f) {
            setBypass();
            return;
        }
        const float safeF0 = std::fmin(f0, sampleRate * 0.45f);
        const float omega = 2.0f * static_cast<float>(M_PI) * safeF0 / sampleRate;
        const float cosOmega = std::cos(omega);
        const float alpha = std::sin(omega) / (2.0f * Q);

        const float a0 = 1.0f + alpha;
        b0 = ((1.0f + cosOmega) * 0.5f) / a0;
        b1 = (-(1.0f + cosOmega)) / a0;
        b2 = ((1.0f + cosOmega) * 0.5f) / a0;
        a1 = (-2.0f * cosOmega) / a0;
        a2 = (1.0f - alpha) / a0;
    }
};

class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    static constexpr int kNumBands = 6;

    AudioEngine();
    ~AudioEngine() override;

    bool start();
    void stop();

    void updateBandGain(int ear, int bandIndex, float gainDb);
    void setHighPassEnabled(bool enabled);
    void setNoiseGateThresholdDb(float thresholdDb);
    void setLimiterEnabled(bool enabled);
    void setMasterVolume(float volume);
    void setActiveEar(int ear); // 0 = Left, 1 = Right, 2 = Both

    float getInputLevel() const;
    float getOutputLevel() const;
    int32_t getSampleRate() const;
    double getEstimatedLatencyMs() const;
    bool isRunning() const;

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream *oboeStream,
        void *audioData,
        int32_t numFrames) override;

    void onErrorAfterClose(
        oboe::AudioStream *oboeStream,
        oboe::Result error) override;

private:
    void initFilters(float sampleRate);
    void applyFilterCoefficients(float sampleRate);

    std::mutex mStreamMutex;
    std::shared_ptr<oboe::AudioStream> mInputStream;
    std::shared_ptr<oboe::AudioStream> mOutputStream;

    std::vector<float> mInputBuffer;
    BiquadFilter mHighPassFilter;
    std::array<BiquadFilter, kNumBands> mLeftFilters;
    std::array<BiquadFilter, kNumBands> mRightFilters;

    std::array<std::atomic<float>, kNumBands> mLeftGainsDb;
    std::array<std::atomic<float>, kNumBands> mRightGainsDb;
    std::atomic<bool> mFiltersDirty{true};

    std::atomic<bool> mHighPassEnabled{true};
    std::atomic<float> mNoiseGateThresholdLinear{0.008f}; // ~ -42 dBFS
    std::atomic<bool> mLimiterEnabled{true};
    std::atomic<float> mMasterVolume{1.0f};
    std::atomic<int> mActiveEar{2}; // Both ears by default

    std::atomic<int32_t> mSampleRate{48000};
    std::atomic<double> mLatencyMs{0.0};
    std::atomic<float> mInputRms{0.0f};
    std::atomic<float> mOutputRms{0.0f};
    std::atomic<bool> mIsRunning{false};

    // Audio-thread-only envelope state
    float mEnvTracker = 0.0f;
    float mGateGain = 1.0f;
};

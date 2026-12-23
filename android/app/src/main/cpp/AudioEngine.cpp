/**
 * AudioEngine.cpp
 * Low-latency real-time audio pipeline using Google Oboe (AAudio / OpenSL ES).
 * Runs high-pass filtering, smooth noise gating, 6-band audiometric biquad EQ,
 * and a soft-knee hearing-protection limiter on the real-time audio thread.
 */

#include "AudioEngine.h"

#include <android/log.h>
#include <algorithm>
#include <cmath>

#define TAG "AcoustiTune_DSP"

namespace {
constexpr float kBandFrequencies[AudioEngine::kNumBands] = {
    250.0f, 500.0f, 1000.0f, 2000.0f, 4000.0f, 8000.0f
};
}

AudioEngine::AudioEngine() {
    for (int i = 0; i < kNumBands; ++i) {
        mLeftGainsDb[i].store(0.0f, std::memory_order_relaxed);
        mRightGainsDb[i].store(0.0f, std::memory_order_relaxed);
    }
    initFilters(48000.0f);
}

AudioEngine::~AudioEngine() {
    stop();
}

void AudioEngine::initFilters(float sampleRate) {
    mHighPassFilter.reset();
    mHighPassFilter.configureHighPass(130.0f, 0.707f, sampleRate);
    for (int i = 0; i < kNumBands; ++i) {
        mLeftFilters[i].reset();
        mRightFilters[i].reset();
    }
    applyFilterCoefficients(sampleRate);
}

void AudioEngine::applyFilterCoefficients(float sampleRate) {
    for (int i = 0; i < kNumBands; ++i) {
        const float leftDb = mLeftGainsDb[i].load(std::memory_order_relaxed);
        const float rightDb = mRightGainsDb[i].load(std::memory_order_relaxed);
        if (i == 0) {
            mLeftFilters[i].configureLowShelf(kBandFrequencies[i], leftDb, sampleRate);
            mRightFilters[i].configureLowShelf(kBandFrequencies[i], rightDb, sampleRate);
        } else if (i == kNumBands - 1) {
            mLeftFilters[i].configureHighShelf(kBandFrequencies[i], leftDb, sampleRate);
            mRightFilters[i].configureHighShelf(kBandFrequencies[i], rightDb, sampleRate);
        } else {
            mLeftFilters[i].configurePeaking(kBandFrequencies[i], leftDb, 1.4f, sampleRate);
            mRightFilters[i].configurePeaking(kBandFrequencies[i], rightDb, 1.4f, sampleRate);
        }
    }
}

bool AudioEngine::start() {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mIsRunning.load(std::memory_order_acquire)) {
        return true;
    }

    // 1. Open Output Stream first so we adopt the device's native optimal sample rate.
    oboe::AudioStreamBuilder outBuilder;
    outBuilder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Media)
        ->setContentType(oboe::ContentType::Speech)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    oboe::Result outRes = outBuilder.openStream(mOutputStream);
    if (outRes != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_WARN, TAG,
                            "Exclusive output open failed (%s), falling back to Shared",
                            oboe::convertToText(outRes));
        outBuilder.setSharingMode(oboe::SharingMode::Shared);
        outRes = outBuilder.openStream(mOutputStream);
    }

    if (outRes != oboe::Result::OK || !mOutputStream) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Failed to open output stream: %s",
                            oboe::convertToText(outRes));
        return false;
    }

    const int32_t sampleRate = mOutputStream->getSampleRate() > 0
                                   ? mOutputStream->getSampleRate()
                                   : 48000;
    mSampleRate.store(sampleRate, std::memory_order_relaxed);

    // Tune output buffer size to 2 bursts for glitch-free low latency
    const int32_t framesPerBurst = mOutputStream->getFramesPerBurst();
    if (framesPerBurst > 0) {
        mOutputStream->setBufferSizeInFrames(framesPerBurst * 2);
    }

    // 2. Open Recording Stream matching the output sample rate.
    auto tryOpenInput = [&](oboe::SharingMode sharingMode, oboe::InputPreset preset) -> oboe::Result {
        oboe::AudioStreamBuilder inBuilder;
        inBuilder.setDirection(oboe::Direction::Input)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(sharingMode)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Mono)
            ->setSampleRate(sampleRate)
            ->setInputPreset(preset);
        return inBuilder.openStream(mInputStream);
    };

    oboe::Result inRes = tryOpenInput(oboe::SharingMode::Exclusive, oboe::InputPreset::Unprocessed);
    if (inRes != oboe::Result::OK) {
        inRes = tryOpenInput(oboe::SharingMode::Shared, oboe::InputPreset::Unprocessed);
    }
    if (inRes != oboe::Result::OK) {
        inRes = tryOpenInput(oboe::SharingMode::Shared, oboe::InputPreset::VoiceRecognition);
    }
    if (inRes != oboe::Result::OK) {
        inRes = tryOpenInput(oboe::SharingMode::Shared, oboe::InputPreset::Generic);
    }

    if (inRes != oboe::Result::OK || !mInputStream) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Failed to open input stream: %s",
                            oboe::convertToText(inRes));
        mOutputStream->close();
        mOutputStream.reset();
        return false;
    }

    // Allocate input scratch buffer ahead of time (zero allocations inside callback)
    const int32_t cap = std::max<int32_t>(4096, mOutputStream->getBufferCapacityInFrames() * 2);
    mInputBuffer.assign(static_cast<size_t>(cap), 0.0f);

    mEnvTracker = 0.0f;
    mGateGain = 1.0f;
    initFilters(static_cast<float>(sampleRate));
    mFiltersDirty.store(false, std::memory_order_release);

    // Estimate round-trip latency
    auto latResult = mOutputStream->calculateLatencyMillis();
    if (latResult) {
        mLatencyMs.store(latResult.value(), std::memory_order_relaxed);
    } else if (framesPerBurst > 0) {
        double fallbackMs = (static_cast<double>(framesPerBurst * 3) / sampleRate) * 1000.0;
        mLatencyMs.store(fallbackMs, std::memory_order_relaxed);
    }

    oboe::Result startIn = mInputStream->requestStart();
    oboe::Result startOut = mOutputStream->requestStart();
    if (startIn != oboe::Result::OK || startOut != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, TAG,
                            "Failed to start streams (in=%s, out=%s)",
                            oboe::convertToText(startIn), oboe::convertToText(startOut));
        mInputStream->stop();
        mInputStream->close();
        mInputStream.reset();
        mOutputStream->stop();
        mOutputStream->close();
        mOutputStream.reset();
        return false;
    }

    mIsRunning.store(true, std::memory_order_release);
    __android_log_print(ANDROID_LOG_INFO, TAG,
                        "AcoustiTune Oboe engine started at %d Hz (burst=%d frames)",
                        sampleRate, framesPerBurst);
    return true;
}

void AudioEngine::stop() {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    mIsRunning.store(false, std::memory_order_release);

    if (mOutputStream) {
        mOutputStream->stop();
        mOutputStream->close();
        mOutputStream.reset();
    }
    if (mInputStream) {
        mInputStream->stop();
        mInputStream->close();
        mInputStream.reset();
    }
    mInputRms.store(0.0f, std::memory_order_relaxed);
    mOutputRms.store(0.0f, std::memory_order_relaxed);
}

oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream * /*oboeStream*/,
    void *audioData,
    int32_t numFrames) {

    float *output = static_cast<float *>(audioData);

    if (!mIsRunning.load(std::memory_order_acquire) || !mInputStream || numFrames <= 0) {
        std::fill_n(output, numFrames * 2, 0.0f);
        return oboe::DataCallbackResult::Continue;
    }

    if (mFiltersDirty.exchange(false, std::memory_order_acq_rel)) {
        applyFilterCoefficients(static_cast<float>(mSampleRate.load(std::memory_order_relaxed)));
    }

    const int32_t framesToRead = std::min<int32_t>(numFrames, static_cast<int32_t>(mInputBuffer.size()));
    auto readResult = mInputStream->read(mInputBuffer.data(), framesToRead, 0);
    const int32_t framesRead = readResult ? readResult.value() : 0;

    if (framesRead <= 0) {
        std::fill_n(output, numFrames * 2, 0.0f);
        mInputRms.store(0.0f, std::memory_order_relaxed);
        mOutputRms.store(0.0f, std::memory_order_relaxed);
        return oboe::DataCallbackResult::Continue;
    }

    const bool highPassOn = mHighPassEnabled.load(std::memory_order_relaxed);
    const float gateThreshold = mNoiseGateThresholdLinear.load(std::memory_order_relaxed);
    const bool limiterOn = mLimiterEnabled.load(std::memory_order_relaxed);
    const float masterVol = mMasterVolume.load(std::memory_order_relaxed);
    const int activeEar = mActiveEar.load(std::memory_order_relaxed);

    float inSqSum = 0.0f;
    float outSqSum = 0.0f;

    for (int32_t i = 0; i < framesRead; ++i) {
        float sample = mInputBuffer[static_cast<size_t>(i)];
        inSqSum += sample * sample;

        // 1. High-Pass Rumble Filter (< 130 Hz)
        if (highPassOn) {
            sample = mHighPassFilter.process(sample);
        }

        // 2. Smooth Downward Expander / Noise Gate
        const float mag = std::fabs(sample);
        mEnvTracker = 0.992f * mEnvTracker + 0.008f * mag;
        const float targetGate = (mEnvTracker < gateThreshold) ? 0.15f : 1.0f;
        const float coeff = (targetGate > mGateGain) ? 0.02f : 0.0015f; // fast attack, smooth release
        mGateGain += coeff * (targetGate - mGateGain);
        sample *= mGateGain;

        // 3. Independent Left & Right 6-Band Audiometric Biquad EQ
        float leftSample = sample;
        float rightSample = sample;
        for (int b = 0; b < kNumBands; ++b) {
            leftSample = mLeftFilters[b].process(leftSample);
            rightSample = mRightFilters[b].process(rightSample);
        }

        // 4. Master Volume
        leftSample *= masterVol;
        rightSample *= masterVol;

        // 5. Soft-Knee Safety Peak Limiter (hearing protection)
        if (limiterOn) {
            leftSample = std::tanh(leftSample * 0.9f);
            rightSample = std::tanh(rightSample * 0.9f);
        } else {
            leftSample = std::clamp(leftSample, -0.98f, 0.98f);
            rightSample = std::clamp(rightSample, -0.98f, 0.98f);
        }

        // 6. Ear Routing (0 = Left only, 1 = Right only, 2 = Both)
        if (activeEar == 0) {
            rightSample = 0.0f;
        } else if (activeEar == 1) {
            leftSample = 0.0f;
        }

        output[i * 2] = leftSample;
        output[i * 2 + 1] = rightSample;
        outSqSum += 0.5f * (leftSample * leftSample + rightSample * rightSample);
    }

    // Pad any remaining frames with silence if input had fewer frames than requested
    if (framesRead < numFrames) {
        std::fill_n(output + framesRead * 2, (numFrames - framesRead) * 2, 0.0f);
    }

    mInputRms.store(std::sqrt(inSqSum / static_cast<float>(framesRead)), std::memory_order_relaxed);
    mOutputRms.store(std::sqrt(outSqSum / static_cast<float>(framesRead)), std::memory_order_relaxed);

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream * /*oboeStream*/, oboe::Result error) {
    __android_log_print(ANDROID_LOG_WARN, TAG,
                        "Audio stream error after close (%s), attempting restart",
                        oboe::convertToText(error));
    if (error == oboe::Result::ErrorDisconnected && mIsRunning.load(std::memory_order_acquire)) {
        stop();
        start();
    }
}

void AudioEngine::updateBandGain(int ear, int bandIndex, float gainDb) {
    if (bandIndex < 0 || bandIndex >= kNumBands) return;
    const float clamped = std::clamp(gainDb, -12.0f, 24.0f);
    if (ear == 0 || ear == 2) {
        mLeftGainsDb[bandIndex].store(clamped, std::memory_order_relaxed);
    }
    if (ear == 1 || ear == 2) {
        mRightGainsDb[bandIndex].store(clamped, std::memory_order_relaxed);
    }
    mFiltersDirty.store(true, std::memory_order_release);
}

void AudioEngine::setHighPassEnabled(bool enabled) {
    mHighPassEnabled.store(enabled, std::memory_order_relaxed);
}

void AudioEngine::setNoiseGateThresholdDb(float thresholdDb) {
    // <= -60 dB effectively disables gating
    if (thresholdDb <= -60.0f) {
        mNoiseGateThresholdLinear.store(0.0f, std::memory_order_relaxed);
    } else {
        const float linear = std::pow(10.0f, thresholdDb / 20.0f);
        mNoiseGateThresholdLinear.store(linear, std::memory_order_relaxed);
    }
}

void AudioEngine::setLimiterEnabled(bool enabled) {
    mLimiterEnabled.store(enabled, std::memory_order_relaxed);
}

void AudioEngine::setMasterVolume(float volume) {
    mMasterVolume.store(std::clamp(volume, 0.0f, 2.0f), std::memory_order_relaxed);
}

void AudioEngine::setActiveEar(int ear) {
    mActiveEar.store(std::clamp(ear, 0, 2), std::memory_order_relaxed);
}

float AudioEngine::getInputLevel() const {
    return mInputRms.load(std::memory_order_relaxed);
}

float AudioEngine::getOutputLevel() const {
    return mOutputRms.load(std::memory_order_relaxed);
}

int32_t AudioEngine::getSampleRate() const {
    return mSampleRate.load(std::memory_order_relaxed);
}

double AudioEngine::getEstimatedLatencyMs() const {
    return mLatencyMs.load(std::memory_order_relaxed);
}

bool AudioEngine::isRunning() const {
    return mIsRunning.load(std::memory_order_acquire);
}

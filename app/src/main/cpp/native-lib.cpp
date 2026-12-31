#include <jni.h>
#include <android/asset_manager_jni.h>
#include "PopPunkAudioEngine.h"
static PopPunkAudioEngine g;
extern "C" {
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_initAssets(JNIEnv* env, jobject, jobject mgr) { g.initAssets(AAssetManager_fromJava(env, mgr)); }
JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_startEngine(JNIEnv*, jobject) { return g.start(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_stopEngine(JNIEnv*, jobject) { g.stop(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setPlaying(JNIEnv*, jobject, jboolean p) { g.setPlaying(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_rewind(JNIEnv*, jobject) { g.rewind(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setBpm(JNIEnv*, jobject, jfloat bpm) { g.setBpm(bpm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setLowLatencyMode(JNIEnv*, jobject, jboolean on) { g.setLowLatencyMode(on); }
JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_isLowLatencyMode(JNIEnv*, jobject) { return g.isLowLatencyMode(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setMasterVolume(JNIEnv*, jobject, jfloat v) { g.setMasterVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumVolume(JNIEnv*, jobject, jfloat v) { g.setDrumVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarVolume(JNIEnv*, jobject, jfloat v) { g.setGuitarVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setBassVolume(JNIEnv*, jobject, jfloat v) { g.setBassVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumPan(JNIEnv*, jobject, jfloat p) { g.setDrumPan(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarPan(JNIEnv*, jobject, jfloat p) { g.setGuitarPan(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setBassPan(JNIEnv*, jobject, jfloat p) { g.setBassPan(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSoloTrack(JNIEnv*, jobject, jint id) { g.setSoloTrack(id); }

JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_loadSamplerWav(JNIEnv* env, jobject, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr); bool ok = g.loadSamplerWav(p); env->ReleaseStringUTFChars(path, p); return ok;
}
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_clearSamplerWav(JNIEnv*, jobject) { g.clearSamplerWav(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerPitch(JNIEnv*, jobject, jfloat st) { g.setSamplerPitch(st); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerFine(JNIEnv*, jobject, jfloat c) { g.setSamplerFine(c); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerAttack(JNIEnv*, jobject, jfloat s) { g.setSamplerAttack(s); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerDecay(JNIEnv*, jobject, jfloat s) { g.setSamplerDecay(s); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerSustain(JNIEnv*, jobject, jfloat l) { g.setSamplerSustain(l); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerRelease(JNIEnv*, jobject, jfloat s) { g.setSamplerRelease(s); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerReverse(JNIEnv*, jobject, jboolean on) { g.setSamplerReverse(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerLoop(JNIEnv*, jobject, jboolean on) { g.setSamplerLoop(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerMono(JNIEnv*, jobject, jboolean on) { g.setSamplerMono(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerCutoff(JNIEnv*, jobject, jfloat c) { g.setSamplerCutoff(c); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSamplerReso(JNIEnv*, jobject, jfloat r) { g.setSamplerReso(r); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSynthMode(JNIEnv*, jobject, jint m) { g.setSynthMode(m); }

JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarDrive(JNIEnv*, jobject, jfloat d) { g.setGuitarDrive(d); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarTone(JNIEnv*, jobject, jfloat t) { g.setGuitarTone(t); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setReverbMix(JNIEnv*, jobject, jfloat m) { g.setReverbMix(m); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGateOn(JNIEnv*, jobject, jboolean on) { g.setGateOn(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setBassBoostOn(JNIEnv*, jobject, jboolean on) { g.setBassBoostOn(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDelayOn(JNIEnv*, jobject, jboolean on) { g.setDelayOn(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setChorusOn(JNIEnv*, jobject, jboolean on) { g.setChorusOn(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSoftClipOn(JNIEnv*, jobject, jboolean on) { g.setSoftClipOn(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setLimiterOn(JNIEnv*, jobject, jboolean on) { g.setLimiterOn(on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setEqLow(JNIEnv*, jobject, jfloat v) { g.setEqLow(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setEqMid(JNIEnv*, jobject, jfloat v) { g.setEqMid(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setEqHigh(JNIEnv*, jobject, jfloat v) { g.setEqHigh(v); }

JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumStep(JNIEnv*, jobject, jint c, jint s, jboolean o) { g.setDrumStep(c, s, o); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumPreset(JNIEnv*, jobject, jint id) { g.setDrumPreset(id); }
JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_loadCustomDrumSample(JNIEnv* env, jobject, jint ch, jstring path) {
    const char* p = env->GetStringUTFChars(path, nullptr); bool ok = g.loadCustomDrumSample(ch, p); env->ReleaseStringUTFChars(path, p); return ok;
}
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_clearCustomDrumSample(JNIEnv*, jobject, jint ch) { g.clearCustomDrumSample(ch); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setSongBlock(JNIEnv*, jobject, jint tr, jint bar, jboolean on) { g.setSongBlock(tr, bar, on); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setPolyNote(JNIEnv*, jobject, jint step, jint midi, jint len, jboolean pm) { g.setPolyNote(step, midi, len, pm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_clearPolyRoll(JNIEnv*, jobject) { g.clearPolyRoll(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_triggerPolyNote(JNIEnv*, jobject, jint midi, jboolean pm, jint lenSteps) { g.triggerPolyNote(midi, pm, lenSteps); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setRollStep(JNIEnv*, jobject, jint s, jint midi, jboolean pm) { g.setRollStep(s, midi, pm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_triggerPowerChord(JNIEnv*, jobject, jint m, jboolean pm) { g.triggerPowerChord(m, pm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_releasePowerChord(JNIEnv*, jobject) { g.releasePowerChord(); }
JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_renderSongToWav(JNIEnv* env, jobject, jstring outPath, jint sr) {
    const char* p = env->GetStringUTFChars(outPath, nullptr); bool ok = g.renderSongToWav(p, sr); env->ReleaseStringUTFChars(outPath, p); return ok;
}
JNIEXPORT jint JNICALL Java_com_poppunkdaw_audio_NativeBridge_getExportProgress(JNIEnv*, jobject) { return g.getExportProgress(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_cancelExport(JNIEnv*, jobject) { g.cancelExport(); }
JNIEXPORT jint JNICALL Java_com_poppunkdaw_audio_NativeBridge_getCurrentStep(JNIEnv*, jobject) { return g.getCurrentStep(); }
JNIEXPORT jint JNICALL Java_com_poppunkdaw_audio_NativeBridge_getCurrentBar(JNIEnv*, jobject) { return g.getCurrentBar(); }
JNIEXPORT jint JNICALL Java_com_poppunkdaw_audio_NativeBridge_getSampleRate(JNIEnv*, jobject) { return g.getSampleRate(); }
JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_isStreamRunning(JNIEnv*, jobject) { return g.isStreamRunning(); }
}

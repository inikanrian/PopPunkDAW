#include <jni.h>
#include <android/asset_manager_jni.h>
#include "PopPunkAudioEngine.h"
static PopPunkAudioEngine g;
extern "C" {
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_initAssets(JNIEnv* env, jobject, jobject mgr) {
    g.initAssets(AAssetManager_fromJava(env, mgr));
}
JNIEXPORT jboolean JNICALL Java_com_poppunkdaw_audio_NativeBridge_startEngine(JNIEnv*, jobject) { return g.start(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_stopEngine(JNIEnv*, jobject) { g.stop(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setPlaying(JNIEnv*, jobject, jboolean p) { g.setPlaying(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_rewind(JNIEnv*, jobject) { g.rewind(); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setBpm(JNIEnv*, jobject, jfloat bpm) { g.setBpm(bpm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setMasterVolume(JNIEnv*, jobject, jfloat v) { g.setMasterVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumVolume(JNIEnv*, jobject, jfloat v) { g.setDrumVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarVolume(JNIEnv*, jobject, jfloat v) { g.setGuitarVolume(v); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumPan(JNIEnv*, jobject, jfloat p) { g.setDrumPan(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarPan(JNIEnv*, jobject, jfloat p) { g.setGuitarPan(p); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumMute(JNIEnv*, jobject, jboolean m) { g.setDrumMute(m); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarMute(JNIEnv*, jobject, jboolean m) { g.setGuitarMute(m); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarDrive(JNIEnv*, jobject, jfloat d) { g.setGuitarDrive(d); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setGuitarTone(JNIEnv*, jobject, jfloat t) { g.setGuitarTone(t); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumStep(JNIEnv*, jobject, jint c, jint s, jboolean o) { g.setDrumStep(c, s, o); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setDrumPreset(JNIEnv*, jobject, jint id) { g.setDrumPreset(id); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_setRollStep(JNIEnv*, jobject, jint s, jint midi, jboolean pm) { g.setRollStep(s, midi, pm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_triggerPowerChord(JNIEnv*, jobject, jint m, jboolean pm) { g.triggerPowerChord(m, pm); }
JNIEXPORT void JNICALL Java_com_poppunkdaw_audio_NativeBridge_releasePowerChord(JNIEnv*, jobject) { g.releasePowerChord(); }
JNIEXPORT jint JNICALL Java_com_poppunkdaw_audio_NativeBridge_getCurrentStep(JNIEnv*, jobject) { return g.getCurrentStep(); }
JNIEXPORT jint JNICALL Java_com_poppunkdaw_audio_NativeBridge_getCurrentBar(JNIEnv*, jobject) { return g.getCurrentBar(); }
}

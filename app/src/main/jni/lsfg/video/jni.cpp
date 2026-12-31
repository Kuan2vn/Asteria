// SPDX-License-Identifier: GPL-3.0-or-later
// dev.n3on.lsfg.LsfgScreen
#include "AndroidApi.h"
#include "LosslessDll.h"
#include "VideoScreen.h"

#include "Config.h"

#include <android/native_window_jni.h>

#include <mutex>

namespace
{
	std::string ToString(JNIEnv* env, jstring s)
	{
		if (!s)
			return {};
		const char* c = env->GetStringUTFChars(s, nullptr);
		std::string out = c ? c : "";
		if (c)
			env->ReleaseStringUTFChars(s, c);
		return out;
	}

	VideoScreen* Get(jlong handle) { return reinterpret_cast<VideoScreen*>(handle); }

	/// Returns a handle, or 0 with `why[0]` set. `input[0]` becomes the Surface for the decoder.
	jlong Open(JNIEnv* env, jclass, jobject surface, jstring dll, jstring cache, jint width, jint height, jdouble refresh,
		jdouble fps, jint between, jboolean due, jint longest, jint shortest, jint model, jobjectArray input, jobjectArray why)
	{
		const auto fail = [&](const std::string& text) -> jlong {
			env->SetObjectArrayElement(why, 0, env->NewStringUTF(text.c_str()));
			return 0;
		};
		ANativeWindow* const window = surface ? ANativeWindow_fromSurface(env, surface) : nullptr;
		if (!window)
			return fail("no window");
		GSConfig.LsfgDllPath = ToString(env, dll);
		GSConfig.LsfgModel = static_cast<u32>(model);
		EmuFolders::Cache = ToString(env, cache);
		VideoScreen::Options options;
		options.width = width;
		options.height = height;
		options.refresh_ns = refresh > 0 ? 1e9 / refresh : 0;
		options.fps = fps;
		options.between = static_cast<u32>(std::max(between, 0));
		options.due = due;
		options.longest = static_cast<u32>(std::max(longest, 0));
		options.shortest = static_cast<u32>(std::max(shortest, 0));
		std::string text;
		std::unique_ptr<VideoScreen> screen = VideoScreen::Open(window, options, text);
		ANativeWindow_release(window);
		if (!screen)
			return fail(text);
		screen->SetModel(static_cast<u32>(model));
		const jobject in = AndroidApi::Get()->ToSurface(env, screen->Input());
		if (!in)
			return fail("no input surface");
		env->SetObjectArrayElement(input, 0, in);
		return reinterpret_cast<jlong>(screen.release());
	}

	void Close(JNIEnv*, jclass, jlong handle) { delete Get(handle); }

	void Set(JNIEnv*, jclass, jlong handle, jint between, jdouble refresh, jdouble fps, jint turn, jint space, jint model)
	{
		VideoScreen* const screen = Get(handle);
		screen->SetBetween(static_cast<u32>(std::max(between, 0)));
		screen->SetRefresh(refresh > 0 ? 1e9 / refresh : 0);
		screen->SetFps(fps);
		screen->SetTurn(turn);
		screen->SetDataSpace(space);
		screen->SetModel(static_cast<u32>(model));
	}

	void Jump(JNIEnv*, jclass, jlong handle) { Get(handle)->Jump(); }

	void ReadStats(JNIEnv* env, jclass, jlong handle, jfloatArray out)
	{
		const VideoScreen::Stats s = Get(handle)->GetStats();
		const float values[] = {static_cast<float>(s.state), s.in_fps, s.out_fps, s.gpu_ms, s.hold_ms, s.lead_ms,
			s.screen_ms, static_cast<float>(s.dropped), static_cast<float>(s.taken),
			static_cast<float>(s.cuts), s.lsfg4 ? 1.0f : 0.0f};
		env->SetFloatArrayRegion(out, 0, std::size(values), values);
	}

	jstring Why(JNIEnv* env, jclass, jlong handle) { return env->NewStringUTF(Get(handle)->Why().c_str()); }

	/// {GPU name, "" or what it lacks}
	jobjectArray Look(JNIEnv* env, jclass)
	{
		Gpu::Info info;
		if (AndroidApi::Get())
			info = Gpu::Look(true);
		else
			info.why = "Android 10";
		const jobjectArray out = env->NewObjectArray(2, env->FindClass("java/lang/String"), nullptr);
		env->SetObjectArrayElement(out, 0, env->NewStringUTF(info.name.c_str()));
		env->SetObjectArrayElement(out, 1, env->NewStringUTF(info.usable ? "" : info.why.empty() ? "?" : info.why.c_str()));
		return out;
	}

	/// {status, number of shaders, LSFG 4 inside}
	jintArray Inspect(JNIEnv* env, jclass, jstring path)
	{
		const VideoCore::FrameGen::DllContents dll = VideoCore::FrameGen::InspectDll(ToString(env, path));
		const jint values[] = {static_cast<jint>(dll.status), static_cast<jint>(dll.shaders), dll.lsfg4 ? 1 : 0};
		const jintArray out = env->NewIntArray(3);
		env->SetIntArrayRegion(out, 0, 3, values);
		return out;
	}
} // namespace

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*)
{
	JNIEnv* env = nullptr;
	if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK)
		return JNI_ERR;
	const jclass c = env->FindClass("dev/n3on/lsfg/LsfgScreen");
	const JNINativeMethod methods[] = {
		{"open", "(Landroid/view/Surface;Ljava/lang/String;Ljava/lang/String;IIDDIZIII[Landroid/view/Surface;[Ljava/lang/String;)J",
			reinterpret_cast<void*>(Open)},
		{"close", "(J)V", reinterpret_cast<void*>(Close)},
		{"set", "(JIDDIII)V", reinterpret_cast<void*>(Set)},
		{"jump", "(J)V", reinterpret_cast<void*>(Jump)},
		{"readStats", "(J[F)V", reinterpret_cast<void*>(ReadStats)},
		{"why", "(J)Ljava/lang/String;", reinterpret_cast<void*>(Why)},
		{"lookNative", "()[Ljava/lang/String;", reinterpret_cast<void*>(Look)},
		{"inspect", "(Ljava/lang/String;)[I", reinterpret_cast<void*>(Inspect)},
	};
	if (!c || env->RegisterNatives(c, methods, std::size(methods)) != JNI_OK)
		return JNI_ERR;
	return JNI_VERSION_1_6;
}

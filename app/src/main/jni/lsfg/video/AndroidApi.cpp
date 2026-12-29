// SPDX-License-Identifier: GPL-3.0-or-later
#include "AndroidApi.h"

#include <cstdlib>
#include <dlfcn.h>
#include <sys/system_properties.h>
#include <type_traits>

const AndroidApi* AndroidApi::Get()
{
	static AndroidApi api = {};
	static const bool ok = [] {
		char sdk[PROP_VALUE_MAX] = {};
		__system_property_get("ro.build.version.sdk", sdk);
		if (std::atoi(sdk) < 29)
			return false;
		void* const media = dlopen("libmediandk.so", RTLD_NOW);
		void* const window = dlopen("libnativewindow.so", RTLD_NOW);
		void* const android = dlopen("libandroid.so", RTLD_NOW);
		if (!media || !window || !android)
			return false;
		const auto load = [](auto& to, void* lib, const char* name) {
			to = reinterpret_cast<std::remove_reference_t<decltype(to)>>(dlsym(lib, name));
			return to != nullptr;
		};
		load(api.ImageSpace, media, "AImage_getDataSpace");
		load(api.SetSpace, android, "ANativeWindow_setBuffersDataSpace");
		if (!(load(api.Choreographer, android, "AChoreographer_getInstance") &&
				load(api.Preferred, android, "AChoreographerFrameCallbackData_getPreferredFrameTimelineIndex") &&
				load(api.Expected, android, "AChoreographerFrameCallbackData_getFrameTimelineExpectedPresentationTimeNanos") &&
				load(api.Deadline, android, "AChoreographerFrameCallbackData_getFrameTimelineDeadlineNanos") &&
				load(api.PostVsync, android, "AChoreographer_postVsyncCallback")))
			api.PostVsync = nullptr;
		return load(api.NewReader, media, "AImageReader_newWithUsage") && load(api.DeleteReader, media, "AImageReader_delete") &&
			load(api.ReaderWindow, media, "AImageReader_getWindow") && load(api.Listen, media, "AImageReader_setImageListener") &&
			load(api.NextImage, media, "AImageReader_acquireNextImageAsync") && load(api.DeleteImage, media, "AImage_delete") &&
			load(api.ImageBuffer, media, "AImage_getHardwareBuffer") && load(api.ImageTime, media, "AImage_getTimestamp") &&
			load(api.ImageCrop, media, "AImage_getCropRect") && load(api.AcquireBuffer, window, "AHardwareBuffer_acquire") &&
			load(api.ReleaseBuffer, window, "AHardwareBuffer_release") &&
			load(api.DescribeBuffer, window, "AHardwareBuffer_describe") && load(api.ToSurface, android, "ANativeWindow_toSurface");
	}();
	return ok ? &api : nullptr;
}

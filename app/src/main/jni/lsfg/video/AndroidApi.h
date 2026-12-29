// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <android/choreographer.h>
#include <android/hardware_buffer.h>
#include <android/looper.h>
#include <android/native_window.h>
#include <jni.h>
#include <media/NdkImageReader.h>

/// Functions newer than the oldest Android the apps run on, looked up by hand.
struct AndroidApi
{
	media_status_t (*NewReader)(int32_t, int32_t, int32_t, uint64_t, int32_t, AImageReader**);
	void (*DeleteReader)(AImageReader*);
	media_status_t (*ReaderWindow)(AImageReader*, ANativeWindow**);
	media_status_t (*Listen)(AImageReader*, AImageReader_ImageListener*);
	media_status_t (*NextImage)(AImageReader*, AImage**, int*);
	void (*DeleteImage)(AImage*);
	media_status_t (*ImageBuffer)(const AImage*, AHardwareBuffer**);
	media_status_t (*ImageTime)(const AImage*, int64_t*);
	media_status_t (*ImageCrop)(const AImage*, AImageCropRect*);
	media_status_t (*ImageSpace)(const AImage*, int32_t*); ///< Android 14, may be missing
	void (*AcquireBuffer)(AHardwareBuffer*);
	void (*ReleaseBuffer)(AHardwareBuffer*);
	void (*DescribeBuffer)(const AHardwareBuffer*, AHardwareBuffer_Desc*);
	jobject (*ToSurface)(JNIEnv*, ANativeWindow*);

	int32_t (*SetSpace)(ANativeWindow*, int32_t); ///< may be missing
	// Android 13, all four or none
	AChoreographer* (*Choreographer)();
	void (*PostVsync)(AChoreographer*, AChoreographer_vsyncCallback, void*);
	size_t (*Preferred)(const AChoreographerFrameCallbackData*);
	int64_t (*Expected)(const AChoreographerFrameCallbackData*, size_t);
	int64_t (*Deadline)(const AChoreographerFrameCallbackData*, size_t);

	/// nullptr below Android 10.
	static const AndroidApi* Get();
};

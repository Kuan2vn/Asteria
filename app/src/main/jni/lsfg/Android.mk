# LSFG pictures between a video's own ones. Shared by Asteria and Lướt; see README.md.
LOCAL_PATH := $(call my-dir)

# 32-bit Android has other Vulkan handles, and no phone that is quick enough for this needs it.
ifneq (,$(filter arm64-v8a x86_64,$(TARGET_ARCH_ABI)))
LSFG_PATH := $(LOCAL_PATH)
lsfg_sources = $(patsubst $(LSFG_PATH)/%,%,$(foreach p,$(1),$(wildcard $(LSFG_PATH)/$(p))))
LSFG_FLAGS := -std=c++20 -O2 -fvisibility=hidden -ffunction-sections -fdata-sections -DNDEBUG \
	-DVK_USE_PLATFORM_ANDROID_KHR -Wno-deprecated-declarations -Wno-nullability-completeness

include $(CLEAR_VARS)
LOCAL_MODULE := lsfg_dxbc
LOCAL_SRC_FILES := $(call lsfg_sources,dxbc/src/*/*.cpp dxbc/armsx2/*.cpp)
LOCAL_C_INCLUDES := $(addprefix $(LSFG_PATH)/dxbc/,armsx2 include/dxbc include/spirv include/util include/dxvk)
LOCAL_CPPFLAGS := $(LSFG_FLAGS) -fexceptions -w
include $(BUILD_STATIC_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := lsfg_video
LOCAL_SRC_FILES := $(call lsfg_sources,core/*.cpp shim/*.cpp vma/*.cpp video/*.cpp)
LOCAL_C_INCLUDES := $(addprefix $(LSFG_PATH)/,video core shim vma dxbc/armsx2)
# A new number throws away the shaders translated by an older build.
LOCAL_CPPFLAGS := $(LSFG_FLAGS) -fexceptions -Wall -Wno-unused-variable -Wno-unused-private-field -DLSFG_BUILD_ID=\"1\"
LOCAL_STATIC_LIBRARIES := lsfg_dxbc
LOCAL_LDLIBS := -llog -landroid
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,--exclude-libs,ALL
include $(BUILD_SHARED_LIBRARY)
endif

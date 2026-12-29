// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "VKLoader.h"
#include "vk_mem_alloc.h"
/// The Vulkan device the passes run on, under the name they know it by. One at a time.
class GSDeviceVK
{
public:
	struct OptionalExtensions
	{
		bool vk_khr_vulkan_memory_model = false;
		bool vk_ext_robustness2_null_descriptor = false;
		bool vk_khr_shader_float16_int8 = false;
	};
	static GSDeviceVK* GetInstance() { return s_instance; }
	VkDevice GetDevice() const { return m_device; }
	const OptionalExtensions& GetOptionalExtensions() const { return m_optional; }
	/// Bound where a pass has no picture: an empty one on GPUs that cannot leave the place free (nullDescriptor).
	VkImageView GetEmptyView() const { return m_empty_view; }
	void WaitForGPUIdle() { vkDeviceWaitIdle(m_device); }

protected:
	static inline GSDeviceVK* s_instance = nullptr;
	VkDevice m_device = VK_NULL_HANDLE;
	OptionalExtensions m_optional;
	VkImageView m_empty_view = VK_NULL_HANDLE;
};

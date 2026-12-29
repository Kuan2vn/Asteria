// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "GS/Renderers/Vulkan/GSDeviceVK.h"
#include "common/Pcsx2Types.h"

#include <string>
#include <string_view>
#include <vector>

/// The Vulkan device frame generation and the picture's way to the screen run on.
class Gpu : public GSDeviceVK
{
public:
	/// What the device can do, also when it cannot be used.
	struct Info
	{
		std::string name;
		u32 api = 0;
		bool usable = false;
		std::string why; ///< short, for the log
	};

	Gpu() = default;
	~Gpu();
	Gpu(const Gpu&) = delete;
	Gpu& operator=(const Gpu&) = delete;

	/// With `screen`, everything needed to take decoded pictures in and to show them has to be there too.
	bool Open(bool screen, bool half_precision);
	/// Looks without making a device.
	static Info Look(bool screen);
	/// For the test: behave as if the GPU had no nullDescriptor.
	static inline bool s_no_null_descriptor = false;

	VkInstance Instance() const { return m_instance; }
	VkPhysicalDevice Physical() const { return m_physical; }
	VkQueue Queue() const { return m_queue; }
	u32 QueueFamily() const { return m_family; }
	VmaAllocator Allocator() const { return m_allocator; }
	const Info& About() const { return m_info; }
	bool HasDisplayTiming() const { return m_display_timing; }
	bool HasFenceImport() const { return m_fence_import; }
	/// The queue family decoded pictures come from.
	u32 ForeignFamily() const { return m_foreign ? VK_QUEUE_FAMILY_FOREIGN_EXT : VK_QUEUE_FAMILY_EXTERNAL; }
	double NsPerTick() const { return m_ns_per_tick; }
	u64 TickMask() const { return m_tick_mask; }

private:
	struct Features
	{
		VkPhysicalDeviceVulkanMemoryModelFeaturesKHR memory_model;
		VkPhysicalDeviceRobustness2FeaturesEXT robustness2;
		VkPhysicalDeviceShaderFloat16Int8FeaturesKHR float16;
		VkPhysicalDeviceSamplerYcbcrConversionFeatures ycbcr;
	};
	bool MakeInstance(bool screen);
	/// Picks the device and fills in what it has.
	bool Choose(bool screen);
	bool Has(std::string_view extension) const;
	bool MakeEmptyView();

	Info m_info;
	std::vector<VkExtensionProperties> m_extensions;
	VkInstance m_instance = VK_NULL_HANDLE;
	VkPhysicalDevice m_physical = VK_NULL_HANDLE;
	VkQueue m_queue = VK_NULL_HANDLE;
	VmaAllocator m_allocator = VK_NULL_HANDLE;
	VkImage m_empty = VK_NULL_HANDLE;
	VmaAllocation m_empty_memory = VK_NULL_HANDLE;
	u32 m_family = 0;
	bool m_float16 = false;
	bool m_display_timing = false;
	bool m_fence_import = false;
	bool m_foreign = false;
	double m_ns_per_tick = 0;
	u64 m_tick_mask = 0;
};

/// One layout change or cache flush of a colour picture.
void Barrier(VkCommandBuffer cmd, VkImage image, VkImageLayout from, VkImageLayout to, VkPipelineStageFlags src_stage,
	VkAccessFlags src_access, VkPipelineStageFlags dst_stage, VkAccessFlags dst_access,
	u32 src_family = VK_QUEUE_FAMILY_IGNORED, u32 dst_family = VK_QUEUE_FAMILY_IGNORED);

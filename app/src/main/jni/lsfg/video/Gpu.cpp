// SPDX-License-Identifier: GPL-3.0-or-later
#include "Gpu.h"

#include "common/Console.h"

#include <algorithm>
#include <cstring>

namespace
{
	// Two at once would share the entry points and the one instance core/ asks for.
	template <typename T>
	void Chain(VkBaseOutStructure*& tail, T& next)
	{
		tail->pNext = reinterpret_cast<VkBaseOutStructure*>(&next);
		tail = tail->pNext;
	}
} // namespace

Gpu::~Gpu()
{
	if (m_device)
	{
		vkDeviceWaitIdle(m_device);
		if (m_empty_view)
			vkDestroyImageView(m_device, m_empty_view, nullptr);
		if (m_empty)
			vmaDestroyImage(m_allocator, m_empty, m_empty_memory);
		if (m_allocator)
			vmaDestroyAllocator(m_allocator);
		vkDestroyDevice(m_device, nullptr);
	}
	if (m_instance)
		vkDestroyInstance(m_instance, nullptr);
	if (s_instance == this)
		s_instance = nullptr;
}

bool Gpu::Has(std::string_view extension) const
{
	return std::ranges::any_of(m_extensions, [&](const auto& e) { return extension == e.extensionName; });
}

bool Gpu::MakeInstance(bool screen)
{
	if (!LsfgLoadVulkanLibrary())
	{
		m_info.why = "no Vulkan 1.1";
		return false;
	}
	u32 version = 0;
	vkEnumerateInstanceVersion(&version);
	if (version < VK_API_VERSION_1_1)
	{
		m_info.why = "no Vulkan 1.1";
		return false;
	}
	const VkApplicationInfo app = {VK_STRUCTURE_TYPE_APPLICATION_INFO, nullptr, "lsfg-video", 1, "lsfg-video", 1,
		std::min<u32>(version, VK_API_VERSION_1_3)};
	std::vector<const char*> extensions;
#ifdef __ANDROID__
	if (screen)
		extensions = {VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
#else
	(void)screen;
#endif
	std::vector<const char*> layers;
#ifdef LSFG_VALIDATE
	layers.push_back("VK_LAYER_KHRONOS_validation");
#endif
	const VkInstanceCreateInfo ci = {VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO, nullptr, 0, &app,
		static_cast<u32>(layers.size()), layers.data(), static_cast<u32>(extensions.size()), extensions.data()};
	if (vkCreateInstance(&ci, nullptr, &m_instance) != VK_SUCCESS || !LsfgLoadVulkanInstance(m_instance))
	{
		m_info.why = "no Vulkan instance";
		return false;
	}
	return true;
}

bool Gpu::Choose(bool screen)
{
	VkPhysicalDevice devices[8];
	u32 count = std::size(devices);
	vkEnumeratePhysicalDevices(m_instance, &count, devices);
	if (count == 0)
	{
		m_info.why = "no Vulkan device";
		return false;
	}
	// A phone has one. On a PC the test wants the graphics card.
	m_physical = devices[0];
	VkPhysicalDeviceProperties properties = {};
	for (u32 i = 0; i < count; i++)
	{
		vkGetPhysicalDeviceProperties(devices[i], &properties);
		if (properties.deviceType == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU)
		{
			m_physical = devices[i];
			break;
		}
	}
	vkGetPhysicalDeviceProperties(m_physical, &properties);
	m_info.name = properties.deviceName;
	m_info.api = properties.apiVersion;
	if (properties.apiVersion < VK_API_VERSION_1_1)
	{
		m_info.why = "no Vulkan 1.1";
		return false;
	}

	u32 n = 0;
	vkEnumerateDeviceExtensionProperties(m_physical, nullptr, &n, nullptr);
	m_extensions.resize(n);
	vkEnumerateDeviceExtensionProperties(m_physical, nullptr, &n, m_extensions.data());
	m_extensions.resize(n);

	Features f = {};
	f.memory_model.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_MEMORY_MODEL_FEATURES_KHR;
	f.robustness2.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ROBUSTNESS_2_FEATURES_EXT;
	f.float16.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SHADER_FLOAT16_INT8_FEATURES_KHR;
	f.ycbcr.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SAMPLER_YCBCR_CONVERSION_FEATURES;
	VkPhysicalDeviceFeatures2 all = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2};
	auto* tail = reinterpret_cast<VkBaseOutStructure*>(&all);
	Chain(tail, f.ycbcr);
	if (Has(VK_KHR_VULKAN_MEMORY_MODEL_EXTENSION_NAME))
		Chain(tail, f.memory_model);
	if (Has(VK_EXT_ROBUSTNESS_2_EXTENSION_NAME))
		Chain(tail, f.robustness2);
	if (Has(VK_KHR_SHADER_FLOAT16_INT8_EXTENSION_NAME))
		Chain(tail, f.float16);
	vkGetPhysicalDeviceFeatures2(m_physical, &all);
	m_optional.vk_khr_vulkan_memory_model = f.memory_model.vulkanMemoryModel;
	m_optional.vk_ext_robustness2_null_descriptor = f.robustness2.nullDescriptor && !s_no_null_descriptor;
	m_float16 = f.float16.shaderFloat16;

	std::string missing;
	const auto need = [&](bool there, const char* what) {
		if (!there)
			missing += (missing.empty() ? "" : ", ") + std::string(what);
	};
	need(m_optional.vk_khr_vulkan_memory_model, "vulkanMemoryModel");
#ifdef __ANDROID__
	if (screen)
	{
		need(f.ycbcr.samplerYcbcrConversion, "samplerYcbcrConversion");
		need(Has(VK_KHR_SWAPCHAIN_EXTENSION_NAME), "swapchain");
		need(Has(VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME), "hardware buffers");
	}
#else
	(void)screen;
#endif
	m_display_timing = Has(VK_GOOGLE_DISPLAY_TIMING_EXTENSION_NAME);
	m_fence_import = Has(VK_KHR_EXTERNAL_SEMAPHORE_FD_EXTENSION_NAME);
	m_foreign = Has(VK_EXT_QUEUE_FAMILY_FOREIGN_EXTENSION_NAME);

	VkQueueFamilyProperties families[16];
	n = std::size(families);
	vkGetPhysicalDeviceQueueFamilyProperties(m_physical, &n, families);
	constexpr VkQueueFlags wanted = VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT;
	m_family = 0;
	while (m_family < n && (families[m_family].queueFlags & wanted) != wanted)
		m_family++;
	need(m_family < n, "a queue for all work");
	if (m_family < n && families[m_family].timestampValidBits)
	{
		m_ns_per_tick = properties.limits.timestampPeriod;
		m_tick_mask = families[m_family].timestampValidBits >= 64 ? ~0ull :
		                                                            (1ull << families[m_family].timestampValidBits) - 1;
	}
	m_info.why = missing.empty() ? "" : "missing " + missing;
	m_info.usable = missing.empty();
	return m_info.usable;
}

Gpu::Info Gpu::Look(bool screen)
{
	Gpu gpu;
	if (gpu.MakeInstance(screen))
		gpu.Choose(screen);
	return gpu.m_info;
}

bool Gpu::Open(bool screen, bool half_precision)
{
	if (!MakeInstance(screen) || !Choose(screen))
		return false;

	m_optional.vk_khr_shader_float16_int8 = half_precision && m_float16;
	std::vector<const char*> extensions = {VK_KHR_VULKAN_MEMORY_MODEL_EXTENSION_NAME};
	if (m_optional.vk_ext_robustness2_null_descriptor)
		extensions.push_back(VK_EXT_ROBUSTNESS_2_EXTENSION_NAME);
	if (m_optional.vk_khr_shader_float16_int8)
		extensions.push_back(VK_KHR_SHADER_FLOAT16_INT8_EXTENSION_NAME);
#ifdef __ANDROID__
	if (screen)
	{
		extensions.push_back(VK_KHR_SWAPCHAIN_EXTENSION_NAME);
		extensions.push_back(VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME);
		if (m_foreign)
			extensions.push_back(VK_EXT_QUEUE_FAMILY_FOREIGN_EXTENSION_NAME);
		if (m_fence_import)
			extensions.push_back(VK_KHR_EXTERNAL_SEMAPHORE_FD_EXTENSION_NAME);
		if (m_display_timing)
			extensions.push_back(VK_GOOGLE_DISPLAY_TIMING_EXTENSION_NAME);
	}
#endif

	Features f = {};
	f.memory_model = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_MEMORY_MODEL_FEATURES_KHR, nullptr, VK_TRUE, VK_FALSE, VK_FALSE};
	f.robustness2 = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ROBUSTNESS_2_FEATURES_EXT, nullptr, VK_FALSE, VK_FALSE, VK_TRUE};
	f.float16 = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SHADER_FLOAT16_INT8_FEATURES_KHR, nullptr, VK_TRUE, VK_FALSE};
	f.ycbcr = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SAMPLER_YCBCR_CONVERSION_FEATURES, nullptr, VK_TRUE};
	VkPhysicalDeviceFeatures2 all = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2};
	auto* tail = reinterpret_cast<VkBaseOutStructure*>(&all);
	Chain(tail, f.memory_model);
	if (m_optional.vk_ext_robustness2_null_descriptor)
		Chain(tail, f.robustness2);
	if (m_optional.vk_khr_shader_float16_int8)
		Chain(tail, f.float16);
	if (screen)
		Chain(tail, f.ycbcr);

	const float priority = 1.0f;
	const VkDeviceQueueCreateInfo queue = {
		VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO, nullptr, 0, m_family, 1, &priority};
	VkDeviceCreateInfo ci = {VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO, &all, 0, 1, &queue};
	ci.enabledExtensionCount = static_cast<u32>(extensions.size());
	ci.ppEnabledExtensionNames = extensions.data();
	const VkResult made = vkCreateDevice(m_physical, &ci, nullptr, &m_device);
	if (made != VK_SUCCESS || !LsfgLoadVulkanDevice(m_device))
	{
		m_info.why = "the device did not open (" + std::to_string(made) + ")";
		return false;
	}
	vkGetDeviceQueue(m_device, m_family, 0, &m_queue);

	VmaVulkanFunctions functions = {};
	functions.vkGetInstanceProcAddr = vkGetInstanceProcAddr;
	functions.vkGetDeviceProcAddr = vkGetDeviceProcAddr;
	VmaAllocatorCreateInfo aci = {};
	aci.physicalDevice = m_physical;
	aci.device = m_device;
	aci.instance = m_instance;
	aci.pVulkanFunctions = &functions;
	aci.vulkanApiVersion = VK_API_VERSION_1_1;
	if (vmaCreateAllocator(&aci, &m_allocator) != VK_SUCCESS)
	{
		m_info.why = "no memory allocator";
		return false;
	}
	if (!m_optional.vk_ext_robustness2_null_descriptor && !MakeEmptyView())
	{
		m_info.why = "no nullDescriptor and no way around it";
		return false;
	}
	m_optional.vk_ext_robustness2_null_descriptor = true; // taken care of either way
	s_instance = this;
	Console.WriteLn("GPU: %s, Vulkan %u.%u, half precision %s, display timing %s", m_info.name.c_str(),
		VK_API_VERSION_MAJOR(m_info.api), VK_API_VERSION_MINOR(m_info.api),
		m_optional.vk_khr_shader_float16_int8 ? "on" : "off", m_display_timing ? "yes" : "no");
	return true;
}

/// One black, clear pixel. Reading it gives 0 everywhere, as an empty descriptor does.
bool Gpu::MakeEmptyView()
{
	const VkImageCreateInfo ici = {VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO, nullptr, 0, VK_IMAGE_TYPE_2D, VK_FORMAT_R8G8B8A8_UNORM,
		{1, 1, 1}, 1, 1, VK_SAMPLE_COUNT_1_BIT, VK_IMAGE_TILING_OPTIMAL, VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT};
	const VmaAllocationCreateInfo aci = {0, VMA_MEMORY_USAGE_AUTO};
	const VkCommandPoolCreateInfo pci = {VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO, nullptr, 0, m_family};
	VkCommandPool pool = VK_NULL_HANDLE;
	if (vmaCreateImage(m_allocator, &ici, &aci, &m_empty, &m_empty_memory, nullptr) != VK_SUCCESS ||
		vkCreateCommandPool(m_device, &pci, nullptr, &pool) != VK_SUCCESS)
		return false;
	const VkCommandBufferAllocateInfo cai = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO, nullptr, pool, VK_COMMAND_BUFFER_LEVEL_PRIMARY, 1};
	const VkCommandBufferBeginInfo begin = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO, nullptr, VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT};
	const VkImageViewCreateInfo vci = {VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO, nullptr, 0, m_empty, VK_IMAGE_VIEW_TYPE_2D,
		VK_FORMAT_R8G8B8A8_UNORM, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}};
	const VkImageSubresourceRange whole = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
	const VkClearColorValue nothing = {};
	VkCommandBuffer cmd = VK_NULL_HANDLE;
	vkAllocateCommandBuffers(m_device, &cai, &cmd);
	vkBeginCommandBuffer(cmd, &begin);
	Barrier(cmd, m_empty, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
		VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
	vkCmdClearColorImage(cmd, m_empty, VK_IMAGE_LAYOUT_GENERAL, &nothing, 1, &whole);
	Barrier(cmd, m_empty, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TRANSFER_BIT,
		VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
	vkEndCommandBuffer(cmd);
	const VkSubmitInfo submit = {VK_STRUCTURE_TYPE_SUBMIT_INFO, nullptr, 0, nullptr, nullptr, 1, &cmd};
	const bool ok = vkQueueSubmit(m_queue, 1, &submit, VK_NULL_HANDLE) == VK_SUCCESS && vkQueueWaitIdle(m_queue) == VK_SUCCESS &&
		vkCreateImageView(m_device, &vci, nullptr, &m_empty_view) == VK_SUCCESS;
	vkDestroyCommandPool(m_device, pool, nullptr);
	return ok;
}

void Barrier(VkCommandBuffer cmd, VkImage image, VkImageLayout from, VkImageLayout to, VkPipelineStageFlags src_stage,
	VkAccessFlags src_access, VkPipelineStageFlags dst_stage, VkAccessFlags dst_access, u32 src_family, u32 dst_family)
{
	const VkImageMemoryBarrier b = {VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER, nullptr, src_access, dst_access, from, to,
		src_family, dst_family, image, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}};
	vkCmdPipelineBarrier(cmd, src_stage, dst_stage, 0, 0, nullptr, 0, nullptr, 1, &b);
}

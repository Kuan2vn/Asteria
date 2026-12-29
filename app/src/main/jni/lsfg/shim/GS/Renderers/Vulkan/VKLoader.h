// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
// Vulkan by hand: the apps also run on Android versions without libvulkan, so nothing may link to it.
#ifndef VK_NO_PROTOTYPES
#define VK_NO_PROTOTYPES
#endif
#include <vulkan/vulkan.h>
#ifdef __ANDROID__
#include <vulkan/vulkan_android.h>
#endif

#define LSFG_VK_GLOBAL(X) X(vkCreateInstance) X(vkEnumerateInstanceExtensionProperties) X(vkEnumerateInstanceVersion)
#define LSFG_VK_INSTANCE(X) \
	X(vkDestroyInstance) X(vkEnumeratePhysicalDevices) X(vkEnumerateDeviceExtensionProperties) \
	X(vkGetPhysicalDeviceProperties) X(vkGetPhysicalDeviceProperties2) X(vkGetPhysicalDeviceFeatures2) \
	X(vkGetPhysicalDeviceMemoryProperties) X(vkGetPhysicalDeviceMemoryProperties2) \
	X(vkGetPhysicalDeviceFormatProperties) X(vkGetPhysicalDeviceQueueFamilyProperties) \
	X(vkGetPhysicalDeviceExternalSemaphoreProperties) X(vkCreateDevice) X(vkGetDeviceProcAddr)
#define LSFG_VK_SURFACE(X) \
	X(vkDestroySurfaceKHR) X(vkGetPhysicalDeviceSurfaceSupportKHR) X(vkGetPhysicalDeviceSurfaceCapabilitiesKHR) \
	X(vkGetPhysicalDeviceSurfaceFormatsKHR)
#define LSFG_VK_DEVICE(X) \
	X(vkDestroyDevice) X(vkGetDeviceQueue) X(vkDeviceWaitIdle) X(vkQueueSubmit) X(vkQueueWaitIdle) \
	X(vkAllocateMemory) X(vkFreeMemory) X(vkMapMemory) X(vkUnmapMemory) X(vkFlushMappedMemoryRanges) \
	X(vkInvalidateMappedMemoryRanges) X(vkBindBufferMemory) X(vkBindImageMemory) X(vkBindBufferMemory2) \
	X(vkBindImageMemory2) X(vkGetBufferMemoryRequirements) X(vkGetImageMemoryRequirements) \
	X(vkGetBufferMemoryRequirements2) X(vkGetImageMemoryRequirements2) X(vkCreateBuffer) X(vkDestroyBuffer) \
	X(vkCreateImage) X(vkDestroyImage) X(vkCreateImageView) X(vkDestroyImageView) X(vkCreateSampler) \
	X(vkDestroySampler) X(vkCreateSamplerYcbcrConversion) X(vkDestroySamplerYcbcrConversion) \
	X(vkCreateShaderModule) X(vkDestroyShaderModule) X(vkCreateDescriptorSetLayout) \
	X(vkDestroyDescriptorSetLayout) X(vkCreatePipelineLayout) X(vkDestroyPipelineLayout) \
	X(vkCreateComputePipelines) X(vkDestroyPipeline) X(vkCreateDescriptorPool) X(vkDestroyDescriptorPool) \
	X(vkAllocateDescriptorSets) X(vkFreeDescriptorSets) X(vkUpdateDescriptorSets) X(vkCreateCommandPool) \
	X(vkDestroyCommandPool) X(vkAllocateCommandBuffers) X(vkResetCommandBuffer) X(vkBeginCommandBuffer) \
	X(vkEndCommandBuffer) X(vkCreateFence) X(vkDestroyFence) X(vkResetFences) X(vkWaitForFences) \
	X(vkGetFenceStatus) X(vkCreateSemaphore) X(vkDestroySemaphore) X(vkCreateQueryPool) X(vkDestroyQueryPool) \
	X(vkGetQueryPoolResults) X(vkCmdResetQueryPool) X(vkCmdWriteTimestamp) X(vkCmdPipelineBarrier) \
	X(vkCmdDispatch) X(vkCmdBindPipeline) X(vkCmdBindDescriptorSets) X(vkCmdPushConstants) X(vkCmdCopyImage) \
	X(vkCmdBlitImage) X(vkCmdClearColorImage) X(vkCmdCopyBuffer) X(vkCmdCopyBufferToImage) X(vkCmdCopyImageToBuffer)
/// Only there when the matching extension is on.
#define LSFG_VK_DEVICE_OPTIONAL(X) \
	X(vkCreateSwapchainKHR) X(vkDestroySwapchainKHR) X(vkGetSwapchainImagesKHR) X(vkAcquireNextImageKHR) \
	X(vkQueuePresentKHR) X(vkImportSemaphoreFdKHR) X(vkGetSemaphoreFdKHR) X(vkGetRefreshCycleDurationGOOGLE) \
	X(vkGetPastPresentationTimingGOOGLE)

#define LSFG_VK_DECLARE(name) extern PFN_##name name;
extern PFN_vkGetInstanceProcAddr vkGetInstanceProcAddr;
LSFG_VK_GLOBAL(LSFG_VK_DECLARE)
LSFG_VK_INSTANCE(LSFG_VK_DECLARE)
LSFG_VK_SURFACE(LSFG_VK_DECLARE)
LSFG_VK_DEVICE(LSFG_VK_DECLARE)
LSFG_VK_DEVICE_OPTIONAL(LSFG_VK_DECLARE)
#ifdef __ANDROID__
LSFG_VK_DECLARE(vkCreateAndroidSurfaceKHR)
LSFG_VK_DECLARE(vkGetAndroidHardwareBufferPropertiesANDROID)
#endif

bool LsfgLoadVulkanLibrary();
bool LsfgLoadVulkanInstance(VkInstance instance);
bool LsfgLoadVulkanDevice(VkDevice device);

// SPDX-License-Identifier: GPL-3.0-or-later
#include "Interpolator.h"

#include "common/Console.h"

#include <algorithm>
#include <cmath>

namespace
{
	constexpr VkFormat FORMAT = VK_FORMAT_R8G8B8A8_UNORM;

	/// Motion is searched at this many lines at most. The same choice as the emulators this comes from: more costs
	/// a lot and shows little.
	f32 FlowScale(VkExtent2D size, f32 lines)
	{
		if (GSConfig.LsfgFlowScale < 100)
			return std::max<u8>(GSConfig.LsfgFlowScale, 25) / 100.0f;
		// The shorter side, so a portrait video is searched as finely as a landscape one.
		const f32 target = lines / static_cast<f32>(std::max(1u, std::min(size.width, size.height)));
		return std::clamp(std::ceil(target * 20.0f - 1e-3f) / 20.0f, 0.25f, 1.0f);
	}
} // namespace

Interpolator::Interpolator(Gpu& gpu)
	: m_gpu(gpu)
	, m_device(&gpu)
	, m_memory(gpu.Allocator())
{
}

Interpolator::~Interpolator()
{
	Release();
}

void Interpolator::Release()
{
	if (m_chain || m_chain4)
		m_gpu.WaitForGPUIdle();
	m_chain.reset();
	m_chain4.reset();
}

bool Interpolator::Load()
{
	if (!m_shaders)
		m_shaders.emplace(m_device);
	return m_shaders->IsValid();
}

void Interpolator::Resize(VkExtent2D size)
{
	if ((m_chain || m_chain4) && size.width == m_size.width && size.height == m_size.height && GSConfig.LsfgModel == m_model)
		return;
	Release();
	if (GSConfig.LsfgModel != m_model)
		m_lighter = false;
	m_model = GSConfig.LsfgModel;
	m_size = size;
	m_count = 0;
	m_row = 0;
	const bool four = m_model != 0 && !m_lighter && m_shaders->HasLsfg4();
	const f32 flow = FlowScale(size, four && GSConfig.LsfgPerformance ? 324.0f : 432.0f);
	// LSFG 3.1 looks back over two earlier searches. LSFG 4 starts from an empty history.
	m_warm_up = four ? 1 : 2;
	if (four)
		m_chain4.emplace(m_device, m_memory, *m_shaders, size, FORMAT, flow, GSConfig.LsfgPerformance);
	else
		m_chain.emplace(m_device, m_memory, *m_shaders, size, FORMAT, flow);
	Console.WriteLn("LSFG %s for %ux%u, motion at %.0f%%", four ? "4" : "3.1", size.width, size.height, flow * 100);
}

bool Interpolator::UseLighter()
{
	if (!m_chain4 || m_model != 2)
		return false;
	m_lighter = true;
	Release();
	Resize(m_size);
	return true;
}

void Interpolator::Add(VkCommandBuffer cmd, VkImage picture)
{
	const u64 count = m_count++;
	Vulkan::LsfgImage& input = m_chain4 ? m_chain4->Input(count) : m_chain->Input(count);
	Barrier(cmd, picture, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
		VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_TRANSFER_WRITE_BIT,
		VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT);
	Barrier(cmd, input.Handle(), input.Layout(), VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
		VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
		VK_ACCESS_TRANSFER_WRITE_BIT);
	const VkImageCopy whole = {{VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {},
		{m_size.width, m_size.height, 1}};
	vkCmdCopyImage(cmd, picture, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, input.Handle(),
		VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &whole);
	Barrier(cmd, picture, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_IMAGE_LAYOUT_GENERAL,
		VK_PIPELINE_STAGE_TRANSFER_BIT, 0, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_ACCESS_TRANSFER_READ_BIT);
	Barrier(cmd, input.Handle(), VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_GENERAL,
		VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
		VK_ACCESS_SHADER_READ_BIT);
	input.SetLayout(VK_IMAGE_LAYOUT_GENERAL);

	const Vulkan::vk::CommandBuffer wrapped{cmd};
	if (m_chain4)
		m_chain4->DispatchShared(wrapped, count);
	else
		m_chain->DispatchShared(wrapped, count);
	m_row = std::min(m_row + 1, 1000u);
}

void Interpolator::Make(VkCommandBuffer cmd, u32 count, u32 which, u32 slot, VkImage target, VkImageView view)
{
	const Vulkan::vk::CommandBuffer wrapped{cmd};
	if (m_chain4)
	{
		m_chain4->SetTarget(m_device, count, which, slot, view);
		m_chain4->DispatchGeneration(wrapped, m_count - 1, count, which, slot, target, m_size);
	}
	else
	{
		m_chain->SetTarget(m_device, count, which, slot, view);
		m_chain->DispatchGeneration(wrapped, m_count - 1, count, which, slot, target, m_size);
	}
}

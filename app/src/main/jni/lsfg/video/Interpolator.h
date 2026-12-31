// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "FrameGenTypes.h"
#include "Gpu.h"
#include "Lsfg4Chain.h"
#include "LsfgChain.h"
#include "LsfgShaders.h"
#include "LsfgVkCompat.h"

#include <optional>

/// LSFG for a row of pictures: give it every picture, ask for the ones in between.
class Interpolator
{
public:
	static constexpr u32 MAX_BETWEEN = static_cast<u32>(Vulkan::LSFG_MAX_GENERATIONS);

	explicit Interpolator(Gpu& gpu);
	~Interpolator();

	/// Reads the shaders of GSConfig.LsfgDllPath. Slow the first time.
	bool Load();
	const char* Why() const { return m_shaders ? m_shaders->FailureReason() : "not loaded"; }
	bool HalfPrecision() const { return m_shaders && m_shaders->IsFp16(); }
	bool Lsfg4() const { return m_chain4.has_value(); }

	/// Pictures of this size from now on, by the model of GSConfig.LsfgModel. Waits for the GPU when it has to build anew.
	void Resize(VkExtent2D size);
	/// Goes from LSFG 4 to the much cheaper 3.1 where the model was left to us. False when there is nothing to change.
	bool UseLighter();
	/// Records the motion search for the next picture, which is in GENERAL and stays there.
	void Add(VkCommandBuffer cmd, VkImage picture);
	/// The next picture does not follow the last one (a cut, a seek, pictures left out).
	void Forget() { m_row = 0; }
	/// Whether Make() can be called for the pair that ends with the last picture.
	bool Ready() const { return m_row > m_warm_up; }
	/// Records picture `which` of `count` between the last two into `target`, left in GENERAL. `slot` (below
	/// LSFG_MAX_TARGETS) always comes with the same view while the GPU may still be at it.
	void Make(VkCommandBuffer cmd, u32 count, u32 which, u32 slot, VkImage target, VkImageView view);

private:
	void Release();

	Gpu& m_gpu;
	Vulkan::Device m_device;
	Vulkan::MemoryAllocator m_memory;
	std::optional<Vulkan::LsfgShaders> m_shaders;
	std::optional<Vulkan::LsfgChain> m_chain;
	std::optional<Vulkan::Lsfg4Chain> m_chain4;
	VkExtent2D m_size = {};
	u32 m_model = 0;
	bool m_lighter = false; ///< the GPU was too slow for LSFG 4
	u64 m_count = 0;
	u32 m_row = 0; ///< pictures in a row
	u32 m_warm_up = 2;
};

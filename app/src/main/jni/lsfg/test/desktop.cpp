// SPDX-License-Identifier: GPL-3.0-or-later
// Runs LSFG on a PC with the tester's own Lossless.dll and compares the pictures in between with the true ones.
//   lsfg_desktop <Lossless.dll> <cache folder> [width height between out.ppm]
#include "Interpolator.h"

#include "LosslessDll.h"
#include "common/Console.h"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <utility>

namespace
{
	constexpr u32 SLOTS = 3;
	u32 W = 1280, H = 720;

	double Dot(int x, int y, u32 seed)
	{
		u32 h = static_cast<u32>(x) * 374761393u + static_cast<u32>(y) * 668265263u + seed * 2246822519u;
		h = (h ^ (h >> 13)) * 1274126177u;
		return ((h ^ (h >> 16)) & 0xffff) / 65535.0;
	}

	/// Smooth random blots. Nothing repeats, so there is only one right motion.
	double Noise(double x, double y, u32 seed)
	{
		double sum = 0;
		for (const auto& [size, weight] : {std::pair(90.0, 0.55), std::pair(24.0, 0.3), std::pair(8.0, 0.15)})
		{
			const double u = x / size, v = y / size;
			const int i = static_cast<int>(std::floor(u)), j = static_cast<int>(std::floor(v));
			double a = u - i, b = v - j;
			a = a * a * (3 - 2 * a), b = b * b * (3 - 2 * b);
			sum += weight * ((Dot(i, j, seed) * (1 - a) + Dot(i + 1, j, seed) * a) * (1 - b) +
							 (Dot(i, j + 1, seed) * (1 - a) + Dot(i + 1, j + 1, seed) * a) * b);
		}
		return sum;
	}

	/// A ground that slides, a disc that moves the other way and a still bar, at time t in pictures.
	void Draw(u8* out, double t)
	{
		const double size = std::min(W, H), sx = t * size * 0.0125, sy = t * size * 0.004;
		const double cx = W * 0.75 - t * size * 0.0195, cy = H * 0.4 + std::sin(t * 0.2) * size * 0.05, r = size * 0.14;
		for (u32 y = 0; y < H; y++)
			for (u32 x = 0; x < W; x++)
			{
				const double n = Noise(x + sx, y + sy, 1), m = Noise(x + sx, y + sy, 2);
				double c[3] = {40 + 190 * n, 60 + 150 * m, 200 - 160 * n};
				const double d = std::hypot(x - cx, y - cy);
				const double in = std::clamp(r - d + 0.5, 0.0, 1.0);
				const double k = in > 0 ? Noise(x - cx, y - cy, 3) : 0;
				const double disc[3] = {90 + 165 * k, 40, 60 + 120 * k};
				for (int i = 0; i < 3; i++)
				{
					c[i] = c[i] * (1 - in) + disc[i] * in;
					if (y > H - H / 12)
						c[i] = (x / 24) % 2 ? 235 : 20;
					*out++ = static_cast<u8>(std::clamp(c[i], 0.0, 255.0));
				}
				*out++ = 255;
			}
	}

	/// A recording to use in place of the drawn scene: RGBA pictures one after the other in the file FRAMES names. LSFG
	/// gets every (between + 1)th and the rest are the truth.
	std::FILE* s_recording = nullptr;
	u32 s_step = 2;

	bool Scene(u8* out, double t)
	{
		if (!s_recording)
			return Draw(out, t), true;
		const s64 size = s64(W) * H * 4;
		return _fseeki64(s_recording, static_cast<s64>(std::llround(t * s_step)) * size, SEEK_SET) == 0 &&
			std::fread(out, 1, size, s_recording) == static_cast<size_t>(size);
	}

	double Psnr(const u8* a, const u8* b)
	{
		double sum = 0;
		size_t n = 0;
		for (u32 y = 16; y < H - 16; y++)
			for (u32 x = 16; x < W - 16; x++)
				for (int i = 0; i < 3; i++, n++)
				{
					const double d = double(a[(y * W + x) * 4 + i]) - b[(y * W + x) * 4 + i];
					sum += d * d;
				}
		return 10 * std::log10(255.0 * 255.0 / std::max(sum / n, 1e-9));
	}

	void Save(const char* path, const u8* rgba)
	{
		if (std::FILE* f = std::fopen(path, "wb"))
		{
			std::fprintf(f, "P6\n%u %u\n255\n", W, H);
			for (size_t i = 0; i < size_t(W) * H; i++)
				std::fwrite(rgba + i * 4, 1, 3, f);
			std::fclose(f);
		}
	}
} // namespace

int main(int argc, char** argv)
{
	if (argc < 3)
		return 2;
	GSConfig.LsfgDllPath = argv[1];
	EmuFolders::Cache = argv[2];
	GSConfig.LsfgModel = std::getenv("LSFG4") ? std::max(1, std::atoi(std::getenv("LSFG4"))) : 0;
	GSConfig.LsfgPerformance = std::getenv("FULL") == nullptr;
	if (argc > 4)
		W = std::atoi(argv[3]), H = std::atoi(argv[4]);
	const u32 between = argc > 5 ? std::atoi(argv[5]) : 1;
	if (const char* file = std::getenv("FRAMES"))
		s_recording = std::fopen(file, "rb");
	s_step = between + 1;
	const u32 pictures = std::getenv("COUNT") ? std::atoi(std::getenv("COUNT")) : 12;
	std::vector<double> times;
	const auto dll = VideoCore::FrameGen::InspectDll(argv[1]);
	std::printf("dll: status %u, %u shaders, LSFG 4 %s\n", static_cast<u32>(dll.status), dll.shaders, dll.lsfg4 ? "yes" : "no");

	Gpu gpu;
	Gpu::s_no_null_descriptor = std::getenv("NO_NULL") != nullptr;
	if (!gpu.Open(false, std::getenv("FP32") == nullptr))
	{
		std::printf("no gpu: %s\n", gpu.About().why.c_str());
		return 1;
	}
	Interpolator lsfg(gpu);
	if (!lsfg.Load())
	{
		std::printf("no shaders: %s\n", lsfg.Why());
		return 1;
	}
	lsfg.Resize({W, H});
	std::printf("half precision %s\n", lsfg.HalfPrecision() ? "yes" : "no");

	const VkDevice device = gpu.GetDevice();
	const Vulkan::MemoryAllocator memory(gpu.Allocator());
	const VkImageCreateInfo ici = {VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO, nullptr, 0, VK_IMAGE_TYPE_2D,
		VK_FORMAT_R8G8B8A8_UNORM, {W, H, 1}, 1, 1, VK_SAMPLE_COUNT_1_BIT, VK_IMAGE_TILING_OPTIMAL,
		VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT,
		VK_SHARING_MODE_EXCLUSIVE, 0, nullptr, VK_IMAGE_LAYOUT_UNDEFINED};
	Vulkan::vk::Image in = memory.CreateImage(ici), out[SLOTS];
	VkImageView views[SLOTS];
	for (u32 i = 0; i < SLOTS; i++)
	{
		out[i] = memory.CreateImage(ici);
		const VkImageViewCreateInfo vci = {VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO, nullptr, 0, *out[i],
			VK_IMAGE_VIEW_TYPE_2D, ici.format, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}};
		vkCreateImageView(device, &vci, nullptr, &views[i]);
	}
	const VkBufferCreateInfo bci = {VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO, nullptr, 0, VkDeviceSize(W) * H * 4,
		VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT};
	Vulkan::vk::Buffer up = memory.CreateBuffer(bci, Vulkan::MemoryUsage::Upload);
	Vulkan::vk::Buffer down = memory.CreateBuffer(bci, Vulkan::MemoryUsage::Download);

	VkCommandPool pool;
	const VkCommandPoolCreateInfo pci = {VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO, nullptr,
		VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT, gpu.QueueFamily()};
	vkCreateCommandPool(device, &pci, nullptr, &pool);
	VkCommandBuffer cmd;
	const VkCommandBufferAllocateInfo cai = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO, nullptr, pool,
		VK_COMMAND_BUFFER_LEVEL_PRIMARY, 1};
	vkAllocateCommandBuffers(device, &cai, &cmd);
	VkQueryPool queries;
	const VkQueryPoolCreateInfo qci = {VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO, nullptr, 0, VK_QUERY_TYPE_TIMESTAMP, 2};
	vkCreateQueryPool(device, &qci, nullptr, &queries);

	std::vector<u8> truth(bci.size), a(bci.size), b(bci.size);
	double lsfg_sum = 0, blend_sum = 0, gpu_ms = 0;
	u32 compared = 0;
	for (u32 n = 0; n < pictures; n++)
	{
		std::swap(a, b);
		if (!Scene(b.data(), n))
			break;
		std::memcpy(up.Mapped().data(), b.data(), b.size());
		up.Flush();
		// As when the GPU turns out to be too slow for LSFG 4.
		if (n == 10 && lsfg.UseLighter())
			std::printf("from LSFG 4 to 3.1 at picture %u\n", n);
		const u32 wanted = lsfg.Ready() ? between : 0;
		for (u32 k = 0; k < std::max(1u, between); k++)
		{
			const VkCommandBufferBeginInfo begin = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO, nullptr, VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT};
			vkResetCommandBuffer(cmd, 0);
			vkBeginCommandBuffer(cmd, &begin);
			vkCmdResetQueryPool(cmd, queries, 0, 2);
			const VkBufferImageCopy whole = {0, 0, 0, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {}, {W, H, 1}};
			if (k == 0)
			{
				Barrier(cmd, *in, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
					VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
				vkCmdCopyBufferToImage(cmd, *up, *in, VK_IMAGE_LAYOUT_GENERAL, 1, &whole);
			}
			vkCmdWriteTimestamp(cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, queries, 0);
			if (k == 0)
				lsfg.Add(cmd, *in);
			const bool made = lsfg.Ready() && (wanted || n >= 3);
			if (made)
			{
				lsfg.Make(cmd, between, k, k, *out[k], views[k]);
				vkCmdWriteTimestamp(cmd, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, queries, 1);
				vkCmdCopyImageToBuffer(cmd, *out[k], VK_IMAGE_LAYOUT_GENERAL, *down, 1, &whole);
				const VkMemoryBarrier host = {VK_STRUCTURE_TYPE_MEMORY_BARRIER, nullptr, VK_ACCESS_TRANSFER_WRITE_BIT, VK_ACCESS_HOST_READ_BIT};
				vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &host, 0, nullptr, 0, nullptr);
			}
			vkEndCommandBuffer(cmd);
			const VkSubmitInfo submit = {VK_STRUCTURE_TYPE_SUBMIT_INFO, nullptr, 0, nullptr, nullptr, 1, &cmd};
			const VkResult r = vkQueueSubmit(gpu.Queue(), 1, &submit, VK_NULL_HANDLE);
			if (r != VK_SUCCESS || vkQueueWaitIdle(gpu.Queue()) != VK_SUCCESS)
			{
				std::printf("submit failed %d\n", r);
				return 1;
			}
			if (!made)
				continue;
			u64 ticks[2] = {};
			vkGetQueryPoolResults(device, queries, 0, 2, sizeof(ticks), ticks, 8, VK_QUERY_RESULT_64_BIT);
			const double part = (k + 1.0) / (between + 1.0);
			Scene(truth.data(), n - 1 + part);
			std::vector<u8> blend(bci.size);
			for (size_t i = 0; i < blend.size(); i++)
				blend[i] = static_cast<u8>(a[i] * (1 - part) + b[i] * part + 0.5);
			lsfg_sum += Psnr(down.Mapped().data(), truth.data());
			blend_sum += Psnr(blend.data(), truth.data());
			gpu_ms += (ticks[1] - ticks[0]) * gpu.NsPerTick() / 1e6;
			if (k == 0)
				times.push_back(0);
			times.back() += (ticks[1] - ticks[0]) * gpu.NsPerTick() / 1e6;
			compared++;
			if (argc > 6 && n == pictures - 1 && k == 0)
				Save(argv[6], down.Mapped().data());
		}
	}
	const double ours = compared ? lsfg_sum / compared : 0, blended = compared ? blend_sum / compared : 0;
	std::printf("%ux%u, %u between, %u compared: LSFG %.1f dB, blending %.1f dB, GPU %.2f ms a picture\n", W, H, between,
		compared, ours, blended, compared ? gpu_ms / compared : 0);
	std::sort(times.begin(), times.end());
	if (!times.empty())
		std::printf("GPU for one picture of the video: %.2f ms at best, %.2f ms in the middle\n", times.front(), times[times.size() / 2]);
	for (VkImageView v : views)
		vkDestroyImageView(device, v, nullptr);
	vkDestroyQueryPool(device, queries, nullptr);
	vkDestroyCommandPool(device, pool, nullptr);
	return compared && ours > blended + 3 ? 0 : 1;
}

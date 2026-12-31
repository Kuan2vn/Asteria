// SPDX-License-Identifier: GPL-3.0-or-later
#include "VideoScreen.h"

#include "AndroidApi.h"

#include "common/Console.h"

#include <poll.h>
#include <sys/resource.h>
#include <time.h>
#include <unistd.h>

namespace
{
	constexpr u32 CONVERT_SPV[] =
#include "convert_spv.inc"
		;
	constexpr u32 LOOK_SPV[] =
#include "look_spv.inc"
		;
	constexpr VkFormat FORMAT = VK_FORMAT_R8G8B8A8_UNORM;
	constexpr int READER_IMAGES = 5;
	constexpr u64 WAIT_NS = 100'000'000;

	struct Push
	{
		float corner[2], size[2];
		s32 pixels[2], turn;
	};

	// ADataSpace, as numbers so old headers do.
	constexpr int SPACE_STANDARD_MASK = 63 << 16, SPACE_STANDARD_709 = 1 << 16, SPACE_STANDARD_2020 = 6 << 16;
	constexpr int SPACE_TRANSFER_MASK = 31 << 22, SPACE_TRANSFER_VIDEO = 3 << 22, SPACE_TRANSFER_PQ = 7 << 22, SPACE_TRANSFER_HLG = 8 << 22;
	constexpr int SPACE_RANGE_MASK = 7 << 27, SPACE_RANGE_FULL = 1 << 27;

	bool Check(VkResult result, const char* what)
	{
		if (result == VK_SUCCESS)
			return true;
		Console.Error("%s failed: %d", what, result);
		return false;
	}
} // namespace

u64 VideoScreen::Now()
{
	timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return static_cast<u64>(t.tv_sec) * 1'000'000'000ull + static_cast<u64>(t.tv_nsec);
}

VideoScreen::VideoScreen(const Options& options)
	: m_options(options)
{
	m_between = std::min(options.between, Pacer::MAX_BETWEEN);
	m_refresh_ns = options.refresh_ns;
	m_fps = options.fps;
	m_stats.state = Starting;
}

std::unique_ptr<VideoScreen> VideoScreen::Open(ANativeWindow* window, const Options& options, std::string& why)
{
	std::unique_ptr<VideoScreen> screen(new VideoScreen(options));
	if (!screen->Start(window, why))
	{
		Console.Error("Cannot run here: %s", why.c_str());
		return nullptr;
	}
	return screen;
}

bool VideoScreen::Start(ANativeWindow* window, std::string& why)
{
	const AndroidApi* const api = AndroidApi::Get();
	if (!api)
	{
		why = "Android 10 or newer is needed";
		return false;
	}
	if (!m_gpu.Open(true, GSConfig.LsfgFp16))
	{
		why = m_gpu.About().why;
		return false;
	}
	m_memory.emplace(m_gpu.Allocator());
	const VkDevice device = m_gpu.GetDevice();

	ANativeWindow_acquire(window);
	m_window = window;
	if (!m_options.due && !TakeWindow())
	{
		why = "the window cannot be drawn on";
		return false;
	}

	const VkCommandPoolCreateInfo pci = {VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO, nullptr,
		VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT, m_gpu.QueueFamily()};
	const VkFenceCreateInfo fci = {VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
	const VkSemaphoreCreateInfo semaphore = {VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
	const VkQueryPoolCreateInfo qci = {VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO, nullptr, 0, VK_QUERY_TYPE_TIMESTAMP, SLOTS * 3};
	bool ok = Check(vkCreateCommandPool(device, &pci, nullptr, &m_pool), "The command pool") &&
		Check(vkCreateFence(device, &fci, nullptr, &m_acquired), "A fence");
	if (m_gpu.TickMask())
		vkCreateQueryPool(device, &qci, nullptr, &m_queries);
	for (Slot& slot : m_slots)
	{
		const VkCommandBufferAllocateInfo cai = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO, nullptr, m_pool,
			VK_COMMAND_BUFFER_LEVEL_PRIMARY, static_cast<u32>(slot.commands.size())};
		ok = ok && Check(vkAllocateCommandBuffers(device, &cai, slot.commands.data()), "Command buffers") &&
			Check(vkCreateFence(device, &fci, nullptr, &slot.fence), "A fence") &&
			Check(vkCreateSemaphore(device, &semaphore, nullptr, &slot.decoded), "A semaphore");
	}

	ok = ok &&
		api->NewReader(m_options.width, m_options.height, AIMAGE_FORMAT_PRIVATE, AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE,
			READER_IMAGES, &m_reader) == AMEDIA_OK &&
		api->ReaderWindow(m_reader, &m_input) == AMEDIA_OK;
	if (!ok)
	{
		why = "the decoder's pictures cannot be taken in";
		return false;
	}
	AImageReader_ImageListener listener = {this, &VideoScreen::OnImage};
	api->Listen(m_reader, &listener);

	m_pacer.SetDue(m_options.due);
	m_thread = std::thread([this] { Run(); });
	if (api->PostVsync)
		m_ticker = std::thread([this] { Tick(); });
	return true;
}

bool VideoScreen::TakeWindow()
{
	const VkAndroidSurfaceCreateInfoKHR sci = {VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR, nullptr, 0, m_window};
	VkBool32 can_present = VK_FALSE;
	if (Check(vkCreateAndroidSurfaceKHR(m_gpu.Instance(), &sci, nullptr, &m_surface), "The window's surface") &&
		vkGetPhysicalDeviceSurfaceSupportKHR(m_gpu.Physical(), m_gpu.QueueFamily(), m_surface, &can_present) == VK_SUCCESS && can_present)
		return true;
	if (m_surface)
		vkDestroySurfaceKHR(m_gpu.Instance(), std::exchange(m_surface, VK_NULL_HANDLE), nullptr);
	return false;
}

VideoScreen::~VideoScreen()
{
	const AndroidApi* const api = AndroidApi::Get();
	{
		const std::lock_guard lock(m_mutex);
		m_stop = true;
	}
	m_wake.notify_all();
	m_ticker_wake.notify_all();
	if (m_reader)
		api->Listen(m_reader, nullptr);
	if (m_ticker.joinable())
		m_ticker.join();
	if (m_thread.joinable())
		m_thread.join();
	if (m_builder.joinable())
		m_builder.join();
	const VkDevice device = m_gpu.GetDevice();
	if (device)
	{
		vkDeviceWaitIdle(device);
		for (Slot& slot : m_slots)
		{
			if (slot.image)
				api->DeleteImage(slot.image);
			if (slot.fence)
				vkDestroyFence(device, slot.fence, nullptr);
			if (slot.decoded)
				vkDestroySemaphore(device, slot.decoded, nullptr);
		}
		m_interpolator.reset();
		DropConverter();
		DropLook();
		if (m_picture_view)
			vkDestroyImageView(device, m_picture_view, nullptr);
		if (m_made_view)
			vkDestroyImageView(device, m_made_view, nullptr);
		m_picture = {};
		m_made = {};
		DropSwapChain();
		if (m_acquired)
			vkDestroyFence(device, m_acquired, nullptr);
		if (m_queries)
			vkDestroyQueryPool(device, m_queries, nullptr);
		if (m_pool)
			vkDestroyCommandPool(device, m_pool, nullptr);
	}
	if (m_surface)
		vkDestroySurfaceKHR(m_gpu.Instance(), m_surface, nullptr);
	if (m_reader)
		api->DeleteReader(m_reader);
	if (m_window)
		ANativeWindow_release(m_window);
}

void VideoScreen::OnImage(void* self, AImageReader*)
{
	VideoScreen* const screen = static_cast<VideoScreen*>(self);
	{
		const std::lock_guard lock(screen->m_mutex);
		screen->m_waiting++;
	}
	screen->m_wake.notify_all();
}

void VideoScreen::SetWhy(std::string why)
{
	const std::lock_guard lock(m_mutex);
	m_why = std::move(why);
}

std::string VideoScreen::Why()
{
	const std::lock_guard lock(m_mutex);
	return m_why;
}

VideoScreen::Stats VideoScreen::GetStats()
{
	const std::lock_guard lock(m_mutex);
	return m_stats;
}

/// Eight times a second is plenty: the clock hardly drifts, and every wake costs a little battery.
void VideoScreen::Tick()
{
	const AndroidApi* const api = AndroidApi::Get();
	ALooper_prepare(0);
	AChoreographer* const choreographer = api->Choreographer();
	std::unique_lock lock(m_mutex);
	while (choreographer && !m_stop)
	{
		lock.unlock();
		bool came = false;
		std::pair<VideoScreen*, bool*> self{this, &came};
		api->PostVsync(choreographer, [](const AChoreographerFrameCallbackData* data, void* to) {
			const auto& [screen, done] = *static_cast<std::pair<VideoScreen*, bool*>*>(to);
			const AndroidApi* const a = AndroidApi::Get();
			const size_t which = a->Preferred(data);
			const int64_t seen = a->Expected(data, which), latch = seen - a->Deadline(data, which);
			if (seen > 0 && latch > 0 && latch < 60'000'000)
			{
				screen->m_latch = static_cast<u64>(latch);
				screen->m_vsync = static_cast<u64>(seen);
			}
			*done = true;
		}, &self);
		// The callback holds a pointer into this frame, so it has to come before we go.
		while (!came)
			ALooper_pollOnce(-1, nullptr, nullptr, nullptr);
		lock.lock();
		m_ticker_wake.wait_for(lock, std::chrono::milliseconds(125), [&] { return m_stop; });
	}
}

// --- the thread ----------------------------------------------------------------------------

void VideoScreen::Run()
{
	setpriority(PRIO_PROCESS, 0, -8);
	const AndroidApi* const api = AndroidApi::Get();
	std::unique_lock lock(m_mutex);
	while (!m_stop)
	{
		m_wake.wait_for(lock, std::chrono::milliseconds(250), [&] { return m_stop || m_waiting > 0; });
		if (m_stop)
			break;
		m_waiting = m_waiting ? m_waiting - 1 : 0;
		// A stream that has caught up shows its newest picture. The others would only add delay.
		const u32 behind = m_waiting;
		lock.unlock();

		AImage* image = nullptr;
		int fence = -1;
		if (api->NextImage(m_reader, &image, &fence) == AMEDIA_OK && image)
		{
			if (behind > 1 && (!m_options.due || !m_between))
			{
				if (fence >= 0)
					close(fence);
				api->DeleteImage(image);
				if (m_interpolator && m_built)
					m_interpolator->Forget();
			}
			else
				Work(image, fence);
		}
		for (Slot& slot : m_slots)
			Finish(slot, false);

		lock.lock();
	}
}

bool VideoScreen::Finish(Slot& slot, bool wait)
{
	if (!slot.busy)
		return true;
	const VkDevice device = m_gpu.GetDevice();
	const VkResult done = wait ? vkWaitForFences(device, 1, &slot.fence, VK_TRUE, 10 * WAIT_NS) : vkGetFenceStatus(device, slot.fence);
	if (done != VK_SUCCESS)
		return false;
	slot.busy = false;
	if (slot.image)
		AndroidApi::Get()->DeleteImage(std::exchange(slot.image, nullptr));
	if (std::exchange(slot.timed, false))
	{
		// Start, first picture done, all done
		u64 ticks[3] = {};
		const u32 first = static_cast<u32>(&slot - m_slots.data()) * 3;
		if (vkGetQueryPoolResults(device, m_queries, first, 3, sizeof(ticks), ticks, 8, VK_QUERY_RESULT_64_BIT) == VK_SUCCESS)
		{
			m_pacer.SetWork(((ticks[1] - ticks[0]) & m_gpu.TickMask()) * m_gpu.NsPerTick());
			Judge(((ticks[2] - ticks[0]) & m_gpu.TickMask()) * m_gpu.NsPerTick() / 1e6);
		}
	}
	return true;
}

/// The system brightens or darkens a picture by the curve it is labelled with. With the label the decoder's own pictures
/// have, ours look the same as without LSFG.
void VideoScreen::Label(int space)
{
	// Video that does not say has the usual curve of video, for the system too.
	const int curve = space & SPACE_TRANSFER_MASK ? space & SPACE_TRANSFER_MASK : SPACE_TRANSFER_VIDEO;
	const int label = (space & SPACE_STANDARD_MASK) | curve | SPACE_RANGE_FULL;
	if (label == m_label || !(space & SPACE_STANDARD_MASK) || !AndroidApi::Get()->SetSpace)
		return;
	if (AndroidApi::Get()->SetSpace(m_window, label) != 0)
		Console.Warning("The window does not take data space 0x%x", label);
	m_label = label;
}

/// Is the GPU quick enough? It rests for a while when it is not, longer each time.
void VideoScreen::Judge(double ms)
{
	m_gpu_ms = m_gpu_ms > 0 ? m_gpu_ms + (ms - m_gpu_ms) / 16 : ms;
	const double period = m_pacer.Period() / 1e6;
	if (period <= 0)
		return;
	// Left to us, LSFG 4 is for a GPU with time to spare: it costs about four times as much as 3.1 and often shows
	// little more.
	const bool may_change = GSConfig.LsfgModel == 2 && m_built && m_interpolator->Lsfg4();
	m_heavy = ms > period * (may_change ? 0.5 : 0.85) ? m_heavy + 1 : m_heavy / 2;
	if (m_heavy < 20)
		return;
	m_heavy = 0;
	if (may_change)
	{
		Console.WriteLn("LSFG 4 needs %.1f ms of the %.1f ms there are, 3.1 goes on", m_gpu_ms, period);
		m_too_slow_for_4 = true;
		m_gpu_ms = 0;
		return;
	}
	m_rest_seconds = std::clamp(m_rest_seconds * 2, 5.0, 60.0);
	m_rest_until = static_cast<double>(Now()) + m_rest_seconds * 1e9;
	Console.Warning("The GPU needs %.1f ms of the %.1f ms there are, rests %.0f s", m_gpu_ms, period, m_rest_seconds);
}

void VideoScreen::BuildInterpolator()
{
	m_builder = std::thread([this, size = m_size] {
		auto made = std::make_unique<Interpolator>(m_gpu);
		if (!made->Load())
		{
			SetWhy(made->Why());
			Console.Error("LSFG: %s", made->Why());
			m_build_failed = true;
			return;
		}
		made->Resize(size);
		m_interpolator = std::move(made);
		m_built = true;
	});
}

void VideoScreen::Work(AImage* image, int fence)
{
	const AndroidApi* const api = AndroidApi::Get();
	const u64 came = Now();
	const VkDevice device = m_gpu.GetDevice();
	const auto give_back = [&](State state) {
		if (fence >= 0)
			close(fence);
		api->DeleteImage(image);
		const std::lock_guard lock(m_mutex);
		m_stats.state = state;
	};

	AHardwareBuffer* buffer = nullptr;
	int64_t due = 0;
	AImageCropRect crop = {};
	int32_t space = m_space;
	api->ImageBuffer(image, &buffer);
	api->ImageTime(image, &due);
	api->ImageCrop(image, &crop);
	if (api->ImageSpace)
	{
		int32_t own = 0;
		if (api->ImageSpace(image, &own) == AMEDIA_OK && (own & SPACE_STANDARD_MASK))
			space = own;
	}
	const int transfer = space & SPACE_TRANSFER_MASK;
	if (transfer == SPACE_TRANSFER_PQ || transfer == SPACE_TRANSFER_HLG)
		return give_back(Hdr);
	if (!m_surface && !TakeWindow())
		return give_back(++m_no_window < 30 ? Starting : Lost);

	Slot& slot = m_slots[m_frame % SLOTS];
	if (!buffer || !Finish(slot, true))
		return give_back(Lost);
	Taken* const taken = Take(buffer, space);
	if (!taken)
		return give_back(Lost);

	AHardwareBuffer_Desc desc = {};
	api->DescribeBuffer(buffer, &desc);
	if (crop.right <= crop.left || crop.bottom <= crop.top)
		crop = {0, 0, static_cast<int>(desc.width), static_cast<int>(desc.height)};
	const u32 w = static_cast<u32>(crop.right - crop.left), h = static_cast<u32>(crop.bottom - crop.top);
	const int turn = m_turn;
	VkExtent2D size = turn & 1 ? VkExtent2D{h, w} : VkExtent2D{w, h};
	if (m_options.longest && m_options.shortest)
	{
		// More than the screen has only costs the GPU time.
		const double scale = std::min(static_cast<double>(m_options.longest) / std::max(w, h), static_cast<double>(m_options.shortest) / std::min(w, h));
		if (scale < 0.95)
			size = {static_cast<u32>(std::lround(size.width * scale / 2)) * 2, static_cast<u32>(std::lround(size.height * scale / 2)) * 2};
	}
	if (!MakePictures(size))
		return give_back(Lost);
	if (m_chain_bad || !m_swap_chain)
	{
		vkDeviceWaitIdle(device);
		DropSwapChain();
		if (!MakeSwapChain())
			return give_back(Lost);
	}
	Label(space);
	Listen();

	// LSFG is built beside the running picture, and again when the picture's size changes.
	const u32 wanted = m_between;
	bool lsfg = wanted > 0 && m_built;
	if (wanted > 0 && !m_built && !m_build_failed && !m_builder.joinable())
		BuildInterpolator();
	if (lsfg)
	{
		GSConfig.LsfgModel = m_model;
		m_interpolator->Resize(m_size);
		if (std::exchange(m_too_slow_for_4, false))
			m_interpolator->UseLighter();
	}
	const bool resting = static_cast<double>(came) < m_rest_until;
	if (m_jump.exchange(false))
	{
		m_pacer.Restart();
		m_cut.Reset();
		if (lsfg)
			m_interpolator->Forget();
	}
	if (resting && lsfg)
	{
		m_interpolator->Forget();
		lsfg = false;
	}
	m_pacer.SetRefresh(m_refresh_ns);
	m_pacer.SetRate(m_fps);
	if (const u64 seen = m_vsync.exchange(0))
		m_pacer.SetClock(seen, static_cast<double>(m_latch));
	m_pacer.SetBetween(lsfg ? wanted : 0);

	// The first command buffer: the picture itself, the motion search and the first picture in between.
	const VkCommandBufferBeginInfo begin = {VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO, nullptr, VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT};
	const u32 query = static_cast<u32>(m_frame % SLOTS) * 3;
	u32 used = 0;
	VkCommandBuffer cmd = slot.commands[used++];
	vkBeginCommandBuffer(cmd, &begin);
	if (m_queries)
	{
		vkCmdResetQueryPool(cmd, m_queries, query, 3);
		vkCmdWriteTimestamp(cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, m_queries, query);
	}
	Barrier(cmd, taken->image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
		VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT,
		m_gpu.ForeignFamily(), m_gpu.QueueFamily());
	Barrier(cmd, *m_picture, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TRANSFER_BIT, 0,
		VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT);
	const float bw = static_cast<float>(desc.width), bh = static_cast<float>(desc.height);
	const Push push = {{crop.left / bw, crop.top / bh}, {w / bw, h / bh},
		{static_cast<s32>(m_size.width), static_cast<s32>(m_size.height)}, turn};
	vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, m_pipeline);
	vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, m_layout, 0, 1, &taken->set, 0, nullptr);
	vkCmdPushConstants(cmd, m_layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(push), &push);
	vkCmdDispatch(cmd, (m_size.width + 7) / 8, (m_size.height + 7) / 8, 1);
	Barrier(cmd, *m_picture, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
		VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT);

	VkSemaphore wait = VK_NULL_HANDLE;
	if (fence >= 0)
	{
		VkImportSemaphoreFdInfoKHR import = {VK_STRUCTURE_TYPE_IMPORT_SEMAPHORE_FD_INFO_KHR, nullptr, slot.decoded,
			VK_SEMAPHORE_IMPORT_TEMPORARY_BIT, VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_SYNC_FD_BIT, fence};
		if (m_gpu.HasFenceImport() && vkImportSemaphoreFdKHR && vkImportSemaphoreFdKHR(device, &import) == VK_SUCCESS)
			wait = slot.decoded; // which owns the fence now
		else
		{
			pollfd p = {fence, POLLIN, 0};
			poll(&p, 1, 100);
			close(fence);
		}
		fence = -1;
	}

	const auto open_next = [&] {
		if (cmd == VK_NULL_HANDLE)
		{
			cmd = slot.commands[used++];
			vkBeginCommandBuffer(cmd, &begin);
		}
	};
	// A player hands its pictures over early, so there is time to look at one first. A stream's delay is too dear.
	if (m_options.due && lsfg)
	{
		bool sent = false;
		if (NewScene(cmd, wait, sent))
		{
			m_interpolator->Forget();
			m_cuts++;
		}
		if (sent)
		{
			wait = VK_NULL_HANDLE;
			cmd = VK_NULL_HANDLE;
			open_next();
		}
	}
	if (lsfg)
		m_interpolator->Add(cmd, *m_picture);
	const Pacer::Plan plan = m_pacer.Next(came, static_cast<u64>(std::max<int64_t>(due, 0)), lsfg && m_interpolator->Ready());

	bool ok = true, first = true;
	for (u32 i = 0; i < plan.count && ok; i++)
	{
		if (!plan.make[i])
			continue;
		const int target = Acquire();
		if (target < 0)
			break;
		open_next();
		// The one picture all of them are made in is free again once the copy before this is done.
		Barrier(cmd, *m_made, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_TRANSFER_BIT, 0,
			VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT);
		m_interpolator->Make(cmd, plan.count, i, 0, *m_made, m_made_view);
		CopyOut(cmd, *m_made, static_cast<u32>(target));
		if (first && m_queries)
			vkCmdWriteTimestamp(cmd, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, m_queries, query + 1);
		ok = SendOff(slot, cmd, static_cast<u32>(target), std::exchange(wait, VK_NULL_HANDLE), VK_NULL_HANDLE);
		cmd = VK_NULL_HANDLE;
		ok = ok && Present(static_cast<u32>(target), plan.at[i], came, std::exchange(first, false), false);
	}
	const int target = ok ? Acquire() : -1;
	open_next();
	if (target >= 0)
		CopyOut(cmd, *m_picture, static_cast<u32>(target));
	if (m_queries)
		vkCmdWriteTimestamp(cmd, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, m_queries, query + 2);
	slot.image = image;
	slot.timed = m_queries && !first; // else the middle one was never written
	vkResetFences(device, 1, &slot.fence);
	slot.busy = SendOff(slot, cmd, target < 0 ? ~0u : static_cast<u32>(target), wait, slot.fence);
	if (!slot.busy)
	{
		// The device is gone, or as good as.
		vkDeviceWaitIdle(device);
		slot.image = nullptr;
		slot.timed = false;
		return give_back(Lost);
	}
	if (target >= 0)
		Present(static_cast<u32>(target), plan.real_at, came, first, true);
	m_frame++;

	m_count_in++;
	const u64 span = came - m_count_from;
	const std::lock_guard lock(m_mutex);
	m_stats.state = wanted == 0 ? Off : m_build_failed ? Failed : !m_built ? Starting : resting ? Resting :
		m_pacer.Period() > 0 && m_pacer.Period() < m_pacer.Refresh() * 1.5             ? NoRoom : Running;
	m_stats.taken++;
	m_stats.cuts = m_cuts;
	m_stats.lsfg4 = lsfg && m_interpolator->Lsfg4();
	if (span > 1'000'000'000ull)
	{
		if (m_count_from && span < 3'000'000'000ull)
		{
			m_stats.in_fps = m_count_in * 1e9f / span;
			m_stats.out_fps = m_count_out * 1e9f / span;
		}
		m_count_from = came;
		m_count_in = m_count_out = 0;
		if (m_stats.state == Running && m_rest_seconds > 0 && static_cast<double>(came) > m_rest_until + 120e9)
			m_rest_seconds = 0;
	}
	// A player's hold stays the same over a cut, where nothing goes in between.
	const bool busy = plan.count || (m_options.due && lsfg);
	m_stats.gpu_ms = busy ? static_cast<float>(m_gpu_ms) : 0;
	m_stats.hold_ms = busy ? static_cast<float>(m_pacer.Hold() / 1e6) : 0;
	m_stats.lead_ms = static_cast<float>(m_pacer.Lead() / 1e6);
}

// --- in: the decoder's pictures ------------------------------------------------------------

bool VideoScreen::MakeConverter(const VkAndroidHardwareBufferFormatPropertiesANDROID& format, int space)
{
	const VkDevice device = m_gpu.GetDevice();
	// The driver's own guess at the colours is often BT.601 whatever the video says.
	VkSamplerYcbcrModelConversion model = format.suggestedYcbcrModel;
	VkSamplerYcbcrRange range = format.suggestedYcbcrRange;
	if (model != VK_SAMPLER_YCBCR_MODEL_CONVERSION_RGB_IDENTITY)
	{
		const int standard = space & SPACE_STANDARD_MASK;
		if (standard)
			model = standard == SPACE_STANDARD_709 ? VK_SAMPLER_YCBCR_MODEL_CONVERSION_YCBCR_709 :
				standard == SPACE_STANDARD_2020    ? VK_SAMPLER_YCBCR_MODEL_CONVERSION_YCBCR_2020 :
				                               VK_SAMPLER_YCBCR_MODEL_CONVERSION_YCBCR_601;
		if (space & SPACE_RANGE_MASK)
			range = (space & SPACE_RANGE_MASK) == SPACE_RANGE_FULL ? VK_SAMPLER_YCBCR_RANGE_ITU_FULL : VK_SAMPLER_YCBCR_RANGE_ITU_NARROW;
	}
	const bool linear = format.formatFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_YCBCR_CONVERSION_LINEAR_FILTER_BIT;
	const VkFilter filter = linear ? VK_FILTER_LINEAR : VK_FILTER_NEAREST;
	const VkExternalFormatANDROID external = {VK_STRUCTURE_TYPE_EXTERNAL_FORMAT_ANDROID, nullptr, format.externalFormat};
	const VkSamplerYcbcrConversionCreateInfo yci = {VK_STRUCTURE_TYPE_SAMPLER_YCBCR_CONVERSION_CREATE_INFO, &external,
		VK_FORMAT_UNDEFINED, model, range, format.samplerYcbcrConversionComponents, format.suggestedXChromaOffset,
		format.suggestedYChromaOffset, filter, VK_FALSE};
	if (!Check(vkCreateSamplerYcbcrConversion(device, &yci, nullptr, &m_conversion), "The colour conversion"))
		return false;
	const VkSamplerYcbcrConversionInfo info = {VK_STRUCTURE_TYPE_SAMPLER_YCBCR_CONVERSION_INFO, nullptr, m_conversion};
	VkSamplerCreateInfo sci = {VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO, &info};
	sci.magFilter = sci.minFilter = filter;
	sci.addressModeU = sci.addressModeV = sci.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
	if (!Check(vkCreateSampler(device, &sci, nullptr, &m_sampler), "The sampler"))
		return false;

	const VkDescriptorSetLayoutBinding bindings[] = {
		{0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, &m_sampler},
		{1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}};
	const VkDescriptorSetLayoutCreateInfo lci = {VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO, nullptr, 0, 2, bindings};
	const VkPushConstantRange constants = {VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(Push)};
	bool ok = Check(vkCreateDescriptorSetLayout(device, &lci, nullptr, &m_set_layout), "The set layout");
	const VkPipelineLayoutCreateInfo plci = {VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO, nullptr, 0, 1, &m_set_layout, 1, &constants};
	ok = ok && Check(vkCreatePipelineLayout(device, &plci, nullptr, &m_layout), "The pipeline layout");
	const VkShaderModuleCreateInfo mci = {VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO, nullptr, 0, sizeof(CONVERT_SPV), CONVERT_SPV};
	VkShaderModule module = VK_NULL_HANDLE;
	ok = ok && Check(vkCreateShaderModule(device, &mci, nullptr, &module), "The colour shader");
	const VkComputePipelineCreateInfo cpci = {VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO, nullptr, 0,
		{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0, VK_SHADER_STAGE_COMPUTE_BIT, module, "main"}, m_layout};
	ok = ok && Check(vkCreateComputePipelines(device, VK_NULL_HANDLE, 1, &cpci, nullptr, &m_pipeline), "The colour pipeline");
	if (module)
		vkDestroyShaderModule(device, module, nullptr);
	// A sampler with a conversion can count as up to three descriptors.
	const VkDescriptorPoolSize sizes[] = {{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 32 * 3}, {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 32}};
	const VkDescriptorPoolCreateInfo dci = {VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO, nullptr,
		VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT, 32, 2, sizes};
	ok = ok && Check(vkCreateDescriptorPool(device, &dci, nullptr, &m_sets), "The descriptor pool");
	m_external_format = format.externalFormat;
	m_format = format.format;
	m_converter_space = space;
	Console.WriteLn("Decoder pictures: external format 0x%llx, format %d, data space 0x%x, colours %d, range %d, %s chroma",
		static_cast<unsigned long long>(format.externalFormat), format.format, space, model, range, linear ? "smooth" : "plain");
	return ok;
}

void VideoScreen::DropConverter()
{
	const VkDevice device = m_gpu.GetDevice();
	for (Taken& taken : m_taken)
		Drop(taken);
	m_taken.clear();
	if (m_sets)
		vkDestroyDescriptorPool(device, std::exchange(m_sets, VK_NULL_HANDLE), nullptr);
	if (m_pipeline)
		vkDestroyPipeline(device, std::exchange(m_pipeline, VK_NULL_HANDLE), nullptr);
	if (m_layout)
		vkDestroyPipelineLayout(device, std::exchange(m_layout, VK_NULL_HANDLE), nullptr);
	if (m_set_layout)
		vkDestroyDescriptorSetLayout(device, std::exchange(m_set_layout, VK_NULL_HANDLE), nullptr);
	if (m_sampler)
		vkDestroySampler(device, std::exchange(m_sampler, VK_NULL_HANDLE), nullptr);
	if (m_conversion)
		vkDestroySamplerYcbcrConversion(device, std::exchange(m_conversion, VK_NULL_HANDLE), nullptr);
}

void VideoScreen::Drop(Taken& taken)
{
	const VkDevice device = m_gpu.GetDevice();
	if (taken.set)
		vkFreeDescriptorSets(device, m_sets, 1, &taken.set);
	if (taken.view)
		vkDestroyImageView(device, taken.view, nullptr);
	if (taken.image)
		vkDestroyImage(device, taken.image, nullptr);
	if (taken.memory)
		vkFreeMemory(device, taken.memory, nullptr);
	if (taken.buffer)
		AndroidApi::Get()->ReleaseBuffer(taken.buffer);
	taken = {};
}

VideoScreen::Taken* VideoScreen::Take(AHardwareBuffer* buffer, int space)
{
	const VkDevice device = m_gpu.GetDevice();
	for (Taken& taken : m_taken)
		if (taken.buffer == buffer && m_converter_space == space)
		{
			taken.used = m_frame;
			return &taken;
		}

	VkAndroidHardwareBufferFormatPropertiesANDROID format = {VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_FORMAT_PROPERTIES_ANDROID};
	VkAndroidHardwareBufferPropertiesANDROID properties = {VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID, &format};
	if (!Check(vkGetAndroidHardwareBufferPropertiesANDROID(device, buffer, &properties), "A look at the decoder's picture"))
		return nullptr;
	if (!m_pipeline || format.externalFormat != m_external_format || space != m_converter_space)
	{
		vkDeviceWaitIdle(device);
		DropConverter();
		if (!MakeConverter(format, space))
			return nullptr;
	}
	if (m_taken.size() >= 30)
	{
		// The decoder has new buffers; the old ones only hold memory.
		vkDeviceWaitIdle(device);
		for (Taken& taken : m_taken)
			Drop(taken);
		m_taken.clear();
	}

	Taken t;
	t.used = m_frame;
	AHardwareBuffer_Desc desc = {};
	AndroidApi::Get()->DescribeBuffer(buffer, &desc);
	const VkExternalFormatANDROID external = {VK_STRUCTURE_TYPE_EXTERNAL_FORMAT_ANDROID, nullptr, format.externalFormat};
	const VkExternalMemoryImageCreateInfo memory = {VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_IMAGE_CREATE_INFO, &external,
		VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID};
	const VkImageCreateInfo ici = {VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO, &memory, 0, VK_IMAGE_TYPE_2D, VK_FORMAT_UNDEFINED,
		{desc.width, desc.height, 1}, 1, 1, VK_SAMPLE_COUNT_1_BIT, VK_IMAGE_TILING_OPTIMAL, VK_IMAGE_USAGE_SAMPLED_BIT};
	if (!Check(vkCreateImage(device, &ici, nullptr, &t.image), "The decoder's image"))
		return nullptr;
	AndroidApi::Get()->AcquireBuffer(buffer);
	t.buffer = buffer;
	const VkMemoryDedicatedAllocateInfo dedicated = {VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO, nullptr, t.image};
	const VkImportAndroidHardwareBufferInfoANDROID import = {VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID, &dedicated, buffer};
	u32 type = 0;
	while (type < 31 && !(properties.memoryTypeBits & (1u << type)))
		type++;
	const VkMemoryAllocateInfo mai = {VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, &import, properties.allocationSize, type};
	const VkSamplerYcbcrConversionInfo conversion = {VK_STRUCTURE_TYPE_SAMPLER_YCBCR_CONVERSION_INFO, nullptr, m_conversion};
	VkImageViewCreateInfo vci = {VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO, &conversion, 0, t.image, VK_IMAGE_VIEW_TYPE_2D,
		VK_FORMAT_UNDEFINED, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}};
	const VkDescriptorSetAllocateInfo dai = {VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO, nullptr, m_sets, 1, &m_set_layout};
	if (!Check(vkAllocateMemory(device, &mai, nullptr, &t.memory), "The decoder's memory") ||
		!Check(vkBindImageMemory(device, t.image, t.memory, 0), "Binding the decoder's memory") ||
		!Check(vkCreateImageView(device, &vci, nullptr, &t.view), "The decoder's view") ||
		!Check(vkAllocateDescriptorSets(device, &dai, &t.set), "A descriptor set"))
	{
		Drop(t);
		return nullptr;
	}
	const VkDescriptorImageInfo source = {m_sampler, t.view, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
	const VkWriteDescriptorSet write = {VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, t.set, 0, 0, 1,
		VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, &source};
	vkUpdateDescriptorSets(device, 1, &write, 0, nullptr);
	if (m_picture_view)
	{
		const VkDescriptorImageInfo result = {VK_NULL_HANDLE, m_picture_view, VK_IMAGE_LAYOUT_GENERAL};
		const VkWriteDescriptorSet to = {VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, t.set, 1, 0, 1,
			VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &result};
		vkUpdateDescriptorSets(device, 1, &to, 0, nullptr);
	}
	m_taken.push_back(t);
	return &m_taken.back();
}

bool VideoScreen::MakePictures(VkExtent2D size)
{
	if (m_picture_view && size.width == m_size.width && size.height == m_size.height)
		return true;
	const VkDevice device = m_gpu.GetDevice();
	vkDeviceWaitIdle(device);
	if (m_picture_view)
		vkDestroyImageView(device, std::exchange(m_picture_view, VK_NULL_HANDLE), nullptr);
	if (m_made_view)
		vkDestroyImageView(device, std::exchange(m_made_view, VK_NULL_HANDLE), nullptr);
	m_size = size;
	m_chain_bad = true;
	const VkImageCreateInfo ici = {VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO, nullptr, 0, VK_IMAGE_TYPE_2D, FORMAT,
		{size.width, size.height, 1}, 1, 1, VK_SAMPLE_COUNT_1_BIT, VK_IMAGE_TILING_OPTIMAL,
		VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT};
	const auto make = [&](Vulkan::vk::Image& image, VkImageView& view) {
		image = m_memory->CreateImage(ici);
		if (!image)
			return false;
		const VkImageViewCreateInfo vci = {VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO, nullptr, 0, *image,
			VK_IMAGE_VIEW_TYPE_2D, FORMAT, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}};
		return Check(vkCreateImageView(device, &vci, nullptr, &view), "A picture's view");
	};
	if (!make(m_picture, m_picture_view) || !make(m_made, m_made_view))
		return false;
	const VkDescriptorImageInfo result = {VK_NULL_HANDLE, m_picture_view, VK_IMAGE_LAYOUT_GENERAL};
	for (const Taken& taken : m_taken)
	{
		const VkWriteDescriptorSet to = {VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, taken.set, 1, 0, 1,
			VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &result};
		vkUpdateDescriptorSets(device, 1, &to, 0, nullptr);
	}
	if (m_look_set)
		PointLook();
	return true;
}

// --- cuts ----------------------------------------------------------------------------------

bool VideoScreen::MakeLook()
{
	const VkDevice device = m_gpu.GetDevice();
	const VkBufferCreateInfo bci = {VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO, nullptr, 0, Cut::CELLS * sizeof(u32), VK_BUFFER_USAGE_STORAGE_BUFFER_BIT};
	const VmaAllocationCreateInfo aci = {VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT | VMA_ALLOCATION_CREATE_MAPPED_BIT, VMA_MEMORY_USAGE_AUTO};
	VmaAllocationInfo info = {};
	bool ok = Check(vmaCreateBuffer(m_gpu.Allocator(), &bci, &aci, &m_cells, &m_cells_memory, &info), "The buffer for cuts");
	m_cells_at = static_cast<const u32*>(info.pMappedData);
	const VkDescriptorSetLayoutBinding bindings[] = {
		{0, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
		{1, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}};
	const VkDescriptorSetLayoutCreateInfo lci = {VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO, nullptr, 0, 2, bindings};
	ok = ok && m_cells_at && Check(vkCreateDescriptorSetLayout(device, &lci, nullptr, &m_look_set_layout), "The set layout for cuts");
	const VkPipelineLayoutCreateInfo plci = {VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO, nullptr, 0, 1, &m_look_set_layout};
	ok = ok && Check(vkCreatePipelineLayout(device, &plci, nullptr, &m_look_layout), "The pipeline layout for cuts");
	const VkShaderModuleCreateInfo mci = {VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO, nullptr, 0, sizeof(LOOK_SPV), LOOK_SPV};
	VkShaderModule module = VK_NULL_HANDLE;
	ok = ok && Check(vkCreateShaderModule(device, &mci, nullptr, &module), "The shader for cuts");
	const VkComputePipelineCreateInfo cpci = {VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO, nullptr, 0,
		{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0, VK_SHADER_STAGE_COMPUTE_BIT, module, "main"}, m_look_layout};
	ok = ok && Check(vkCreateComputePipelines(device, VK_NULL_HANDLE, 1, &cpci, nullptr, &m_look_pipeline), "The pipeline for cuts");
	if (module)
		vkDestroyShaderModule(device, module, nullptr);
	const VkDescriptorPoolSize sizes[] = {{VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1}, {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1}};
	const VkDescriptorPoolCreateInfo dci = {VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO, nullptr, 0, 1, 2, sizes};
	ok = ok && Check(vkCreateDescriptorPool(device, &dci, nullptr, &m_look_sets), "The descriptor pool for cuts");
	const VkDescriptorSetAllocateInfo dai = {VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO, nullptr, m_look_sets, 1, &m_look_set_layout};
	ok = ok && Check(vkAllocateDescriptorSets(device, &dai, &m_look_set), "The descriptor set for cuts");
	const VkFenceCreateInfo fci = {VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
	ok = ok && Check(vkCreateFence(device, &fci, nullptr, &m_looked), "The fence for cuts");
	if (ok)
		PointLook();
	return ok;
}

void VideoScreen::PointLook()
{
	const VkDescriptorImageInfo picture = {VK_NULL_HANDLE, m_picture_view, VK_IMAGE_LAYOUT_GENERAL};
	const VkDescriptorBufferInfo cells = {m_cells, 0, VK_WHOLE_SIZE};
	const VkWriteDescriptorSet to[] = {
		{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, m_look_set, 0, 0, 1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &picture},
		{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, m_look_set, 1, 0, 1, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, nullptr, &cells}};
	vkUpdateDescriptorSets(m_gpu.GetDevice(), 2, to, 0, nullptr);
}

void VideoScreen::DropLook()
{
	const VkDevice device = m_gpu.GetDevice();
	if (m_looked)
		vkDestroyFence(device, std::exchange(m_looked, VK_NULL_HANDLE), nullptr);
	if (m_look_sets)
		vkDestroyDescriptorPool(device, std::exchange(m_look_sets, VK_NULL_HANDLE), nullptr);
	if (m_look_pipeline)
		vkDestroyPipeline(device, std::exchange(m_look_pipeline, VK_NULL_HANDLE), nullptr);
	if (m_look_layout)
		vkDestroyPipelineLayout(device, std::exchange(m_look_layout, VK_NULL_HANDLE), nullptr);
	if (m_look_set_layout)
		vkDestroyDescriptorSetLayout(device, std::exchange(m_look_set_layout, VK_NULL_HANDLE), nullptr);
	if (m_cells)
		vmaDestroyBuffer(m_gpu.Allocator(), std::exchange(m_cells, VK_NULL_HANDLE), m_cells_memory);
	m_look_set = VK_NULL_HANDLE;
}

/// Sends `cmd` with the picture off, waits for its few colours and compares them with the last picture's.
bool VideoScreen::NewScene(VkCommandBuffer cmd, VkSemaphore wait, bool& sent)
{
	const VkDevice device = m_gpu.GetDevice();
	if (m_look_failed || (!m_look_pipeline && !MakeLook()))
	{
		m_look_failed = true;
		return false;
	}
	Barrier(cmd, *m_picture, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
		VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
	vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, m_look_pipeline);
	vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, m_look_layout, 0, 1, &m_look_set, 0, nullptr);
	vkCmdDispatch(cmd, Cut::COLUMNS, Cut::ROWS, 1);
	const VkBufferMemoryBarrier ready = {VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER, nullptr, VK_ACCESS_SHADER_WRITE_BIT,
		VK_ACCESS_HOST_READ_BIT, VK_QUEUE_FAMILY_IGNORED, VK_QUEUE_FAMILY_IGNORED, m_cells, 0, VK_WHOLE_SIZE};
	vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, 0, nullptr, 1, &ready, 0, nullptr);
	vkResetFences(device, 1, &m_looked);
	sent = true;
	if (!SendOff(m_slots[m_frame % SLOTS], cmd, ~0u, wait, m_looked))
		return false;
	if (vkWaitForFences(device, 1, &m_looked, VK_TRUE, WAIT_NS) != VK_SUCCESS)
	{
		// The fence may still be in use, so there is no second try.
		vkDeviceWaitIdle(device);
		m_look_failed = true;
		return false;
	}
	vmaInvalidateAllocation(m_gpu.Allocator(), m_cells_memory, 0, VK_WHOLE_SIZE);
	return m_cut.Next(m_cells_at);
}

// --- out: the window -----------------------------------------------------------------------

bool VideoScreen::MakeSwapChain()
{
	m_label = -1;
	const VkDevice device = m_gpu.GetDevice();
	VkSurfaceCapabilitiesKHR can = {};
	if (!Check(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(m_gpu.Physical(), m_surface, &can), "A look at the window"))
		return false;
	// At the picture's own size: the screen's hardware scales it, as it does for the decoder itself.
	m_swap_size = {std::clamp(m_size.width, can.minImageExtent.width, std::max(1u, can.maxImageExtent.width)),
		std::clamp(m_size.height, can.minImageExtent.height, std::max(1u, can.maxImageExtent.height))};
	// Pictures wait in here for their refresh. A player's come up to 50 ms early.
	u32 count = can.minImageCount + 2 * std::max(1u, m_between.load()) + (m_options.due ? 2 : 0);
	if (can.maxImageCount)
		count = std::min(count, can.maxImageCount);
	const VkCompositeAlphaFlagBitsKHR alpha = can.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR ?
		VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR : VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;
	const VkSwapchainCreateInfoKHR ci = {VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR, nullptr, 0, m_surface, count, FORMAT,
		VK_COLOR_SPACE_SRGB_NONLINEAR_KHR, m_swap_size, 1, VK_IMAGE_USAGE_TRANSFER_DST_BIT, VK_SHARING_MODE_EXCLUSIVE, 0, nullptr,
		can.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR ? VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR : can.currentTransform,
		alpha, VK_PRESENT_MODE_FIFO_KHR, VK_TRUE, VK_NULL_HANDLE};
	if (!Check(vkCreateSwapchainKHR(device, &ci, nullptr, &m_swap_chain), "The swap chain"))
		return false;
	u32 n = 0;
	vkGetSwapchainImagesKHR(device, m_swap_chain, &n, nullptr);
	std::vector<VkImage> images(n);
	vkGetSwapchainImagesKHR(device, m_swap_chain, &n, images.data());
	const VkSemaphoreCreateInfo semaphore = {VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
	for (const VkImage image : images)
	{
		Target t = {image};
		vkCreateSemaphore(device, &semaphore, nullptr, &t.done);
		m_targets.push_back(t);
	}
	m_sent.clear();
	m_chain_bad = false;
	Console.WriteLn("Window: %u pictures of %ux%u", n, m_swap_size.width, m_swap_size.height);
	return n > 0;
}

void VideoScreen::DropSwapChain()
{
	const VkDevice device = m_gpu.GetDevice();
	if (m_swap_chain)
		vkDestroySwapchainKHR(device, std::exchange(m_swap_chain, VK_NULL_HANDLE), nullptr);
	for (const Target& t : m_targets)
		vkDestroySemaphore(device, t.done, nullptr);
	m_targets.clear();
}

/// The next picture of the window, ready to be drawn on, or -1. Waited for here and not on the GPU: a wait on the
/// acquire semaphore is what some Adreno drivers fall over.
int VideoScreen::Acquire()
{
	const VkDevice device = m_gpu.GetDevice();
	u32 index = 0;
	const VkResult r = vkAcquireNextImageKHR(device, m_swap_chain, WAIT_NS, VK_NULL_HANDLE, m_acquired, &index);
	if (r != VK_SUCCESS && r != VK_SUBOPTIMAL_KHR)
	{
		m_chain_bad |= r != VK_TIMEOUT && r != VK_NOT_READY;
		return -1;
	}
	if (vkWaitForFences(device, 1, &m_acquired, VK_TRUE, WAIT_NS) != VK_SUCCESS)
	{
		// It may still come, so this fence cannot be used again.
		const VkFenceCreateInfo fci = {VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
		vkDeviceWaitIdle(device);
		vkDestroyFence(device, m_acquired, nullptr);
		vkCreateFence(device, &fci, nullptr, &m_acquired);
		m_chain_bad = true;
		return -1;
	}
	vkResetFences(device, 1, &m_acquired);
	return static_cast<int>(index);
}

void VideoScreen::CopyOut(VkCommandBuffer cmd, VkImage from, u32 target)
{
	const VkImage to = m_targets[target].image;
	Barrier(cmd, to, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_PIPELINE_STAGE_TRANSFER_BIT, 0,
		VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
	if (m_swap_size.width == m_size.width && m_swap_size.height == m_size.height)
	{
		const VkImageCopy whole = {{VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {},
			{m_size.width, m_size.height, 1}};
		vkCmdCopyImage(cmd, from, VK_IMAGE_LAYOUT_GENERAL, to, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &whole);
	}
	else
	{
		VkImageBlit blit = {{VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {}};
		blit.srcOffsets[1] = {static_cast<s32>(m_size.width), static_cast<s32>(m_size.height), 1};
		blit.dstOffsets[1] = {static_cast<s32>(m_swap_size.width), static_cast<s32>(m_swap_size.height), 1};
		vkCmdBlitImage(cmd, from, VK_IMAGE_LAYOUT_GENERAL, to, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &blit, VK_FILTER_LINEAR);
	}
	Barrier(cmd, to, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR, VK_PIPELINE_STAGE_TRANSFER_BIT,
		VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, 0);
}

bool VideoScreen::SendOff(Slot&, VkCommandBuffer cmd, u32 target, VkSemaphore wait, VkFence fence)
{
	if (!Check(vkEndCommandBuffer(cmd), "Recording"))
		return false;
	const VkPipelineStageFlags stage = VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT;
	VkSubmitInfo submit = {VK_STRUCTURE_TYPE_SUBMIT_INFO, nullptr, wait ? 1u : 0u, &wait, &stage, 1, &cmd};
	if (target != ~0u)
	{
		submit.signalSemaphoreCount = 1;
		submit.pSignalSemaphores = &m_targets[target].done;
	}
	return Check(vkQueueSubmit(m_gpu.Queue(), 1, &submit, fence), "Sending work to the GPU");
}

bool VideoScreen::Present(u32 target, u64 when, u64 came, bool first, bool real)
{
	const VkPresentTimeGOOGLE time = {++m_present_id, when};
	const VkPresentTimesInfoGOOGLE times = {VK_STRUCTURE_TYPE_PRESENT_TIMES_INFO_GOOGLE, nullptr, 1, &time};
	const VkPresentInfoKHR info = {VK_STRUCTURE_TYPE_PRESENT_INFO_KHR, m_gpu.HasDisplayTiming() ? &times : nullptr, 1,
		&m_targets[target].done, 1, &m_swap_chain, &target};
	const VkResult r = vkQueuePresentKHR(m_gpu.Queue(), &info);
	if (r != VK_SUCCESS && r != VK_SUBOPTIMAL_KHR)
	{
		m_chain_bad = true;
		return false;
	}
	m_count_out++;
	if (m_gpu.HasDisplayTiming())
	{
		if (m_sent.size() > 200)
			m_sent.erase(m_sent.begin(), m_sent.begin() + 100);
		m_sent.push_back({m_present_id, came, when, first, real});
	}
	return true;
}

/// What the screen says about the pictures sent before.
void VideoScreen::Listen()
{
	if (!m_gpu.HasDisplayTiming() || !vkGetPastPresentationTimingGOOGLE)
		return;
	VkPastPresentationTimingGOOGLE past[16];
	u32 n = std::size(past);
	const VkResult r = vkGetPastPresentationTimingGOOGLE(m_gpu.GetDevice(), m_swap_chain, &n, past);
	if (r != VK_SUCCESS && r != VK_INCOMPLETE)
		return;
	for (u32 i = 0; i < n; i++)
	{
		size_t at = 0;
		while (at < m_sent.size() && m_sent[at].id != past[i].presentID)
			at++;
		if (at == m_sent.size())
			continue;
		// Those before it that were never reported were never seen.
		for (size_t k = 0; k < at; k++)
		{
			m_pacer.Dropped(m_sent[k].first && m_sent[k].wanted);
			const std::lock_guard lock(m_mutex);
			m_stats.dropped++;
		}
		const Sent s = m_sent[at];
		m_sent.erase(m_sent.begin(), m_sent.begin() + static_cast<std::ptrdiff_t>(at) + 1);
		if (s.real && past[i].actualPresentTime > s.came)
		{
			const float ms = static_cast<float>(past[i].actualPresentTime - s.came) / 1e6f;
			const std::lock_guard lock(m_mutex);
			m_stats.screen_ms += m_stats.screen_ms > 0 ? (ms - m_stats.screen_ms) / 32 : ms;
		}
		m_pacer.Shown(s.came, s.wanted, past[i].actualPresentTime, past[i].earliestPresentTime, static_cast<double>(past[i].presentMargin), s.first);
	}
}

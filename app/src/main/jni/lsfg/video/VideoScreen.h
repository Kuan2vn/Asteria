// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "Cut.h"
#include "Interpolator.h"
#include "Pacer.h"

#include <android/native_window.h>
#include <media/NdkImageReader.h>

#include <atomic>
#include <condition_variable>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

/// Takes the pictures of a video decoder in and shows them on a window with LSFG pictures in between.
class VideoScreen
{
public:
	struct Options
	{
		int width = 0, height = 0;
		double refresh_ns = 0;
		double fps = 0; ///< 0 = unknown
		u32 between = 1;
		/// The decoder's pictures carry the time they are due, as a player's do. The window may then still belong to the
		/// decoder: it is taken with the first picture that comes in here instead.
		bool due = false;
		u32 longest = 0, shortest = 0; ///< larger pictures are made smaller to fit, 0 = as they are
	};
	enum State : int
	{
		Starting, ///< pictures are shown, LSFG is being built
		Running,
		Resting, ///< the GPU was too slow, it tries again by itself
		NoRoom, ///< the source is as fast as the screen
		Off, ///< switched off, pictures pass through
		Failed, ///< LSFG cannot run, pictures pass through; see Why()
		Lost, ///< nothing is shown any more, the owner has to go back to its own way
		Hdr, ///< an HDR picture came, which this cannot show; the owner has to go back to its own way
	};
	struct Stats
	{
		State state;
		float in_fps, out_fps, gpu_ms, hold_ms, lead_ms;
		float screen_ms; ///< from a picture's arrival until it is seen, 0 when the screen does not tell
		u32 dropped, taken, cuts;
		bool lsfg4; ///< LSFG 4 makes them, not 3.1
	};

	/// nullptr with `why` set when it cannot run here. `window` is kept until the end.
	static std::unique_ptr<VideoScreen> Open(ANativeWindow* window, const Options& options, std::string& why);
	~VideoScreen();

	ANativeWindow* Input() const { return m_input; }
	void SetBetween(u32 count) { m_between = std::min(count, Pacer::MAX_BETWEEN); }
	void SetRefresh(double ns) { m_refresh_ns = ns; }
	/// As GSConfig.LsfgModel.
	void SetModel(u32 model) { m_model = model; }
	void SetFps(double fps) { m_fps = fps; }
	void SetTurn(int quarters) { m_turn = quarters & 3; }
	/// ADataSpace of the pictures, 0 = ask the picture or the driver.
	void SetDataSpace(int space) { m_space = space; }
	/// The next picture does not follow the last one.
	void Jump() { m_jump = true; }
	Stats GetStats();
	std::string Why();

private:
	static constexpr u32 SLOTS = 3;
	struct Taken ///< a decoder's buffer as a Vulkan image
	{
		AHardwareBuffer* buffer = nullptr;
		VkImage image = VK_NULL_HANDLE;
		VkDeviceMemory memory = VK_NULL_HANDLE;
		VkImageView view = VK_NULL_HANDLE;
		VkDescriptorSet set = VK_NULL_HANDLE;
		u64 used = 0;
	};
	struct Slot
	{
		std::array<VkCommandBuffer, Pacer::MAX_BETWEEN + 2> commands{};
		VkFence fence = VK_NULL_HANDLE;
		VkSemaphore decoded = VK_NULL_HANDLE; ///< the decoder's fence, imported
		AImage* image = nullptr; ///< given back when the fence is through
		bool busy = false, timed = false;
	};
	struct Target
	{
		VkImage image = VK_NULL_HANDLE;
		VkSemaphore done = VK_NULL_HANDLE;
	};
	struct Sent
	{
		u32 id;
		u64 came, wanted;
		bool first, real;
	};

	explicit VideoScreen(const Options& options);
	bool Start(ANativeWindow* window, std::string& why);
	bool TakeWindow();
	void Run();
	void Work(AImage* image, int fence);
	bool MakeSwapChain();
	void DropSwapChain();
	bool MakeConverter(const VkAndroidHardwareBufferFormatPropertiesANDROID& format, int space);
	void DropConverter();
	Taken* Take(AHardwareBuffer* buffer, int space);
	void Drop(Taken& taken);
	bool MakePictures(VkExtent2D size);
	bool MakeLook();
	void DropLook();
	void PointLook();
	bool NewScene(VkCommandBuffer cmd, VkSemaphore wait, bool& sent);
	bool Finish(Slot& slot, bool wait);
	int Acquire();
	void CopyOut(VkCommandBuffer cmd, VkImage from, u32 target);
	bool SendOff(Slot& slot, VkCommandBuffer cmd, u32 target, VkSemaphore wait, VkFence fence);
	bool Present(u32 target, u64 when, u64 came, bool first, bool real);
	void Listen();
	void Tick();
	void Label(int space);
	void Judge(double gpu_ms);
	void BuildInterpolator();
	void SetWhy(std::string why);
	static u64 Now();
	static void OnImage(void* self, AImageReader* reader);

	Options m_options;
	Gpu m_gpu;
	std::optional<Vulkan::MemoryAllocator> m_memory;
	ANativeWindow* m_window = nullptr;
	AImageReader* m_reader = nullptr;
	ANativeWindow* m_input = nullptr;

	VkSurfaceKHR m_surface = VK_NULL_HANDLE;
	VkSwapchainKHR m_swap_chain = VK_NULL_HANDLE;
	VkExtent2D m_swap_size = {};
	std::vector<Target> m_targets;
	VkFence m_acquired = VK_NULL_HANDLE;

	VkCommandPool m_pool = VK_NULL_HANDLE;
	VkQueryPool m_queries = VK_NULL_HANDLE;
	std::array<Slot, SLOTS> m_slots{};
	u64 m_frame = 0;

	u64 m_external_format = 0;
	VkFormat m_format = VK_FORMAT_UNDEFINED;
	int m_converter_space = -1;
	VkSamplerYcbcrConversion m_conversion = VK_NULL_HANDLE;
	VkSampler m_sampler = VK_NULL_HANDLE;
	VkDescriptorSetLayout m_set_layout = VK_NULL_HANDLE;
	VkPipelineLayout m_layout = VK_NULL_HANDLE;
	VkPipeline m_pipeline = VK_NULL_HANDLE;
	VkDescriptorPool m_sets = VK_NULL_HANDLE;
	std::vector<Taken> m_taken;

	VkExtent2D m_size = {}; ///< of the picture shown
	Vulkan::vk::Image m_picture, m_made;
	VkImageView m_picture_view = VK_NULL_HANDLE, m_made_view = VK_NULL_HANDLE;

	/// The picture in a few colours for the CPU, to find cuts.
	VkBuffer m_cells = VK_NULL_HANDLE;
	VmaAllocation m_cells_memory = VK_NULL_HANDLE;
	const u32* m_cells_at = nullptr;
	VkDescriptorSetLayout m_look_set_layout = VK_NULL_HANDLE;
	VkPipelineLayout m_look_layout = VK_NULL_HANDLE;
	VkPipeline m_look_pipeline = VK_NULL_HANDLE;
	VkDescriptorPool m_look_sets = VK_NULL_HANDLE;
	VkDescriptorSet m_look_set = VK_NULL_HANDLE;
	VkFence m_looked = VK_NULL_HANDLE;
	bool m_look_failed = false;
	Cut m_cut;
	u32 m_cuts = 0;
	u32 m_no_window = 0; ///< pictures lost because the window was not free yet

	Pacer m_pacer;
	std::atomic<u32> m_model = 0;
	bool m_too_slow_for_4 = false;
	std::unique_ptr<Interpolator> m_interpolator; ///< used by the thread once m_built is set
	std::thread m_builder;
	std::atomic<bool> m_built{false};
	std::atomic<bool> m_build_failed{false};

	std::vector<Sent> m_sent;
	u32 m_present_id = 0;
	u32 m_heavy = 0, m_rest = 0;
	double m_rest_until = 0, m_rest_seconds = 0;
	double m_gpu_ms = 0;
	u64 m_count_from = 0;
	u32 m_count_in = 0, m_count_out = 0;
	bool m_chain_bad = false;

	std::atomic<u32> m_between{1};
	std::atomic<double> m_refresh_ns{0}, m_fps{0};
	std::atomic<int> m_turn{0}, m_space{0};
	std::atomic<bool> m_jump{false};

	std::mutex m_mutex;
	std::condition_variable m_wake;
	u32 m_waiting = 0;
	bool m_stop = false;
	Stats m_stats{};
	std::string m_why;
	std::thread m_thread;
	int m_label = -1; ///< the data space the window was told last
	std::thread m_ticker; ///< asks the system for its vsync clock now and then
	std::condition_variable m_ticker_wake;
	std::atomic<u64> m_vsync{0}, m_latch{0};
};

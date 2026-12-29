// SPDX-License-Identifier: GPL-3.0-or-later
#include "Config.h"
#include "GS/GSCacheFile.h"
#include "GS/Renderers/Vulkan/VKLoader.h"
#include "common/Console.h"
#include "common/FileSystem.h"

#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <system_error>

#ifdef __ANDROID__
#include <android/log.h>
#include <dlfcn.h>
#elif defined(_WIN32)
#include <windows.h>
#endif

LsfgConfig GSConfig;
namespace EmuFolders
{
	std::string Cache;
}

namespace
{
	void Log(int level, const char* format, va_list args)
	{
#ifdef __ANDROID__
		__android_log_vprint(level, "Lsfg", format, args);
#else
		(void)level;
		std::vfprintf(stderr, format, args);
		std::fputc('\n', stderr);
#endif
	}
} // namespace

#define LSFG_LOG(name, level) \
	void LsfgConsole::name(const char* format, ...) const \
	{ \
		va_list args; \
		va_start(args, format); \
		Log(level, format, args); \
		va_end(args); \
	}
LSFG_LOG(WriteLn, 4)
LSFG_LOG(Warning, 5)
LSFG_LOG(Error, 6)

// --- files ---------------------------------------------------------------------------------

namespace fs = std::filesystem;

bool FileSystem::StatFile(const char* path, FILESYSTEM_STAT_DATA* out)
{
	std::error_code e;
	const auto size = fs::file_size(path, e);
	if (e)
		return false;
	const auto time = fs::last_write_time(path, e);
	if (e)
		return false;
	out->Size = static_cast<s64>(size);
	out->ModificationTime = static_cast<s64>(time.time_since_epoch().count());
	return true;
}

bool FileSystem::FileExists(const char* path)
{
	std::error_code e;
	return fs::is_regular_file(path, e);
}

bool FileSystem::DeleteFilePath(const char* path)
{
	std::error_code e;
	return fs::remove(path, e);
}

std::optional<std::vector<u8>> FileSystem::ReadBinaryFile(const char* path)
{
	std::FILE* f = std::fopen(path, "rb");
	if (!f)
		return std::nullopt;
	std::vector<u8> data;
	std::error_code e;
	const auto size = fs::file_size(path, e);
	// Far above any Lossless.dll; a wrong pick must not fill the memory.
	bool ok = !e && size <= 256u * 1024u * 1024u;
	if (ok)
	{
		data.resize(static_cast<size_t>(size));
		ok = std::fread(data.data(), 1, data.size(), f) == data.size();
	}
	std::fclose(f);
	return ok ? std::optional(std::move(data)) : std::nullopt;
}

namespace GSCacheFile
{
	namespace
	{
		struct Header
		{
			u32 magic, kind;
			u64 stamp, size, checksum;
		};
		constexpr u32 MAGIC = 0x3146534C; // "LSF1"
	} // namespace

	Digest Hash(const void* data, size_t size)
	{
		u64 h = 0xcbf29ce484222325ull; // FNV-1a
		for (size_t i = 0; i < size; i++)
			h = (h ^ static_cast<const u8*>(data)[i]) * 0x100000001b3ull;
		return h;
	}

	const std::string& GetBuildId()
	{
		// Every build that changes the translation is a new file date of this unit or a new version.
		static const std::string id = LSFG_BUILD_ID;
		return id;
	}

	Stamp& Stamp::Add(std::string_view name, std::string_view value)
	{
		m_text.append(name).append("=").append(value).append(";");
		return *this;
	}

	std::string ShortName(Digest digest)
	{
		char text[17];
		std::snprintf(text, sizeof(text), "%016llx", static_cast<unsigned long long>(digest));
		return std::string(text, 8);
	}

	void PruneOtherIdentities(const std::string& dir, std::string_view prefix, std::string_view current_stem, u32)
	{
		std::error_code e;
		for (const auto& entry : fs::directory_iterator(dir, e))
		{
			const std::string name = entry.path().filename().string();
			if (name.starts_with(prefix) && !name.starts_with(current_stem))
				fs::remove(entry.path(), e);
		}
	}

	bool WriteFramedFile(const std::string& path, Kind kind, const Stamp& stamp, const void* data, size_t size)
	{
		const std::string part = path + ".part";
		std::FILE* f = std::fopen(part.c_str(), "wb");
		if (!f)
			return false;
		const Header h = {MAGIC, kind, stamp.GetDigest(), size, Hash(data, size)};
		const bool ok = std::fwrite(&h, sizeof(h), 1, f) == 1 && std::fwrite(data, 1, size, f) == size;
		const bool closed = std::fclose(f) == 0;
		std::error_code e;
		if (ok && closed)
			fs::rename(part, path, e);
		if (!ok || !closed || e)
		{
			fs::remove(part, e);
			return false;
		}
		return true;
	}

	ReadResult ReadFramedFile(const std::string& path, Kind kind, const Stamp& stamp, std::vector<u8>* payload)
	{
		const std::optional<std::vector<u8>> file = FileSystem::ReadBinaryFile(path.c_str());
		if (!file)
			return ReadResult::Missing;
		Header h;
		if (file->size() < sizeof(h))
			return ReadResult::Damaged;
		std::memcpy(&h, file->data(), sizeof(h));
		if (h.magic != MAGIC || h.kind != kind || h.stamp != stamp.GetDigest() || h.size != file->size() - sizeof(h) ||
			h.checksum != Hash(file->data() + sizeof(h), static_cast<size_t>(h.size)))
			return ReadResult::Damaged;
		payload->assign(file->begin() + sizeof(h), file->end());
		return ReadResult::Ok;
	}
} // namespace GSCacheFile

// --- Vulkan --------------------------------------------------------------------------------

#define LSFG_VK_DEFINE(name) PFN_##name name = nullptr;
PFN_vkGetInstanceProcAddr vkGetInstanceProcAddr = nullptr;
LSFG_VK_GLOBAL(LSFG_VK_DEFINE)
LSFG_VK_INSTANCE(LSFG_VK_DEFINE)
LSFG_VK_SURFACE(LSFG_VK_DEFINE)
LSFG_VK_DEVICE(LSFG_VK_DEFINE)
LSFG_VK_DEVICE_OPTIONAL(LSFG_VK_DEFINE)
#ifdef __ANDROID__
LSFG_VK_DEFINE(vkCreateAndroidSurfaceKHR)
LSFG_VK_DEFINE(vkGetAndroidHardwareBufferPropertiesANDROID)
#endif

bool LsfgLoadVulkanLibrary()
{
	if (vkGetInstanceProcAddr)
		return true;
#ifdef __ANDROID__
	void* lib = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
	if (lib)
		vkGetInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(lib, "vkGetInstanceProcAddr"));
#elif defined(_WIN32)
	HMODULE lib = LoadLibraryA("vulkan-1.dll");
	if (lib)
		vkGetInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(GetProcAddress(lib, "vkGetInstanceProcAddr"));
#endif
	if (!vkGetInstanceProcAddr)
		return false;
#define LSFG_VK_LOAD(name) \
	name = reinterpret_cast<PFN_##name>(vkGetInstanceProcAddr(VK_NULL_HANDLE, #name)); \
	ok &= name != nullptr;
	bool ok = true;
	LSFG_VK_GLOBAL(LSFG_VK_LOAD)
#undef LSFG_VK_LOAD
	return ok;
}

bool LsfgLoadVulkanInstance(VkInstance instance)
{
	bool ok = true;
#define LSFG_VK_LOAD(name) name = reinterpret_cast<PFN_##name>(vkGetInstanceProcAddr(instance, #name));
#define LSFG_VK_NEED(name) \
	LSFG_VK_LOAD(name) \
	if (!name) \
	{ \
		Console.Error("Vulkan has no %s", #name); \
		ok = false; \
	}
	LSFG_VK_INSTANCE(LSFG_VK_NEED)
	LSFG_VK_SURFACE(LSFG_VK_LOAD)
#ifdef __ANDROID__
	LSFG_VK_LOAD(vkCreateAndroidSurfaceKHR)
#endif
	return ok;
}

bool LsfgLoadVulkanDevice(VkDevice device)
{
	bool ok = true;
#undef LSFG_VK_LOAD
#define LSFG_VK_LOAD(name) name = reinterpret_cast<PFN_##name>(vkGetDeviceProcAddr(device, #name));
	LSFG_VK_DEVICE(LSFG_VK_NEED)
	LSFG_VK_DEVICE_OPTIONAL(LSFG_VK_LOAD)
#ifdef __ANDROID__
	LSFG_VK_LOAD(vkGetAndroidHardwareBufferPropertiesANDROID)
#endif
	return ok;
}

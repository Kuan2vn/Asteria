// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "common/Pcsx2Types.h"
#include <string>
#include <string_view>
#include <vector>
/// The file the translated shaders are kept in: a header with a checksum over the rest.
namespace GSCacheFile
{
	using Digest = u64;
	Digest Hash(const void* data, size_t size);
	const std::string& GetBuildId();
	class Stamp
	{
	public:
		Stamp& Add(std::string_view name, std::string_view value);
		Digest GetDigest() const { return Hash(m_text.data(), m_text.size()); }

	private:
		std::string m_text;
	};
	enum Kind : u32
	{
		KIND_LSFG_SPIRV = 0x47465331
	};
	enum class ReadResult
	{
		Ok,
		Missing,
		Damaged
	};
	std::string ShortName(Digest digest);
	void PruneOtherIdentities(const std::string& dir, std::string_view prefix, std::string_view current_stem, u32 keep);
	bool WriteFramedFile(const std::string& path, Kind kind, const Stamp& stamp, const void* data, size_t size);
	ReadResult ReadFramedFile(const std::string& path, Kind kind, const Stamp& stamp, std::vector<u8>* payload);
} // namespace GSCacheFile

// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "Pcsx2Types.h"
#include <optional>
#include <string>
#include <vector>
struct FILESYSTEM_STAT_DATA
{
	s64 ModificationTime;
	s64 Size;
};
namespace FileSystem
{
	bool StatFile(const char* path, FILESYSTEM_STAT_DATA* out);
	bool FileExists(const char* path);
	bool DeleteFilePath(const char* path);
	std::optional<std::vector<u8>> ReadBinaryFile(const char* path);
} // namespace FileSystem
